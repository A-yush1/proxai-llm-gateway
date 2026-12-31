"""Who may see and change this project?"""
import streamlit as st

import api_client
from components import confirm, show_header

is_owner = st.session_state.project["role"] == "OWNER"
show_header("Members", "Members can read everything, ask and create keys. Only owners can revoke keys, delete the saved "
                       "answers and change this list.")
with st.container(width=640):
    for member in api_client.get_members():
        is_me = member["email"] == st.session_state.email
        with st.container(border=True, horizontal=True, vertical_alignment="center"):
            st.text(member["email"] + (" (you)" if is_me else ""), width="stretch")
            st.badge(member["role"].capitalize(), color="blue" if member["role"] == "OWNER" else "gray")
            if is_owner and not is_me and confirm("Remove", "This person loses access at once.", member["user_id"]):
                api_client.remove_member(member["user_id"])
                st.rerun()

    if is_owner:
        with st.form("new member", border=False, clear_on_submit=True):
            left, right = st.columns([4, 1], vertical_alignment="bottom")
            email = left.text_input("New member", placeholder="Email of a person with an account")
            if right.form_submit_button("Add", type="primary", width="stretch"):
                api_client.add_member(email.strip())
                st.rerun()
