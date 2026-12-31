"""What if a provider fails?"""
import html
import time

import streamlit as st

import api_client
from components import STEP_COLOURS, duration

MODES = {
    "healthy": "Healthy",
    "shaky": "Shaky: fails every second time",
    "down": "Down: refuses at once",
    "silent": "Silent: never answers",
    "breaks": "Breaks off in the middle",
}
BREAKERS = {
    "closed": ("Breaker closed", "green", ":material/check_circle:"),
    "open": ("Breaker open", "red", ":material/block:"),
    "testing": ("Breaker testing", "yellow", ":material/help:"),
}
QUESTIONS = 8


def show():
    st.write("Every question goes to the first provider. If it fails, the next one answers. "
             "After 5 failures in a row, its circuit breaker opens, and it is not even asked.")
    show_providers()
    st.caption("Set OpenAI to “Down”, then ask here or in your app. It repairs itself after 10 minutes.")

    logs = st.session_state.setdefault("failover_logs", [])
    asked = st.button(f"Ask {QUESTIONS} questions, one after the other", type="primary")
    lines = st.empty()
    if asked:
        logs.clear()
        for _ in range(QUESTIONS):
            logs.append(ask_new_question())
            with lines:  # replaces the lines from before, so the list grows while we watch
                show_attempts(logs)
    elif logs:
        with lines:
            show_attempts(logs)


@st.fragment(run_every=2)  # only this part of the page runs again every 2 seconds
def show_providers():
    modes = api_client.get_modes()
    providers = api_client.get_providers()
    for position, (column, provider) in enumerate(zip(st.columns(len(providers)), providers), start=1):
        with column.container(border=True):
            show_provider(position, provider, modes)


def show_provider(position, provider, modes):
    name = provider["name"]
    st.markdown(f"**{position}. {name}**")
    if modes:
        key = f"mode of {name}"
        st.session_state[key] = modes[name.lower()]  # somebody can have changed it in another window
        st.selectbox("Behaviour", list(MODES), format_func=MODES.get, key=key, label_visibility="collapsed",
                     on_change=set_mode, args=(name.lower(), key))

    word, colour, icon = BREAKERS[provider["state"]]
    st.badge(word, color=colour, icon=icon)
    st.caption({
        "closed": f"Gets requests. Failures in a row: {provider['failures']}",
        "open": f"Not asked. Next try in {provider['open_seconds']} s",
        "testing": "The next request decides: closed or open again",
    }[provider["state"]])


def set_mode(provider, key):
    api_client.set_mode(provider, st.session_state[key])


def ask_new_question():
    try:
        request_id = api_client.ask(f"Are you there? (test {time.time_ns()})", "small", skip_cache=True)[1]
    except api_client.GatewayError as e:
        if e.request_id is None:
            raise
        request_id = e.request_id
    return api_client.get_request(request_id)


def show_attempts(logs):
    """One line per question: who was asked, and who answered."""
    providers = [provider["name"] for provider in api_client.get_providers()]
    lines = ""
    for number, log in enumerate(logs, start=1):
        attempts = "".join(
            f'<span style="--colour: var(--{STEP_COLOURS[step["result"]]})">{html.escape(step["name"])}: {step["result"]}</span>'
            for step in log["steps"] if step["name"].removesuffix(" again") in providers)
        lines += f'<b>{number}</b><div>{attempts}</div><span class="time">{duration(log["latency_ms"])}</span>'
    st.html(f'<div class="attempts">{lines}</div>')
