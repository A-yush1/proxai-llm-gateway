"""The dashboard starts here. Streamlit runs this file again after every click."""
from pathlib import Path

import streamlit as st

import api_client
from api_client import GatewayError

MENU = {
    "Monitor": {"overview": ("Overview", ":material/monitoring:"),
                "request_list": ("Requests", ":material/list_alt:"),
                "saved_answers": ("Saved answers", ":material/database:")},
    "Try": {"playground": ("Playground", ":material/chat:"),
            "lab": ("Lab", ":material/science:")},
    "Settings": {"api_keys": ("API keys", ":material/key:"),
                 "members": ("Members", ":material/group:")},
    "Help": {"guide": ("How to use", ":material/menu_book:")},
}


def show_dashboard():
    pages = {group: [st.Page(f"views/{file}.py", title=title, icon=icon) for file, (title, icon) in entries.items()]
             for group, entries in MENU.items()}
    page = st.navigation(pages, position="hidden")  # we draw the menu ourselves, to put the project above it
    projects = {project["id"]: project for project in api_client.get_projects()}
    with st.sidebar:
        choose_project(projects)
        if projects:
            show_menu(pages)
        with st.container(key="account"):
            st.text(st.session_state.email)
            if st.button("Log out", icon=":material/logout:", type="tertiary"):
                api_client.log_out()
                st.rerun()

    if projects:
        page.run()
    else:
        show_first_project()


def choose_project(projects):
    if "new_project" in st.session_state:
        st.session_state.project_id = st.session_state.pop("new_project")
    if projects:
        # With the number, because Streamlit cannot tell two equal texts apart.
        project_id = st.selectbox("Project", projects, format_func=lambda id: f"{projects[id]['name']} #{id}",
                                  key="project_id", on_change=forget_the_other_project)
        st.session_state.project = projects[project_id]
        with st.popover("New project", icon=":material/add:", type="tertiary"):
            show_new_project()


def show_menu(pages):
    for group, entries in pages.items():
        with st.container(gap="xxsmall"):
            st.caption(group)
            for page in entries:
                st.page_link(page, width="stretch")


def show_first_project():
    st.title("Welcome to ProxAI")
    st.write("Start with a project. It stands for one app or one team, and has its own API keys, saved answers and members.")
    with st.container(border=True, width=440):
        show_new_project()


def show_new_project():
    with st.form("new project", border=False, clear_on_submit=True):
        name = st.text_input("Name of the project", placeholder="Banyan")
        if st.form_submit_button("Create project", type="primary"):
            st.session_state.new_project = api_client.create_project(name)["id"]
            forget_the_other_project()
            st.rerun()


def forget_the_other_project():
    for key in ("history", "failover_logs", "new_key"):
        st.session_state.pop(key, None)


st.set_page_config(page_title="ProxAI", page_icon="icon.svg", layout="wide",
                   menu_items={"About": "ProxAI: the complete LLM gateway for your apps."})
st.html(Path("style.css"))
st.logo("logo.svg", size="large")
try:
    if "tokens" in st.session_state:
        show_dashboard()
    else:
        st.navigation([st.Page("views/start.py", title="ProxAI")], position="hidden").run()
except GatewayError as error:
    st.error(str(error), icon=":material/error:")
    st.button("Try again")  # any click runs the page again
