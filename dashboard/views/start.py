"""What is ProxAI? And the way in."""
import streamlit as st

import api_client
from api_client import GatewayError
from components import gateway_address
from features import FEATURES
from line import show_flow

# Our own measurement: benchmark/results/results-2000-35.md
BENCHMARK = {"requests": 2000, "limited": 0, "exact_hits": 613, "merged": 34, "blocked": 4, "semantic_hits": 231,
             "failed": 0, "stopped": 0}


def show_form(title, action, password_kind):
    with st.form(title, border=False):
        email = st.text_input("Email", autocomplete="username")  # so the browser can fill in what it has saved
        password = st.text_input("Password", type="password", autocomplete=password_kind)
        if st.form_submit_button(title, type="primary", width="stretch"):
            try:
                action(email.strip(), password)
                st.rerun()
            except GatewayError as error:
                st.error(str(error))  # here, beside the form, and not at the end of the page


def show_features():
    with st.container(key="features"):  # so that style.css can find it
        for column, (goal, features) in zip(st.columns(len(FEATURES), gap="medium"), FEATURES.items()):
            with column:
                st.subheader(goal)
                for name, icon, does, *_ in features:
                    with st.container(gap=None):
                        st.markdown(f":primary[{icon}] **{name}**")
                        st.caption(does)


text, door = st.columns([5, 3], gap="xlarge")
with text:
    st.html('<h1 class="promise">The complete LLM gateway for your apps.</h1>')
    st.write("Your apps talk to one address. ProxAI passes their questions to OpenAI, Anthropic or DeepSeek, and takes care "
             "of costs, failures, personal data and access on the way.")
    st.write("To connect an app, you change two lines:")
    st.code(f'client = OpenAI(\n    base_url="{gateway_address()}",\n    api_key="pxai_...")', language="python")

with door, st.container(border=True):
    if "notice" in st.session_state:
        st.info(st.session_state.notice)
    login_tab, register_tab = st.tabs(["Log in", "Create an account"])
    with login_tab:
        show_form("Log in", api_client.log_in, "current-password")
    with register_tab:
        show_form("Create account", api_client.register, "new-password")

st.header("Everything in one gateway")
show_features()

st.header("Where 2,000 customer questions got their answer")
show_flow(BENCHMARK, providers=[])
st.caption("From our benchmark: 44% never reached a provider, so nobody paid for them.")
