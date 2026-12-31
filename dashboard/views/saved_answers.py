"""What is stored?"""
import pandas as pd
import streamlit as st

import api_client
from components import confirm, show_header

show_header("Saved answers", "Answers stay for 24 hours, without personal data. The next equal or similar question gets "
                             "them for free.")
entries = api_client.get_cache()
if not entries:
    st.info("Nothing is saved yet. Ask something in the Playground or in your app.")
    st.stop()

count, button = st.columns([4, 1], vertical_alignment="center")
count.metric("Saved questions", f"{len(entries):,}")
if st.session_state.project["role"] == "OWNER":  # the gateway checks this too
    with button:
        if confirm("Delete all", "All saved answers of this project will be deleted. The next questions are paid for "
                                 "again.", "answers", icon=":material/delete:"):
            api_client.clear_cache()
            st.rerun()

table = pd.DataFrame(entries)[["saved_at", "question", "answer"]]
table["saved_at"] = pd.to_datetime(table["saved_at"], format="ISO8601").dt.tz_convert(st.context.timezone)
st.dataframe(table, hide_index=True, column_config={
    "saved_at": st.column_config.DatetimeColumn("Saved", format="D MMM, HH:mm:ss", width="small"),
    "question": st.column_config.TextColumn("Question", width="medium"),
    "answer": st.column_config.TextColumn("Answer", width="large"),
})
st.caption("The newest 200 questions. Very long ones are not listed, because only equal requests can find them.")
