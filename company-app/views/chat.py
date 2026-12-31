"""Ask something about the handbook."""
import html
import time

import streamlit as st

import assistant
import settings
from assistant import AssistantError
from components import open_handbook, show_sections

EXAMPLES = ["When do I need a doctor's note?", "How many days of annual leave do I get?",
            "Can I work from another country?", "My laptop was stolen, what do I do?"]


def show_welcome(name, sections):
    st.html('<h1 class="hello">Hello! What would you like to know?</h1>')
    st.write(f"My source is **{name}**, and I show you the rule behind each answer.")
    examples = EXAMPLES
    if name != settings.SAMPLE["name"]:  # we do not know this document, but its headings are good questions too
        examples = [section.title for section in sections if not section.title.endswith("…")][:4]
    columns = st.columns(2)
    for number, example in enumerate(examples):
        columns[number % 2].button(example, key=f"example {number}", width="stretch", on_click=ask, args=(example,))


def ask(question, fresh=False):
    st.session_state.next = {"question": question, "fresh": fresh}


def show_question(question):
    st.html(f'<p class="question">{html.escape(question)}</p>')


def write_answer(entry, key, handbook):
    """Gives the pieces to the page and keeps them, together with everything we want to show below the answer."""
    start = time.perf_counter()
    entry["sections"] = handbook.find(entry["question"])
    try:
        pieces, entry["request_id"], entry["was_saved"] = assistant.ask(key, entry["question"], entry["sections"],
                                                                        entry["fresh"])
        for piece in pieces:
            entry["answer"] += piece
            yield piece
        entry["seconds"] = time.perf_counter() - start
    except AssistantError as error:
        entry["error"] = str(error)


def show_answer(entry):
    st.markdown(entry["answer"])
    if entry["error"]:
        st.error(entry["error"], icon=":material/error:")
    elif entry["answer"].strip() == assistant.NOT_FOUND:
        st.write("Try other words, or ask the HR team.")
    else:
        st.caption("From the handbook")
        show_sections(entry["sections"], open_first=True)


def show_details(entry):
    """For the demo: how it was answered, and the number to look up in ProxAI."""
    seconds = entry["seconds"]
    if seconds:
        time_taken = f"{1000 * seconds:.0f} ms" if seconds < 1 else f"{seconds:.1f} s"
        kind = "Saved answer" if entry["was_saved"] else "New answer"
        st.caption(f"{kind} · {time_taken} · Request {entry['request_id'][:8]}", width="content")


saved = settings.load()
if not saved["key"]:
    st.html('<h1 class="hello">One step before we can start</h1>')
    st.write("The assistant needs a ProxAI key to ask the AI.")
    if st.button("Connect with ProxAI", type="primary"):
        st.switch_page("views/setup.py")
    st.stop()

handbook = open_handbook(saved["document"])
history = st.session_state.setdefault("history", [])
typed = st.chat_input("Ask about the handbook")
if typed:
    ask(typed)
new = st.session_state.pop("next", None)

if not history and not new:
    show_welcome(saved["name"], handbook.sections)

for number, entry in enumerate(history):
    show_question(entry["question"])
    with st.container(key=f"answer {number}"):
        show_answer(entry)
        with st.container(horizontal=True, vertical_alignment="center"):
            show_details(entry)
            if entry is history[-1] and not new:
                st.button("Ask again", icon=":material/refresh:", type="tertiary", on_click=ask,
                          args=(entry["question"], True), help="Asks the AI again instead of using the saved answer.")

if new:
    show_question(new["question"])
    history.append({**new, "answer": "", "error": None, "sections": [], "request_id": "", "was_saved": False, "seconds": None})
    with st.container(key="answer new"):
        st.write_stream(write_answer(history[-1], saved["key"], handbook), cursor="▌")
    st.rerun()
