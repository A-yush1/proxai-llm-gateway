"""The HR assistant of Banyan, an invented company. It answers from the handbook and asks the AI through ProxAI."""
from pathlib import Path

import streamlit as st

st.set_page_config(page_title="Banyan HR assistant", page_icon="icon.svg",
                   menu_items={"About": "An example of an app that uses ProxAI. Banyan is invented."})
st.html(Path("style.css"))
st.logo("logo.svg", size="large")
st.navigation([
    st.Page("views/chat.py", title="Ask", icon=":material/chat_bubble:"),
    st.Page("views/setup.py", title="Setup", icon=":material/tune:"),
], position="top").run()
