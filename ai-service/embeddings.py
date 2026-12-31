"""Turns a text into numbers that stand for its meaning."""
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache

from sentence_transformers import SentenceTransformer

model = SentenceTransformer("redis/langcache-embed-v3-small", device="cpu", model_kwargs={"dtype": "float32"})
SIZE = model.get_embedding_dimension()  # 384 numbers for every text
model_thread = ThreadPoolExecutor(max_workers=1)


def run_model(function, *args, **options):
    """Runs all models in the same thread. FastAPI changes threads all the time, and PyTorch is half as fast in a new one."""
    return model_thread.submit(function, *args, **options).result()


@lru_cache(maxsize=1000)
def embed(text):
    """Texts with a similar meaning get similar numbers. Remembered, because one request needs them more than once."""
    return run_model(model.encode, text, normalize_embeddings=True)


def embed_all(texts):
    """Many texts are much faster together than one by one. A single one goes through embed, which remembers it."""
    return run_model(model.encode, texts, normalize_embeddings=True) if len(texts) > 1 else [embed(texts[0])]


def too_long(text):
    """The model reads only the first 128 pieces of a text. Two long texts with the same start would look equal."""
    return len(model.tokenizer.encode(text)) > model.max_seq_length
