"""Asks the AI. For this app, ProxAI is OpenAI with another address and another key."""
import os

from openai import APIConnectionError, APIError, OpenAI

PROXAI_URL = os.getenv("PROXAI_URL", "http://localhost:8080/v1")
NOT_FOUND = "I could not find this in the handbook."
INSTRUCTIONS = f"""You are the HR assistant of a company. Answer the question of an employee in one or two short sentences.
Use only the rules below. If they do not answer the question, say only: {NOT_FOUND}"""


class AssistantError(Exception):
    """Carries a message that can be shown to the user."""


def ask(key, question, sections, fresh=False):
    """Returns the pieces of the answer, the number of the request, and whether the answer was saved before."""
    # Always in the order of the handbook. So equal sections make an equal request, and ProxAI can find a saved answer.
    sections = sorted(sections, key=lambda section: section.number)
    rules = "\n\n".join(f"## {section.title}\n{section.text}" for section in sections)
    client = OpenAI(base_url=PROXAI_URL, api_key=key, max_retries=0, timeout=60)  # ProxAI does the retries
    try:
        reply = client.chat.completions.with_raw_response.create(
            model="small",
            messages=[{"role": "system", "content": f"{INSTRUCTIONS}\n\n{rules}"}, {"role": "user", "content": question}],
            stream=True,
            extra_headers={"Cache-Control": "no-cache"} if fresh else {},
        )
    except APIError as error:
        raise AssistantError(explain(error))
    return read_pieces(reply.parse()), reply.headers["X-Request-Id"], reply.headers["X-Cache"] == "HIT"


def read_pieces(stream):
    try:
        with stream:  # hangs up when nobody wants to read on
            for chunk in stream:
                yield chunk.choices[0].delta.content or ""
    except APIError as error:
        raise AssistantError(explain(error))


def explain(error):
    if isinstance(error, APIConnectionError):
        return "The assistant cannot reach ProxAI. Is it running?"
    return error.body["message"] if isinstance(error.body, dict) else str(error)
