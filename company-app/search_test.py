"""How good is the search? Compares it with a search for equal words, and with other limits.

docker compose run --rm company-app python search_test.py
"""
import csv
import math
import re
from collections import Counter
from pathlib import Path

import search

handbook = search.Handbook(Path("handbook.md").read_text(encoding="utf-8"))
rows = list(csv.reader(open("questions.csv", encoding="utf-8")))[1:]  # the right section, and three ways to ask


def with_limits(most, almost_as_good):
    def find(question):
        search.MOST, search.ALMOST_AS_GOOD = most, almost_as_good
        return [section.number for section in handbook.find(question)]
    return find


def words(text):
    return re.findall(r"\w+", text.lower())


documents = [Counter(words(f"{section.title} {section.text}")) for section in handbook.sections]
average_length = sum(document.total() for document in documents) / len(documents)


def by_words(question):
    """BM25, the formula of most search engines: rare words count more, and long sections count less."""
    def points(document):
        total = 0
        for word in words(question):
            having_it = sum(word in other for other in documents)
            rarity = math.log(1 + (len(documents) - having_it + 0.5) / (having_it + 0.5))
            total += rarity * document[word] * 2.5 / (document[word] + 1.5 * (0.25 + 0.75 * document.total() / average_length))
        return total
    return sorted(range(len(documents)), key=lambda i: -points(documents[i]))[:2]


def test(name, find):
    found = [[find(question) for question in questions] for _, *questions in rows]
    right = sum(section in [handbook.sections[i].title for i in numbers]
                for (section, *_), three in zip(rows, found) for numbers in three)
    equal = sum(set(first) == set(similar) for first, similar, _ in found)
    size = sum(len(numbers) for three in found for numbers in three) / (3 * len(rows))
    print(f"{name:34} right section found: {right} of {3 * len(rows)}   "
          f"equal sections for similar words: {equal} of {len(rows)}   sections sent: {size:.2f}")


test("By words, best 2", by_words)
test("By meaning, best 1", with_limits(1, 0))
test("By meaning, best 2", with_limits(2, 0))
test("By meaning, best 3", with_limits(3, 0))
test("By meaning, up to 3, from 90%", with_limits(3, 0.9))
test("By meaning, up to 3, from 80%", with_limits(3, 0.8))
test("By meaning, up to 3, from 70%", with_limits(3, 0.7))
