"""What happened to each request?"""
import pandas as pd
import streamlit as st

import api_client
from components import RESULTS, choose_period, duration, show_header
from line import show_request

WORDS = [result["word"] for result in RESULTS.values()]


def to_row(log):
    return {
        "Time": log["created_at"],
        "App": log["app"],
        "Result": [RESULTS[log["status"]]["word"]],  # a list with one entry, because only lists can have colours
        "Number": log["id"][:8],  # the app shows it too, so an answer can be found here
        "Total time": duration(log["latency_ms"]),
        "Provider": log["provider"] or "–",
    }


@st.fragment(run_every=3)  # this part of the page runs again every 3 seconds
def show_list(period, status):
    key = f"requests {st.session_state.project['id']} {period} {status}"
    chosen = st.session_state[key].selection.rows if key in st.session_state else []
    if not chosen:  # while somebody reads one request, the list stands still, so that no row moves away
        logs = api_client.get_requests(period)
        st.session_state.logs = [log for log in logs if status in ("all", log["status"])]
    logs = st.session_state.logs
    if not logs:
        st.info("No such requests in this period. New ones appear here by themselves.")
        return

    table = pd.DataFrame([to_row(log) for log in logs])
    table["Time"] = pd.to_datetime(table["Time"]).dt.tz_convert(st.context.timezone)
    left, right = st.columns([9, 5], gap="medium")
    with left:
        st.dataframe(table, key=key, hide_index=True, height=min(50 + 35 * len(table), 640),
                     on_select="rerun", selection_mode="single-row", column_config={
                         "Time": st.column_config.DatetimeColumn(format="D MMM, HH:mm" if period == "WEEK" else "HH:mm:ss"),
                         "Result": st.column_config.MultiselectColumn(
                             options=WORDS, color=[result["badge"] for result in RESULTS.values()])})
    with right:
        if chosen:
            show_request(logs[chosen[0]])
        else:
            st.info("Click the box at the start of a row to see the way of that request.", icon=":material/arrow_back:")


show_header("Requests", "The newest 200 requests in the chosen period. New ones appear by themselves.")
with st.container(horizontal=True, vertical_alignment="center"):
    period = choose_period()
    status = st.selectbox("Result", ["all", *RESULTS], label_visibility="collapsed", width=200,
                          format_func=lambda s: "All results" if s == "all" else RESULTS[s]["word"])
show_list(period, status)
