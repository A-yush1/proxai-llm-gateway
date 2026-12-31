"""How do I use it, and what is each part good for?"""
import streamlit as st

from components import RESULTS, show_header, show_result
from features import FEATURES

STEPS = [
    ("1. Create a key", "Each app gets its own.", "api_keys", "API keys"),
    ("2. Connect your app", "It changes only the address and the key.", "api_keys", "Copy the example"),
    ("3. Ask something", "In your app, or here to try it.", "playground", "Playground"),
    ("4. See what it brings", "Avoided calls, costs, and the way of each request.", "overview", "Overview"),
]


def show_step(title, text, page, link):
    with st.container(border=True, height="stretch"):
        st.markdown(f"**{title}**")
        st.write(text)
        st.page_link(f"views/{page}.py", label=link, icon=":material/arrow_forward:")


def show_feature(name, icon, does, matters, page, experiment):
    left, right = st.columns([2, 5])
    with left:
        st.markdown(f"{icon} **{name}**")
        if st.button("Try it" if page in ("playground", "lab") else "See it", key=name, type="tertiary",
                     icon=":material/arrow_forward:"):
            if experiment:
                st.session_state.experiment = experiment  # the tab that the Lab opens
            st.switch_page(f"views/{page}.py")
    with right.container(gap="xsmall"):
        st.write(does)
        st.caption(f"**Why it matters:** {matters}")


show_header("How to use", "The first steps, and what each part of ProxAI is good for.")
for column, step in zip(st.columns(len(STEPS)), STEPS):
    with column:
        show_step(*step)

for goal, features in FEATURES.items():
    st.subheader(goal)
    with st.container(border=True):
        for feature in features:
            show_feature(*feature)

st.subheader("What the colours mean")
st.write("Every request ends in one of eight ways. Each has the same word and colour on all pages.")
for status, result in RESULTS.items():
    with st.container(horizontal=True, vertical_alignment="center"):
        with st.container(width=140):
            show_result(status)
        st.write(result["meaning"])
