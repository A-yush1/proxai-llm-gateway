"""Finds good limits for verifier.py with 200 labelled pairs of questions.

Half of the pairs are for choosing. The other half shows how good the choice is on questions it has not seen.
docker compose run --rm ai-service python thresholds.py
"""
import csv

from embeddings import embed
from verifier import HIGH, model


def read_pairs():
    """Returns a similarity, a score, and True for "same" for each pair."""
    with open("pairs.csv", encoding="utf-8") as file:
        rows = list(csv.DictReader(file))
    scores = model.predict([(row["question"], row["other_question"]) for row in rows])
    return [(float(embed(row["question"]) @ embed(row["other_question"])), float(score), row["label"] == "same")
            for row, score in zip(rows, scores)]


def count(pairs, is_hit):
    """Of the same pairs, how many are found? Of the different pairs, how many are wrongly accepted?"""
    found = sum(is_hit(similarity, score) for similarity, score, same in pairs if same)
    wrong = sum(is_hit(similarity, score) for similarity, score, same in pairs if not same)
    return f"{found:>8} {wrong:>5}"


def show(name, is_hit):
    print(f"{name:<34}{count(choosing, is_hit)}   {count(checking, is_hit)}")


pairs = read_pairs()
choosing = [pair for i, pair in enumerate(pairs) if i // 2 % 2 == 0]  # the file has "same" and "different" in turns
checking = [pair for i, pair in enumerate(pairs) if i // 2 % 2 == 1]

print("Each half has 50 same and 50 different pairs.\n")
print(f"{'':<34}{'choosing':>14}   {'checking':>14}")
print(f"{'':<34}{'found':>8} {'wrong':>5}   {'found':>8} {'wrong':>5}")
for limit in (0.60, 0.70, 0.80, 0.83, 0.90, 0.95):
    show(f"one limit, similarity {limit:.2f}", lambda similarity, score: similarity >= limit)
for low in (0.45, 0.87):
    print()
    for limit in (0.45, 0.50, 0.55, 0.58, 0.60, 0.65, 0.70):
        show(f"three zones from {low:.2f}, score {limit:.2f}",
             lambda similarity, score: similarity >= HIGH or (similarity >= low and score >= limit))
