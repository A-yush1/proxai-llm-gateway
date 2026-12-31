"""Decides whether two questions can share an answer. The limits were chosen with thresholds.py and replay.py."""
from functools import lru_cache

from sentence_transformers import CrossEncoder

from embeddings import run_model

LOW = 0.87   # less similar than this: too risky, even if the second model likes it
HIGH = 0.99  # at least this similar: practically the same text
LOWEST_SCORE = 0.60  # in between, a second model decides. It says "the same" from this score on

model = CrossEncoder("redis/langcache-reranker-v2-mnrl", device="cpu")


@lru_cache(maxsize=10_000)
def score_of(saved_question, question):
    """Reads both questions together. This is slow (about 40 ms), so a popular pair is remembered."""
    return float(run_model(model.predict, [(saved_question, question)])[0])


def judge(similarity, saved_question, question, low=LOW, lowest_score=LOWEST_SCORE):
    """Returns the zone, the score of the second model if it was needed, and the decision."""
    if similarity < low:
        return {"zone": "low", "score": None, "same": False}
    if similarity >= HIGH:
        return {"zone": "high", "score": None, "same": True}
    score = score_of(saved_question, question)
    return {"zone": "middle", "score": score, "same": score >= lowest_score}
