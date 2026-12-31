"""Finds the saved question that is closest in meaning."""
import faiss
import numpy as np

from embeddings import SIZE


class ProjectIndex:
    """The questions of one project. entries[i] tells what vector number i belongs to."""

    def __init__(self):
        self.vectors = faiss.IndexFlatIP(SIZE)
        self.entries = []

    def add(self, vector, entry):
        self.vectors.add(np.array([vector], dtype="float32"))
        self.entries.append(entry)

    def remove(self, entry):
        if entry in self.entries:
            position = self.entries.index(entry)
            self.vectors.remove_ids(np.array([position]))
            del self.entries[position]

    def nearest(self, vector, context):
        """Returns the similarity and the entry of the best match, or (0, None)."""
        if not self.entries:
            return 0, None
        similarities, positions = self.vectors.search(np.array([vector], dtype="float32"), len(self.entries))
        for similarity, position in zip(similarities[0], positions[0]):  # the best one comes first
            if self.entries[position]["context"] == context:
                return float(similarity), self.entries[position]
        return 0, None
