"""The AI service: the part of ProxAI that needs Python libraries. Only the gateway calls it."""
from fastapi import FastAPI
from fastapi.responses import JSONResponse
from pydantic import BaseModel
from redis import RedisError

import cache
from embeddings import embed
from injection import check
from masking import mask
from verifier import HIGH, LOW, LOWEST_SCORE, judge

app = FastAPI(title="ProxAI AI service")


class Message(BaseModel):
    role: str
    content: str


class Messages(BaseModel):
    messages: list[Message]


class SearchRequest(BaseModel):
    project_id: int
    context: str
    question: str


class CompareRequest(BaseModel):
    question: str
    other_question: str


class SaveRequest(SearchRequest):
    request_hash: str
    response: dict


@app.exception_handler(RedisError)
def redis_is_down(request, error):
    """A clear answer. After a crash, the server would close the connection, which the gateway wants to use again."""
    return JSONResponse({"detail": f"Redis is not available: {error}"}, status_code=503)


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/mask")
def mask_messages(request: Messages):
    """Hides personal data in every message."""
    hidden = []
    for message in request.messages:
        message.content, labels = mask(message.content)
        hidden += labels
    return {"messages": request.messages, "hidden": hidden}


@app.post("/check")
def check_messages(request: Messages):
    """Is there an attack in the user's messages? The system message is written by the app itself, and rules belong there."""
    return check("\n".join(message.content for message in request.messages if message.role == "user"))


@app.post("/search")
def search(request: SearchRequest):
    """Looks for a saved answer to a question with the same meaning."""
    return cache.find_similar(request.project_id, request.context, request.question)


@app.post("/compare")
def compare(request: CompareRequest):
    """For the cache tester: would these two questions share an answer, and why?"""
    similarity = float(embed(request.question) @ embed(request.other_question))
    limits = {"low": LOW, "high": HIGH, "lowest_score": LOWEST_SCORE}
    return {"similarity": similarity, **judge(similarity, request.question, request.other_question), "limits": limits}


@app.post("/save")
def save_answer(request: SaveRequest):
    cache.save(request.project_id, request.request_hash, request.context, request.question, request.response)


@app.get("/projects/{project_id}/entries")
def entries(project_id: int):
    return cache.newest_entries(project_id, limit=200)


@app.delete("/projects/{project_id}/entries")
def clear(project_id: int):
    cache.clear(project_id)
