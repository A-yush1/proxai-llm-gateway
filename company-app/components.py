"""Pieces that both pages use."""
import html

import streamlit as st

import search


@st.cache_resource(max_entries=5)  # cut and measured only once for each document, for all users together
def open_handbook(document):
    return search.Handbook(document)


def show_sections(sections, open_first=False):
    """One line per section. A click opens the exact text."""
    st.html("".join(f"""
        <details class="section" {"open" if open_first and section is sections[0] else ""}>
            <summary>{html.escape(section.title)}</summary>
            <p>{html.escape(section.text)}</p>
        </details>""" for section in sections))
