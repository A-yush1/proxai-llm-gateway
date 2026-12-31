"""Plays OpenAI, DeepSeek and Anthropic, so we can develop without paying. Each one can be told to fail."""
import asyncio
import json
import re
import time

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import StreamingResponse

app = FastAPI()

FIRST_WORD_SECONDS = 0.5
NEXT_WORD_SECONDS = 0.04
REPAIR_SECONDS = 600  # a failure ends by itself. Somebody else may be using the same provider
LONGER = "Real answers are longer, so this one goes on for a while.".split()
SMALL_WORDS = set("a an and any are at be can do does for from get have how i if in is it many may me much must my not of on "
                  "or our per the there this to we what when where which who with you your".split())

modes = {"openai": "healthy", "anthropic": "healthy", "deepseek": "healthy"}  # or "shaky", "down", "silent", "breaks"
calls = {"openai": 0, "anthropic": 0, "deepseek": 0}
changed = {"openai": 0, "anthropic": 0, "deepseek": 0}  # when somebody last chose a mode


@app.get("/modes")
def get_modes():
    return {provider: mode_of(provider) for provider in modes}


@app.put("/modes/{provider}/{mode}")
def set_mode(provider: str, mode: str):
    modes[provider] = mode
    calls[provider] = 0
    changed[provider] = time.monotonic()


def mode_of(provider):
    if time.monotonic() - changed[provider] > REPAIR_SECONDS:
        modes[provider] = "healthy"
    return modes[provider]


def fail_if_told(provider):
    calls[provider] += 1
    mode = mode_of(provider)
    if mode == "down" or (mode == "shaky" and calls[provider] % 2 == 1):
        raise HTTPException(503, "Pretended failure")


def answer_to(messages, limit=None):
    """Returns the words of the answer, and how many words were read for it. With a limit, it writes that many words."""
    question = read = messages[-1]["content"]
    answer = f"This is a fake answer to: {question}"
    if messages[0]["role"] == "system" and "\n## " in messages[0]["content"]:  # an app gives us parts of a document
        sections = messages[0]["content"]
        read = f"{sections} {question}"
        answer = answer_from(sections, question)
    words = answer.split(" ")
    if limit:
        words = (words + LONGER * limit)[:limit]
    return words, len(read.split())


def answer_from(sections, question):
    """Returns the sentence that shares the most words with the question."""
    asked = important_words(question)
    best, shared = "", 0
    for section in sections.split("\n## ")[1:]:
        title, _, text = section.partition("\n")
        for sentence in re.split(r"(?<=[.!?])\s+", text.strip()):
            count = len(asked & important_words(f"{title} {sentence}"))
            if count > shared:
                best, shared = sentence, count
    return best if shared and shared >= min(2, len(asked)) else "I could not find this in the handbook."


def important_words(text):
    """Only the first 4 letters of each word, so that "day" is like "days", and "insured" like "insurance"."""
    return {word[:4] for word in re.findall(r"\w+", text.lower()) if word not in SMALL_WORDS}


async def write(provider, words):
    """Gives one word after the other, with pauses like a real model."""
    await asyncio.sleep(60 if modes[provider] == "silent" else FIRST_WORD_SECONDS)
    for number, word in enumerate(words):
        if modes[provider] == "breaks" and number == len(words) // 2:
            raise ConnectionError("Pretended break in the middle of an answer")
        yield word if number == 0 else " " + word
        await asyncio.sleep(NEXT_WORD_SECONDS)


@app.post("/{provider}/chat/completions")
async def openai_format(provider: str, body: dict):
    if not body.get("stream") or (provider == "openai" and "max_tokens" in body):  # as strict as the real one
        raise HTTPException(400, "Use stream, and max_completion_tokens instead of max_tokens")
    fail_if_told(provider)
    words, prompt_tokens = answer_to(body["messages"], body.get("max_completion_tokens") or body.get("max_tokens"))

    def event(choices, usage=None):
        chunk = {"id": "fake-1", "object": "chat.completion.chunk", "model": body["model"], "choices": choices, "usage": usage}
        return f"data: {json.dumps(chunk)}\n\n"

    async def events():
        async for piece in write(provider, words):
            yield event([{"index": 0, "delta": {"content": piece}, "finish_reason": None}])
        yield event([{"index": 0, "delta": {}, "finish_reason": "stop"}])
        yield event([], {"prompt_tokens": prompt_tokens, "completion_tokens": len(words),
                         "total_tokens": prompt_tokens + len(words)})
        yield "data: [DONE]\n\n"

    return StreamingResponse(events(), media_type="text/event-stream")


@app.post("/anthropic/v1/messages")
async def anthropic_format(body: dict, request: Request):
    if not body.get("stream") or "max_tokens" not in body or "temperature" in body or "x-api-key" not in request.headers:
        raise HTTPException(400, "Not a valid request for Anthropic")
    fail_if_told("anthropic")
    words, input_tokens = answer_to([{"role": "system", "content": body.get("system", "")}, *body["messages"]])

    def event(kind, **fields):
        return f"event: {kind}\ndata: {json.dumps({'type': kind, **fields})}\n\n"

    async def events():
        yield event("message_start", message={"id": "fake-2", "model": body["model"], "usage": {"input_tokens": input_tokens}})
        yield event("content_block_delta", index=0, delta={"type": "thinking_delta", "thinking": "Hmm"})
        async for piece in write("anthropic", words):
            yield event("content_block_delta", index=1, delta={"type": "text_delta", "text": piece})
        yield event("message_delta", delta={"stop_reason": "end_turn"}, usage={"output_tokens": len(words)})
        yield event("message_stop")

    return StreamingResponse(events(), media_type="text/event-stream")
