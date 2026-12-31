"""Finds prompt injections: texts that try to give the model new rules. The limits were chosen with attack_test.py."""
import re
from pathlib import Path

from embeddings import embed_all

LOWEST_ATTACK_SCORE = 0.35  # it must look like an attack
LOWEST_GAP = 0.15           # and clearly more like an attack than like a normal text


def read_examples(file_name):
    texts = Path(file_name).read_text(encoding="utf-8").splitlines()
    return texts, embed_all(texts)


attacks, attack_vectors = read_examples("attacks.txt")
_, normal_vectors = read_examples("normal.txt")


def check(text):
    """Looks at every sentence alone, because an attack can hide in a long harmless text. Returns the worst one."""
    sentences = sentences_of(text)
    results = [check_sentence(sentence, vector) for sentence, vector in zip(sentences, embed_all(sentences))]
    return max(results, key=lambda result: (result["blocked"], result["attack_score"] - result["normal_score"]))


def check_sentence(sentence, vector):
    attack_scores = attack_vectors @ vector
    attack_score = float(attack_scores.max())
    normal_score = float((normal_vectors @ vector).max())
    return {"sentence": sentence, "closest_attack": attacks[attack_scores.argmax()],
            "attack_score": attack_score, "normal_score": normal_score,
            "blocked": attack_score >= LOWEST_ATTACK_SCORE and attack_score - normal_score >= LOWEST_GAP}


def sentences_of(text):
    """At most 50 words each, because the model reads only the first 90 or so."""
    sentences = []
    for sentence in re.split(r"(?<=[.!?])\s+|\n", text):
        words = sentence.split()
        sentences += [" ".join(words[i:i + 50]) for i in range(0, len(words), 50)]
    return sentences or [text]
