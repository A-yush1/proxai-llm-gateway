"""Connect the app with ProxAI, and give it a handbook."""
import os

import streamlit as st

import assistant
import search
import settings
from assistant import AssistantError
from components import open_handbook, show_sections

PROXAI_CONSOLE = os.getenv("PROXAI_CONSOLE", "http://localhost:8501")


def show_connection(key):
    if key:
        st.badge(f"Connected with the key … {key[-4:]}", icon=":material/check_circle:", color="green")
    else:
        st.write(f"Create an API key in [ProxAI]({PROXAI_CONSOLE}) and paste it here.")
    with st.form("connection", border=False, clear_on_submit=True):
        new_key = st.text_input("Another key" if key else "ProxAI key", type="password", placeholder="pxai_...",
                                autocomplete="off")  # otherwise the browser suggests inventing a password
        if st.form_submit_button("Test and save", type="primary") and new_key:
            try:
                with st.spinner("Asking a test question"):
                    pieces, _, _ = assistant.ask(new_key.strip(), "Are you there?", [], fresh=True)
                    "".join(pieces)  # reads to the end, so that we notice every failure
                settings.save(key=new_key.strip())
                st.rerun()
            except AssistantError as error:
                st.error(f"This does not work yet: {error}", icon=":material/error:")


def show_handbook(name, document):
    sections = open_handbook(document).sections
    st.write(f"The assistant uses the **{name}**. Sections: {len(sections)}")
    with st.expander("Show the sections"):
        show_sections(sections)
    with st.form("handbook", border=False, clear_on_submit=True):
        file = st.file_uploader("Another handbook", type=["md", "txt", "pdf"], max_upload_size=10,
                                help="A Markdown file is cut at its headings. Other files are cut after about 150 words.")
        if st.form_submit_button("Use this file") and file:
            text = search.read(file.name, file.getvalue())
            if search.cut(text):
                use(name=file.name, document=text)
            else:
                st.error("There is no text in this file. Is it a scan?", icon=":material/error:")
    if name != settings.SAMPLE["name"]:
        if st.button("Go back to the sample handbook", type="tertiary", icon=":material/undo:"):
            use(**settings.SAMPLE)


def use(**handbook):
    settings.save(**handbook)
    st.session_state.pop("history", None)  # the old answers came from the old handbook
    st.rerun()


saved = settings.load()
st.title("Setup")
with st.container(border=True):
    st.subheader("1. Connect with ProxAI")
    show_connection(saved["key"])
with st.container(border=True):
    st.subheader("2. Choose the handbook")
    show_handbook(saved["name"], saved["document"])
