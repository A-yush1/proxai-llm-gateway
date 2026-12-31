"""Replays the same traffic three times and measures what the cache brings. Takes about 25 minutes.

docker compose run --rm benchmark                  2,000 requests, 35% of them word-for-word repeats
docker compose run --rm benchmark 500 0.18         500 requests, 18% repeats
"""
import csv
import json
import math
import os
import random
import sys
import time
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from getpass import getpass

import requests
from requests.adapters import HTTPAdapter

REQUESTS = int(sys.argv[1]) if len(sys.argv) > 1 else 2000
REPEATS = float(sys.argv[2]) if len(sys.argv) > 2 else 0.35
PER_SECOND = 5
ANSWER_WORDS = 90
APPS = 20  # each has its own API key, because one key may send only 100 requests per minute

GATEWAY = os.getenv("GATEWAY_URL", "http://localhost:8080")
SYSTEM = "You are the support assistant of a bank."
AVOIDED = ("exact_hit", "merged", "semantic_hit")
gateway = requests.Session()  # keeps connections open, like the libraries of the providers
gateway.mount("http://", HTTPAdapter(pool_maxsize=200, max_retries=3))  # one failed connection must not end the test

with open("questions.csv", encoding="utf-8") as file:
    topics = {row["question"]: row["topic"] for row in csv.DictReader(file)}


def make_traffic(questions):
    """A repeat is a random earlier request. So a question that was asked often is asked again more often."""
    dice = random.Random(16)  # the same traffic in every run
    new_questions = iter(dice.sample(questions, len(questions)))
    traffic = []
    for _ in range(REQUESTS):
        is_repeat = traffic and dice.random() < REPEATS
        traffic.append(dice.choice(traffic) if is_repeat else next(new_questions))
    return traffic


def replay(name, traffic, headers=None, system=lambda question: SYSTEM):
    """Sends 5 requests per second, no matter how long the answers take. Every set-up starts with an empty project."""
    print(f"{name}: {len(traffic)} requests")
    login = log_in()
    login["X-Project-Id"] = str(call("POST", "/account/projects", login, {"name": f"Benchmark: {name}"})["id"])
    keys = [call("POST", "/api/keys", login, {"name": f"app {n}"})["key"] for n in range(APPS)]
    start = time.perf_counter()

    def send(number):
        time.sleep(max(0, start + number / PER_SECOND - time.perf_counter()))
        question = traffic[number]
        return ask(question, system(question), {"Authorization": f"Bearer {keys[number % APPS]}", **(headers or {})})

    with ThreadPoolExecutor(200) as threads:
        results = list(threads.map(send, range(len(traffic))))

    login |= log_in()  # the first login may have expired by now
    for result in results:
        result |= call("GET", f"/api/requests/{result['id']}", login)  # what the gateway knows: status and cost
    return results


def ask(question, system, headers):
    """Returns what an app sees: the text, the time to the first word and the time to the last one."""
    body = {"model": "small", "stream": True, "max_tokens": ANSWER_WORDS,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": question}]}
    text, first_word = "", None
    start = time.perf_counter()
    with gateway.post(f"{GATEWAY}/v1/chat/completions", json=body, headers=headers, stream=True, timeout=60) as response:
        for line in response.iter_lines():
            if line.startswith(b"data: {") and response.ok:
                piece = json.loads(line.removeprefix(b"data: "))["choices"][0]["delta"].get("content")
                if piece:
                    first_word = first_word or time.perf_counter() - start
                    text += piece
    return {"question": question, "answer_to": original_question(text), "first_word": first_word,
            "time": time.perf_counter() - start, "id": response.headers["X-Request-Id"]}


def original_question(answer):
    """The fake provider repeats the question in its answer. So we can see which question an answer was made for."""
    return answer.removeprefix("This is a fake answer to: ").split(" Real answers are longer")[0]


def call(method, path, headers=None, body=None):
    response = gateway.request(method, GATEWAY + path, json=body, headers=headers, timeout=30)
    if not response.ok:
        sys.exit(f"{path}: {response.text}")
    return response.json()


def log_in():
    tokens = call("POST", "/auth/login", body={"email": email, "password": password})
    return {"Authorization": f"Bearer {tokens['access_token']}"}


def is_wrong(result):
    return result["status"] == "semantic_hit" and topics.get(result["answer_to"]) != topics[result["question"]]


def summarize(results):
    count = Counter(result["status"] for result in results)
    accepted = len(results) - count["blocked"] - count["limited"]
    avoided = sum(count[status] for status in AVOIDED)
    return {
        "Requests accepted": f"{accepted:,}",
        "Provider calls": f"{count['ok']:,}",
        "**Calls avoided**": f"**{avoided / accepted:.1%}**",
        "– the same words (exact hits)": f"{count['exact_hit']:,}",
        "– the same words, at the same moment (merged)": f"{count['merged']:,}",
        "– other words (semantic hits)": f"{count['semantic_hit']:,}",
        "Semantic hits with an answer to another topic": f"{sum(map(is_wrong, results)):,}",
        "Cost": f"${sum(result['cost_usd'] or 0 for result in results):.4f}",
        "Time of an exact hit, p50 / p95": times(results, ["exact_hit"]),
        "Time of a semantic hit, p50 / p95": times(results, ["semantic_hit"]),
        "Time of both kinds of hits, p50 / p95": times(results, ["exact_hit", "semantic_hit"]),
        "Time of a provider call, p50 / p95": times(results, ["ok"]),
        "Time to its first word, p50 / p95": times(results, ["ok"], "first_word"),
        "Failed": f"{count['failed']:,}",
    }


def times(results, statuses, field="time"):
    values = sorted(result[field] for result in results if result["status"] in statuses)
    if not values:
        return "–"
    p50, p95 = (values[math.ceil(share * len(values)) - 1] for share in (0.50, 0.95))
    return f"{show(p50)} / {show(p95)}"


def show(seconds):
    return f"{seconds * 1000:.0f} ms" if seconds < 1 else f"{seconds:.2f} s"


def save(setups):
    name = f"results-{REQUESTS}-{REPEATS:.0%}".replace("%", "")
    summaries = [summarize(results) for results in setups.values()]
    with open(f"results/{name}.md", "w", encoding="utf-8") as file:
        file.write(f"# {REQUESTS:,} requests, {REPEATS:.0%} of them word-for-word repeats\n\n")
        file.write(f"| | {' | '.join(setups)} |\n|---|{'---:|' * len(setups)}\n")
        for row in summaries[0]:
            file.write(f"| {row} | {' | '.join(summary[row] for summary in summaries)} |\n")
    print(open(f"results/{name}.md", encoding="utf-8").read())

    with open(f"results/{name}-semantic-hits.csv", "w", encoding="utf-8", newline="") as file:
        rows = csv.writer(file)
        rows.writerow(["question", "answered with the answer to", "wrong topic"])
        rows.writerows([hit["question"], hit["answer_to"], is_wrong(hit)] for hit in setups["Exact + semantic"]
                       if hit["status"] == "semantic_hit")


if __name__ == "__main__":
    print("Log in with your account for the dashboard. The three projects of this test will appear there.")
    email = os.getenv("EMAIL") or input("Email: ")
    password = os.getenv("PASSWORD") or getpass("Password: ")

    questions = list(topics)
    replay("Warm-up", questions[:20])  # Java and the models are slow at first. These requests do not count.
    traffic = make_traffic(questions[20:])
    save({
        "No cache": replay("No cache", traffic, headers={"Cache-Control": "no-cache"}),
        # The semantic cache only compares questions with the same system message. Here each question has its own.
        "Exact cache": replay("Exact cache", traffic, system=lambda question: f"{SYSTEM} {question}"),
        "Exact + semantic": replay("Exact + semantic", traffic),
    })
