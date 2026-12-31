"""The saved answers. Redis is the truth. The FAISS indexes are only copies that make searching by meaning fast."""
import json
import os
import time
from threading import Lock

from redis import Redis
from redis.backoff import NoBackoff
from redis.retry import Retry

from embeddings import embed, too_long
from masking import mask
from project_index import ProjectIndex
from verifier import judge

TTL_SECONDS = 24 * 60 * 60

# No second try: while Redis is down, a request should not wait for it.
redis = Redis(host=os.getenv("REDIS_HOST", "localhost"), password=os.getenv("REDIS_PASSWORD"),
              db=int(os.getenv("REDIS_DB", "0")), decode_responses=True,
              socket_timeout=1, socket_connect_timeout=1, retry=Retry(NoBackoff(), 0))

indexes = {}  # project id -> ProjectIndex
lock = Lock()  # FAISS must not search and change an index at the same moment


def save(project_id, request_hash, context, question, response):
    """The only function that writes answers, so nothing can reach Redis without being masked."""
    for choice in response["choices"]:
        choice["message"]["content"], _ = mask(choice["message"]["content"])
    redis.set(answer_key(project_id, request_hash), json.dumps(response), ex=TTL_SECONDS)

    if too_long(question):
        return  # then only an equal request can find the answer
    question, _ = mask(question)
    entry = {"request_hash": request_hash, "context": context, "question": question}
    vector = embed(question)
    saved = {**entry, "vector": vector.tolist(), "saved_at": time.time()}
    redis.set(question_key(project_id, request_hash), json.dumps(saved), ex=TTL_SECONDS)
    with lock:
        index = index_of(project_id)
        if entry not in index.entries:
            index.add(vector, entry)


def find_similar(project_id, context, question):
    """Returns the closest saved question. Its answer comes with it only if the two mean the same."""
    if too_long(question):
        return {"similarity": 0, "response": None}
    vector = embed(question)
    with lock:
        similarity, entry = index_of(project_id).nearest(vector, context)
    if entry is None:
        return {"similarity": 0, "response": None}

    verdict = judge(similarity, entry["question"], question)
    if not verdict["same"]:
        return {"similarity": similarity, "response": None}

    answer = redis.get(answer_key(project_id, entry["request_hash"]))
    if answer is None:  # it has expired in Redis, so forget the question and look again
        with lock:
            index_of(project_id).remove(entry)
        return find_similar(project_id, context, question)
    return {"similarity": similarity, "response": json.loads(answer)}


def index_of(project_id):
    """After a restart the indexes are gone. Then we build them again from Redis."""
    if project_id not in indexes:
        index = ProjectIndex()
        for saved in saved_questions(project_id):
            entry = {name: saved[name] for name in ("request_hash", "context", "question")}
            index.add(saved["vector"], entry)
        indexes[project_id] = index
    return indexes[project_id]


def saved_questions(project_id):
    keys = list(redis.scan_iter(question_key(project_id, "*"), count=1000))
    return [json.loads(text) for text in redis.mget(keys) if text] if keys else []


def newest_entries(project_id, limit):
    """For the dashboard."""
    questions = sorted(saved_questions(project_id), key=lambda saved: saved["saved_at"], reverse=True)[:limit]
    answers = redis.mget([answer_key(project_id, saved["request_hash"]) for saved in questions]) if questions else []
    return [{"question": saved["question"], "saved_at": saved["saved_at"],
             "answer": json.loads(answer)["choices"][0]["message"]["content"]}
            for saved, answer in zip(questions, answers) if answer]


def clear(project_id):
    keys = [*redis.scan_iter(answer_key(project_id, "*"), count=1000),
            *redis.scan_iter(question_key(project_id, "*"), count=1000)]
    if keys:
        redis.delete(*keys)
    with lock:
        indexes.pop(project_id, None)


# The project id keeps the answers of different customers apart. The gateway reads answers with the same key.
def answer_key(project_id, request_hash):
    return f"project:{project_id}:exact:{request_hash}"


def question_key(project_id, request_hash):
    return f"project:{project_id}:question:{request_hash}"
