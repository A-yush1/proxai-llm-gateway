"""What if 50 people ask the same at the same moment?"""
import time
from collections import Counter

import streamlit as st

import api_client
from components import RESULTS, duration, money, show_legend

TIMES = 50


def show():
    st.write(f"{TIMES} people ask the same new question at the same moment. No answer is saved yet, so a cache alone "
             "cannot help: all of them would miss it.")
    with_lock, without_lock = st.columns(2, gap="large")
    with with_lock:
        show_test("With the lock", "One request asks the provider. The others wait and share its answer.",
                  skip_cache=False)
    with without_lock:
        show_test("Without the lock", "Sent with \"no-cache\", so every request asks the provider itself.",
                  skip_cache=True)
    st.caption(f"Every test counts as {TIMES} requests toward your rate limit.")


def show_test(title, explanation, skip_cache):
    with st.container(border=True):
        st.markdown(f"**{title}**")
        st.caption(explanation)
        if st.button(f"Send {TIMES} at once", key=title, type="primary"):
            with st.spinner("Waiting for all answers"):
                st.session_state[f"logs: {title}"] = send(skip_cache)
        logs = st.session_state.get(f"logs: {title}")
        if logs:
            show_logs(logs)


def send(skip_cache):
    """Returns the logs of all requests."""
    question = f"What are your delivery times? (test {time.time_ns()})"  # always new, so no answer is saved yet
    ids = api_client.ask_at_once(question, "small", skip_cache, TIMES)
    return [log for log in api_client.get_requests("HOUR") if log["id"] in ids]


def show_logs(logs):
    left, middle, right = st.columns([4, 5, 4])
    left.metric("Provider calls", sum(log["status"] == "ok" for log in logs))
    middle.metric("Cost", money(sum(log["cost_usd"] or 0 for log in logs)))
    right.metric("Slowest answer", duration(max(log["latency_ms"] for log in logs)))

    counts = Counter(log["status"] for log in logs)
    dots = "".join(f'<i style="background: var(--{result["colour"]})"></i>' * counts[status]
                   for status, result in RESULTS.items())
    st.html(f'<div class="dots">{dots}</div>')
    show_legend({status: f"{RESULTS[status]['word']}: {count}" for status, count in counts.items()})
