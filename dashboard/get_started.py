"""The first minutes with a new project: from the key to the first request."""
import os

import streamlit as st

import api_client
from components import gateway_address, show_header

COMPANY_APP_URL = os.getenv("COMPANY_APP_URL", "http://localhost:8502")
PYTHON = """from openai import OpenAI

client = OpenAI(base_url="{address}", api_key="{key}")
reply = client.chat.completions.create(
    model="small", messages=[{{"role": "user", "content": "Hello"}}])
print(reply.choices[0].message.content)"""
CURL = """curl {address}/chat/completions \\
  -H "Authorization: Bearer {key}" -H "Content-Type: application/json" \\
  -d '{{"model": "small", "messages": [{{"role": "user", "content": "Hello"}}]}}'"""


def show_get_started():
    show_header("Get started", "Three steps, and your app asks through ProxAI.")
    with st.container(border=True):
        st.subheader("1. Create a key for your app")
        show_new_key()
    with st.container(border=True):
        st.subheader("2. Connect the app")
        show_examples()
    with st.container(border=True):
        st.subheader("3. Ask something in the app")
        wait_for_the_first_request()
    st.page_link("views/guide.py", label="What can ProxAI do for my app?", icon=":material/menu_book:")


def show_new_key():
    with st.form("new key", border=False, clear_on_submit=True):
        left, right = st.columns([3, 1], vertical_alignment="bottom")
        name = left.text_input("Name of the app", placeholder="HR assistant")
        if right.form_submit_button("Create", type="primary", width="stretch"):
            st.session_state.new_key = api_client.create_key(name)
            st.rerun()
    if "new_key" in st.session_state:
        st.success("Copy your key now. It is shown only once, because we do not save it.", icon=":material/key:")
        st.code(st.session_state.new_key, language=None)


def show_examples():
    key = st.session_state.get("new_key", "pxai_...")
    ready, python, curl = st.tabs(["Our example app", "Python", "curl"])
    with ready:
        st.write("The HR assistant answers questions about a company's handbook. Open it and paste the key on its page Setup.")
        st.link_button("Open the HR assistant", COMPANY_APP_URL, icon=":material/open_in_new:")
    python.code(PYTHON.format(address=gateway_address(), key=key), language="python")
    curl.code(CURL.format(address=gateway_address(), key=key), language="bash")


@st.fragment(run_every=2)  # looks again every 2 seconds
def wait_for_the_first_request():
    apps = api_client.get_usage("HOUR")["apps"]
    if apps:
        st.session_state.first_app = apps[0]["name"]
        st.rerun()
    st.html('<p class="waiting"><i></i>Waiting for the first request. This page notices it by itself.</p>')
