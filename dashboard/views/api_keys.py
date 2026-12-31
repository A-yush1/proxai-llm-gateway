"""Which apps may ask?"""
import pandas as pd
import streamlit as st

import api_client
from components import confirm, show_header
from get_started import show_examples, show_new_key


def show_key(key, requests):
    created = pd.to_datetime(key["created_at"]).tz_convert(st.context.timezone)
    with st.container(border=True, horizontal=True, vertical_alignment="center"):
        with st.container(gap="xxsmall"):
            st.text(key["name"])  # not markdown, because people choose these names themselves
            st.caption(f"Created on {created:%d %b %Y} · {requests:,} requests in the last 7 days")
        if st.session_state.project["role"] == "OWNER":
            if confirm("Revoke", "Apps that use this key stop working at once.", key["id"]):
                api_client.revoke_key(key["id"])
                st.rerun()


show_header("API keys", "Give each app its own key. An app sends it with every question. With a key, nobody can read "
                        "your requests or change the project.")
left, right = st.columns(2, gap="large")
with left:
    requests = {app["name"]: app["requests"] for app in api_client.get_usage("WEEK")["apps"]}
    keys = api_client.get_keys()
    for key in keys:
        show_key(key, requests.get(key["name"], 0))
    if not keys:
        st.info("No app can ask yet. Create the first key.")
with right:
    with st.container(border=True):
        st.subheader("New key")
        show_new_key()
    with st.container(border=True):
        st.subheader("How an app uses it")
        show_examples()
