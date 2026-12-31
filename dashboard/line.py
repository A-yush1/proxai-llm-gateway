"""The line: every request travels along it, and we show at which station it got off."""
import html

import streamlit as st

from components import RESULTS, SAVED, STEP_COLOURS, cost_of, duration, saved_by, show_result

# Each station asks one question. The providers are the last station.
STATIONS = {
    "API key": "Is this key valid?",
    "Login": "May this person do that?",
    "Rate limit": "Too many at once?",
    "Exact cache": "The same words before?",
    "Lock": "The same question right now?",
    "Masking": "Any personal data inside?",
    "Injection check": "Does it attack the model?",
    "Semantic cache": "The same meaning before?",
    "Save": "Keeps the answer for the next one",
}
THICKEST = 56  # pixels, for all requests together


def show_request(log):
    """Everything we know about one request."""
    with st.container(border=True):
        show_result(log["status"])
        st.write(RESULTS[log["status"]]["meaning"])
        time, cost = st.columns(2)
        time.metric("Total time", duration(log["latency_ms"]))
        if log["status"] in SAVED:
            cost.metric("Saved", saved_by(log))
        else:
            cost.metric("Cost", cost_of(log))
        show_journey(log)
        tokens = "" if log["prompt_tokens"] is None else f"{log['prompt_tokens']} tokens in, {log['completion_tokens']} out · "
        st.caption(f"{tokens}Model `{log['model']}` · Request `{log['id']}`")


def show_journey(log):
    """One request, from top to bottom. The big dot is where it got its answer, or where it was stopped."""
    steps = log["steps"]
    longest = max(step["ms"] for step in steps) or 1
    end = max(number for number, step in enumerate(steps) if step["name"] != "Save")
    rows = ""
    for number, step in enumerate(steps):
        colour = STEP_COLOURS.get(step["result"].split()[0], "blue")  # "similar 0.93" has the colour of "similar"
        note = "" if step["result"] == "ok" else step["result"]
        rows += station(step["name"], STATIONS.get(step["name"], "Writes the answer"), note, duration(step["ms"]),
                        step["ms"] / longest, colour, "end" if number == end else "")
    if log["status"] in SAVED:
        rows += station("Provider", "Not needed, nothing to pay", "", "", 0, "gray", "unused")
    st.html(f'<div class="journey">{rows}</div>')


def station(name, question, note, time, length, colour, kind):
    return f"""
        <div class="{kind}" style="--colour: var(--{colour})">
            <span><b>{html.escape(name)}</b> {html.escape(note)}</span>
            <span class="time">{time}</span>
            <small>{question}</small>
            <i style="width: {100 * length:.0f}%"></i>
        </div>"""


def show_flow(totals, providers):
    """Many requests, from left to right. The line gets thinner wherever some of them get off."""
    exits = [("Rate limit", "limited", totals["limited"]), ("Exact cache", "exact_hit", totals["exact_hits"]),
             ("Lock", "merged", totals["merged"]), ("Injection check", "blocked", totals["blocked"]),
             ("Semantic cache", "semantic_hit", totals["semantic_hits"])]
    left = totals["requests"] - sum(count for _, _, count in exits)
    details = [f"{html.escape(provider['name'])}: {provider['answers']:,}" for provider in providers]
    details += [f"{status}: {totals[status]:,}" for status in ("failed", "stopped") if totals[status]]

    def thickness(count):
        return max(2, THICKEST * count / totals["requests"]) if count else 0

    now = thickness(left) + sum(thickness(count) for _, _, count in exits)
    columns = flow_station("Arrived", "", now, now, 0, "", f"{totals['requests']:,}", "Requests")
    for name, status, count in exits:
        off = thickness(count)
        columns += flow_station(name, STATIONS[name], now, now - off, off, RESULTS[status]["colour"], f"{count:,}",
                                RESULTS[status]["word"])
        now -= off
    columns += flow_station("Providers", "Writes a new answer", now, 0, 0, "", f"{left:,}",
                            "<br>".join(["Provider calls", *details]))
    st.html(f'<div class="flow">{columns}</div>')


def flow_station(name, question, before, after, off, colour, count, word):
    return f"""
        <div title="{question}" class="{'nobody' if count == '0' else ''}">
            <b>{name}</b>
            <div class="track">
                <i class="before" style="height: {before:.1f}px"></i>
                <i class="after" style="height: {after:.1f}px"></i>
                <i class="off" style="top: {after:.1f}px; width: {off:.1f}px; background: var(--{colour or 'line'})"></i>
            </div>
            <strong>{count}</strong>
            <small>{word}</small>
        </div>"""
