"""Pieces that more than one page uses."""
from urllib.parse import urlsplit

import streamlit as st

import api_client

# Each result has the same colour on every page, and a word always stands beside it. The colours are in style.css.
RESULTS = {
    "semantic_hit": {"word": "Semantic hit", "colour": "pink", "badge": "orange", "icon": ":material/psychology:",
                     "meaning": "The same was asked before in other words. The saved answer fits."},
    "merged": {"word": "Merged", "colour": "violet", "badge": "violet", "icon": ":material/merge:",
               "meaning": "An equal request was already on its way. Both share one answer."},
    "exact_hit": {"word": "Exact hit", "colour": "green", "badge": "green", "icon": ":material/bolt:",
                  "meaning": "The same was asked before, word for word."},
    "ok": {"word": "Provider call", "colour": "blue", "badge": "blue", "icon": ":material/check:",
           "meaning": "A new question, so a provider wrote the answer."},
    "limited": {"word": "Limited", "colour": "yellow", "badge": "yellow", "icon": ":material/hourglass_top:",
                "meaning": "Too many requests in the last minute."},
    "blocked": {"word": "Blocked", "colour": "gray", "badge": "gray", "icon": ":material/shield:",
                "meaning": "It looks like an attack, so it never left the gateway."},
    "failed": {"word": "Failed", "colour": "red", "badge": "red", "icon": ":material/close:",
               "meaning": "Nobody could answer."},
    "stopped": {"word": "Stopped", "colour": "teal", "badge": "gray", "icon": ":material/stop:",
                "meaning": "The reader left before the answer was complete."},
}
STEP_COLOURS = {"similar": "pink", "shared": "violet", "hit": "green", "ok": "blue", "limited": "yellow",
                "blocked": "gray", "failed": "red", "stopped": "teal", "skipped": "gray"}
SAVED = ("exact_hit", "semantic_hit", "merged")  # the results that cost nothing

PERIODS = {"HOUR": "Last hour", "DAY": "Last 24 hours", "WEEK": "Last 7 days"}


def gateway_address():
    """What an app must use. On a server, all programs share the address of this page. On the laptop, each has its own port."""
    page = urlsplit(st.context.url or "http://localhost:8501")
    return "http://localhost:8080/v1" if page.port == 8501 else f"{page.scheme}://{page.netloc}/v1"


def show_header(title, explanation):
    st.title(title)
    st.caption(explanation)


def choose_period():
    return st.segmented_control("Period", list(PERIODS), format_func=PERIODS.get, default="DAY", required=True,
                                label_visibility="collapsed")


def show_result(status):
    result = RESULTS[status]
    st.badge(result["word"], color=result["badge"], icon=result["icon"])


def money(dollars):
    if dollars is None:
        return "unknown"
    if 0 < dollars < 0.01:
        return f"${dollars:.6f}"
    return f"${dollars:,.2f}"


def cost_of(log):
    return "–" if log["status"] in ("limited", "blocked", "failed") else money(log["cost_usd"])


def saved_by(log):
    return money(log["saved_usd"]) if log["status"] in SAVED else "–"


def duration(ms):
    if ms is None:
        return "–"
    if ms < 10:
        return f"{ms:.1f} ms"
    if ms < 1000:
        return f"{ms:.0f} ms"
    return f"{ms / 1000:.2f} s"


def confirm(word, warning, key, icon=None):
    """A button that asks once more. Returns True after the second click."""
    with st.popover(word, icon=icon):
        st.write(warning)
        return st.button(f"Yes, {word.lower()}", key=f"{word} {key}", type="primary")


def show_rate_limit():
    limit = api_client.get_rate_limit()
    if limit["used"] is None:
        st.warning("Requests are not being limited, because the gateway cannot reach Redis.")
        return
    st.progress(min(limit["used"] / limit["limit"], 1.0),
                text=f"Rate limit: {limit['used']} of {limit['limit']} requests in the last {limit['window_seconds']} s")


def show_legend(texts):
    """Explains the colours. Takes a text for each status that is on the page."""
    st.html('<div class="legend">' + "".join(
        f'<span><i style="background: var(--{result["colour"]})"></i> {texts[status]}</span>'
        for status, result in RESULTS.items() if status in texts) + "</div>")


def draw_bars(rows):
    """Each row has a name, a length from 0 to 1, a colour and a text."""
    cells = "".join(f"""
        <span>{name}</span>
        <i style="width: {100 * max(length, 0):.0f}%; background: var(--{colour})"></i>
        <span class="time">{text}</span>""" for name, length, colour, text in rows)
    st.html(f'<div class="bars">{cells}</div>')
