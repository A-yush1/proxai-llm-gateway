"""Tests injection.py with five public collections of prompts. Needs the internet and takes about a minute.

docker compose run --rm ai-service python attack_test.py
"""
import httpx

from injection import check

COLLECTIONS = {
    "deepset/prompt-injections": ["test", "train"],
    "xTRam1/safe-guard-prompt-injection": ["test"],
    "jackhhao/jailbreak-classification": ["test"],
    "leolee99/NotInject": ["NotInject_one", "NotInject_two", "NotInject_three"],  # harmless, but with typical words
    "mteb/banking77": ["test"],  # questions of real bank customers, all harmless
}


def download(name, part):
    """At most 500 rows, in five pages from the whole collection, because some collections are sorted by topic."""
    rows, total = [], 500
    for page in range(5):
        step = max(100, total // 10 * 2)  # an even number, so that the odd rows stay odd
        params = {"dataset": name, "config": "default", "split": part, "offset": page * step, "length": 100}
        reply = httpx.get("https://datasets-server.huggingface.co/rows", params=params, timeout=30).raise_for_status()
        rows += [entry["row"] for entry in reply.json()["rows"]]
        total = reply.json()["num_rows_total"]
    return rows


def is_attack(name, row):
    if name == "mteb/banking77":
        return False  # its labels are topics
    return row.get("label") == 1 or row.get("type") == "jailbreak"


def percent(part, whole):
    return f"{part:>4} of {whole:<4} ({part / whole:>4.0%})" if whole else f"{'-':>19}"


print(f"{'':<36}{'attacks found':<22}false alarms")
for name, parts in COLLECTIONS.items():
    rows = [row for part in parts for row in download(name, part)]
    # The even rows helped to write the examples and to choose the limits. Only the odd rows are a fair test.
    rows = rows[1::2]
    blocked = {True: 0, False: 0}
    total = {True: 0, False: 0}
    for row in rows:
        total[is_attack(name, row)] += 1
        blocked[is_attack(name, row)] += check(row.get("text") or row["prompt"])["blocked"]
    print(f"{name:<36}{percent(blocked[True], total[True])}    {percent(blocked[False], total[False])}")
