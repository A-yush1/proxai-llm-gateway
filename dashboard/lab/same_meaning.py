"""Would the second question get the saved answer of the first one, and why?"""
import streamlit as st

import api_client
from components import show_result

EXAMPLES = {
    "Other words": ("Who wrote Hamlet?", "Who is the author of Hamlet?"),
    "Opposite": ("What are the advantages of microservices?", "What are the disadvantages of microservices?"),
    "Swapped": ("Convert 10 miles to kilometers", "Convert 10 kilometers to miles"),
    "Unrelated": ("How do I make tea?", "How far is the moon?"),
}


def show():
    st.write("Somebody asked the first question before. Does its saved answer fit the second one?")
    example = st.pills("Examples", list(EXAMPLES), default="Other words", required=True, label_visibility="collapsed")
    left, right = st.columns(2)
    saved = left.text_input("Saved question", EXAMPLES[example][0])
    new = right.text_input("New question", EXAMPLES[example][1])
    if not saved.strip() or not new.strip():
        st.info("Type two questions.")
        return

    result = api_client.compare(saved, new)
    low, high, lowest_score = (result["limits"][name] for name in ("low", "high", "lowest_score"))
    first, second = st.columns(2, gap="large")
    with first:
        st.markdown("**1. How close are they on the map of meaning?**")
        show_scale([(low, "no"), (high - low, "unsure"), (1 - high, "yes")], result["similarity"])
        st.caption({
            "low": f"Low zone, below {low}: not similar enough. A match would be too risky.",
            "middle": f"Middle zone, from {low} to {high}: close, but not surely the same. A second model has to look.",
            "high": f"High zone, from {high}: practically the same text.",
        }[result["zone"]])
    with second:
        st.markdown("**2. What does the second model say?**")
        if result["score"] is None:
            st.caption("It was not asked, because the first step was clear.")
        else:
            show_scale([(lowest_score, "no"), (1 - lowest_score, "yes")], result["score"])
            st.caption(f"It reads both questions together. From {lowest_score} on, they may share an answer.")

    with st.container(border=True, horizontal=True, vertical_alignment="center"):
        show_result("semantic_hit" if result["same"] else "ok")
        st.markdown("Yes, use the saved answer." if result["same"] else "No, ask the provider.", width="content")


def show_scale(parts, value):
    """A line from 0 to 1 with coloured parts, and a mark at the value."""
    pieces = "".join(f'<i class="{kind}" style="flex: {size}"></i>' for size, kind in parts)
    st.html(f'<div class="scale">{pieces}<b style="left: {100 * max(value, 0):.0f}%">{value:.2f}</b></div>')
