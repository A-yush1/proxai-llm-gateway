"""Finds the sections of a document that can answer a question. This is the R in RAG: retrieval."""
import io
import re
from dataclasses import dataclass

from model2vec import StaticModel
from pypdf import PdfReader

LONGEST = 150  # words. A longer section is cut into more than one.
MOST = 3  # sections for one question
ALMOST_AS_GOOD = 0.7  # the second and the third must have at least 70% of the closeness of the best one: search_test.py

model = StaticModel.from_pretrained("minishlab/potion-base-8M", normalize=True)


@dataclass
class Section:
    number: int
    title: str
    text: str


class Handbook:

    def __init__(self, document):
        self.sections = cut(document)
        self.vectors = model.encode([f"{section.title}. {section.text}" for section in self.sections])

    def find(self, question):
        """Returns the best section first."""
        closeness = self.vectors @ model.encode([question])[0]  # one number per section, 1 means the same meaning
        best = closeness.argsort()[::-1][:MOST]
        return [self.sections[i] for i in best if closeness[i] >= ALMOST_AS_GOOD * closeness[best[0]]]


def cut(document):
    """Cuts at the headings, because a section with its own heading is about one thing."""
    start, *parts = re.split(r"^#+ ", document, flags=re.MULTILINE)
    found = [(start_of(piece), piece) for piece in pieces(start)]  # everything, if there are no headings
    for part in parts:
        title, _, text = part.partition("\n")
        found += [(title.strip(), piece) for piece in pieces(text)]
    return [Section(number, title, text) for number, (title, text) in enumerate(found)]


def pieces(text):
    """Cuts a long text between two sentences."""
    piece = ""
    for sentence in re.split(r"(?<=[.!?])\s+", text.strip()):
        if piece and len(f"{piece} {sentence}".split()) > LONGEST:
            yield piece
            piece = ""
        piece = f"{piece} {sentence}".strip()
    if piece:
        yield piece


def start_of(text):
    return " ".join(text.split()[:6]) + " …"


def read(name, content):
    """Returns the text of an uploaded file."""
    if name.lower().endswith(".pdf"):
        text = " ".join(page.extract_text() for page in PdfReader(io.BytesIO(content)).pages)
        return " ".join(text.split())  # a PDF breaks its lines anywhere, also inside a sentence
    return content.decode("utf-8", errors="replace")
