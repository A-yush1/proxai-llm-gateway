"""Try each part of the gateway on its own."""
import streamlit as st

from components import show_header, show_rate_limit
from lab import at_once, failover, safety, same_meaning

EXPERIMENTS = {"Same meaning?": same_meaning, "Safe to send?": safety, "A provider fails": failover, "50 at once": at_once}

show_header("Lab", "Four experiments. Each one shows a single part of the gateway at work.")
tabs = st.tabs(list(EXPERIMENTS), key="experiment", on_change="rerun")  # so that only the open tab does its work
for tab, experiment in zip(tabs, EXPERIMENTS.values()):
    if tab.open:
        with tab:
            experiment.show()
show_rate_limit()
