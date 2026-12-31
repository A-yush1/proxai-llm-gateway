"""What the app remembers after a restart: its ProxAI key and the handbook."""
import json
import os
from pathlib import Path

import streamlit as st

FILE = Path("data/settings.json")  # on the server. The browser never gets the key.
PUBLIC = os.getenv("PUBLIC") == "yes"  # on the internet, where everybody can open the page Setup
SAMPLE = {"name": "Banyan handbook", "document": Path("handbook.md").read_text(encoding="utf-8")}


def load():
    saved = json.loads(FILE.read_text(encoding="utf-8")) if FILE.exists() else {}
    return {"key": "", **SAMPLE, **saved, **st.session_state.get("own_settings", {})}


def save(**changes):
    if PUBLIC and load()["key"]:  # the first key is ours. After that, visitors change only what they see themselves
        st.session_state.own_settings = st.session_state.get("own_settings", {}) | changes
        return
    FILE.parent.mkdir(exist_ok=True)
    FILE.write_text(json.dumps(load() | changes), encoding="utf-8")
