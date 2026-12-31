"""Is it working, and is it worth it?"""
import altair as alt
import pandas as pd
import streamlit as st

import api_client
from components import PERIODS, RESULTS, choose_period, draw_bars, duration, money, show_header, show_legend
from get_started import show_get_started
from line import show_flow


def show_number(column, name, value, context, help=None):
    column.metric(name, value, context, delta_color="off", delta_arrow="off", border=True, help=help)


def show_numbers(totals):
    accepted = totals["requests"] - totals["limited"] - totals["blocked"]
    avoided = totals["exact_hits"] + totals["semantic_hits"] + totals["merged"]
    calls, saved, requests, slow = st.columns(4)
    show_number(calls, "Calls avoided", f"{percent(avoided, accepted):.1f}%", f"{avoided:,} of {accepted:,}",
                help="Accepted requests that did not need a provider, because their answer was saved or shared.")
    show_number(saved, "Money saved", money(totals["saved_usd"]), f"{money(totals['cost_usd'])} spent",
                help="An estimate: what the avoided calls would have cost at the provider.")
    show_number(requests, "Requests", f"{totals['requests']:,}", f"{totals['tokens']:,} tokens paid")
    show_number(slow, "Slow answers (p95)", duration(totals["p95_ms"]), "95 of 100 are faster")
    if totals["unknown_cost"]:
        st.caption(f"{totals['unknown_cost']:,} answers have an unknown price and are missing in the costs.")


def percent(part, whole):
    return 100 * part / whole if whole else 0


def draw_timeline(timeline):
    bars = pd.DataFrame(timeline).rename(columns={status: result["word"] for status, result in RESULTS.items()})
    words = [result["word"] for result in RESULTS.values()]
    # Altair wants one row per coloured piece, not one row per time.
    pieces = bars.melt(id_vars="time", value_vars=words, var_name="Result", value_name="Requests")
    pieces = pieces[pieces["Requests"] > 0]
    pieces["Place"] = pieces["Result"].map(words.index)  # the order of the colours inside a bar
    whole_period = [bars["time"].iloc[0], bars["time"].iloc[-1]]  # so that quiet times stay visible as gaps

    chart = alt.Chart(pieces).mark_bar(
        size=alt.expr(f"min(24, 0.7 * width / {len(bars)})"), cornerRadiusEnd=4,
    ).encode(
        x=alt.X("time:T", title=None, scale=alt.Scale(domain=whole_period, padding=16),
                axis=alt.Axis(grid=False, tickCount=min(len(bars), 12))),
        y=alt.Y("Requests:Q", title=None, axis=alt.Axis(tickMinStep=1)),
        # The colours come from the theme, one list for light and one for dark: .streamlit/config.toml
        color=alt.Color("Result:N", scale=alt.Scale(domain=words), legend=None),
        order=alt.Order("Place:Q"),
        tooltip=[alt.Tooltip("time:T", title="From", format="%d %b, %H:%M"), "Result:N", "Requests:Q"],
    )
    show_legend({status: result["word"] for status, result in RESULTS.items() if bars[result["word"]].any()})
    st.altair_chart(chart, height=300)

    with st.expander("Show the numbers"):
        st.dataframe(bars, hide_index=True)


def show_apps(apps):
    st.subheader("Apps")
    table = pd.DataFrame([{"App": app["name"], "Requests": app["requests"],
                           "Avoided": percent(app["avoided"], app["accepted"]), "Saved": money(app["saved_usd"])}
                          for app in apps])
    st.dataframe(table, hide_index=True, column_config={
        "Requests": st.column_config.NumberColumn(width=70), "Saved": st.column_config.TextColumn(width=80),
        "Avoided": st.column_config.ProgressColumn(format="%.0f%%", min_value=0, max_value=100, width=95)})
    st.caption("An app has the name of its API key. “Dashboard” are the Playground and the Lab.")


def show_speed(from_cache, from_provider):
    st.subheader("Typical time")
    slowest = max(from_cache or 0, from_provider or 0)
    draw_bars([(name, ms / slowest, colour, duration(ms)) for name, ms, colour in
               [("Saved answer", from_cache, "green"), ("Provider", from_provider, "blue")] if ms])
    if from_cache and from_provider:
        st.caption(f"A saved answer is about {from_provider / from_cache:.0f} times as fast. "
                   "Half of all answers were faster than these times (p50).")


@st.fragment(run_every=5)  # this part of the page runs again every 5 seconds
def show_report(period):
    report = api_client.get_usage(period)
    totals = report["totals"]
    if totals["requests"] == 0:
        st.info(f"No requests in the {PERIODS[period].lower()}.")
        return

    show_numbers(totals)
    with st.container(border=True):
        st.subheader("Where the requests ended")
        show_flow(totals, report["providers"])

    timeline, side = st.columns([5, 4], gap="large")
    with timeline:
        st.subheader("Requests over time")
        draw_timeline(report["timeline"])
    with side:
        show_apps(report["apps"])
        show_speed(totals["p50_cache_ms"], totals["p50_provider_ms"])


if api_client.get_usage("WEEK")["totals"]["requests"] == 0:
    show_get_started()
else:
    if "first_app" in st.session_state:
        st.toast(f"The first request has arrived, from “{st.session_state.pop('first_app')}”.", icon=":material/celebration:")
    with st.container(horizontal=True, horizontal_alignment="distribute", vertical_alignment="bottom"):
        with st.container(width="content"):
            show_header("Overview", "Is the gateway working, and is it worth it?")
        period = choose_period()
    show_report(period)
