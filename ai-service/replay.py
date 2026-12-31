"""Plays the semantic cache with 3,000 real questions, to choose LOW and LOWEST_SCORE of verifier.py together.

Customers of a bank wrote them (banking77, by PolyAI, CC BY 4.0). None of them is in the benchmark.
docker compose run --rm ai-service python replay.py        takes about 10 minutes
"""
import csv

import numpy as np

from embeddings import embed_all
from verifier import judge


def play(low, lowest_score):
    """Returns the number of hits, and how many of them got an answer to another topic."""
    saved, hits, wrong = [], 0, 0
    for i, row in enumerate(rows):
        if saved:
            similarities = vectors[saved] @ vectors[i]
            nearest = rows[saved[similarities.argmax()]]
            if judge(similarities.max(), nearest["question"], row["question"], low, lowest_score)["same"]:
                hits += 1
                wrong += nearest["topic"] != row["topic"]
                continue
        saved.append(i)  # nothing found, so the provider answers, and this answer is saved
    return hits, wrong


with open("customer_questions.csv", encoding="utf-8") as file:
    rows = list(csv.DictReader(file))
vectors = np.array(embed_all([row["question"] for row in rows]))

scores = (0.50, 0.60, 0.70, 0.80, 0.90)
print("Hits, and how many of them have another topic\n")
print("lowest score" + "".join(f"{score:>16.2f}" for score in scores))
for low in (0.45, 0.70, 0.80, 0.85, 0.87, 0.90):
    results = [play(low, score) for score in scores]
    print(f"low {low:.2f}    " + "".join(f"{hits:>9} / {wrong:>4}" for hits, wrong in results), flush=True)
