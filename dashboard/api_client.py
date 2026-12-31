"""The only file that talks to other programs."""
import json
import os
import threading
from concurrent.futures import ThreadPoolExecutor

import requests
import streamlit as st
from streamlit.runtime.scriptrunner import add_script_run_ctx, get_script_run_ctx

GATEWAY_URL = os.getenv("GATEWAY_URL", "http://localhost:8080")
FAKE_PROVIDER_URL = os.getenv("FAKE_PROVIDER_URL", "http://localhost:9000")
refreshing = threading.Lock()
TIMEOUT_SECONDS = (3, 60)  # to connect, to answer. The gateway may try three providers, for 10 seconds each.


class GatewayError(Exception):
    """Carries a message that can be shown to the user."""

    def __init__(self, message, request_id=None):
        super().__init__(message)
        self.request_id = request_id


def register(email, password):
    start_session(email, "/auth/register", password)


def log_in(email, password):
    start_session(email, "/auth/login", password)


def start_session(email, path, password):
    tokens = check(send("POST", path, json={"email": email, "password": password})).json()
    st.session_state.clear()
    st.session_state.email = email.lower()
    st.session_state.tokens = tokens


def log_out():
    send("POST", "/auth/logout", json={"refresh_token": st.session_state.tokens["refresh_token"]})
    st.session_state.clear()


def get_projects():
    return get("/account/projects")


def create_project(name):
    return call("POST", "/account/projects", json={"name": name}).json()


def get_keys():
    return get("/api/keys")


def create_key(name):
    return call("POST", "/api/keys", json={"name": name}).json()["key"]


def revoke_key(key_id):
    call("DELETE", f"/api/keys/{key_id}")


def get_members():
    return get("/api/members")


def add_member(email):
    call("POST", "/api/members", json={"email": email})


def remove_member(user_id):
    call("DELETE", f"/api/members/{user_id}")


def ask(question, model, skip_cache):
    """Returns the answer and the id of the request."""
    response = send_question(question, model, skip_cache, stream=False)
    return response.json()["choices"][0]["message"]["content"], response.headers["X-Request-Id"]


def ask_live(question, model, skip_cache):
    """Returns the pieces of the answer, each as soon as it arrives, and the id of the request."""
    response = send_question(question, model, skip_cache, stream=True)
    request_id = response.headers["X-Request-Id"]
    return read_pieces(response, request_id), request_id


def send_question(question, model, skip_cache, stream):
    body = {"model": model, "messages": [{"role": "user", "content": question}], "stream": stream}
    headers = {"Cache-Control": "no-cache"} if skip_cache else {}
    return call("POST", "/v1/chat/completions", headers, json=body, stream=stream)


def read_pieces(response, request_id):
    try:
        with response:  # hangs up when nobody wants to read on. Then the gateway stops too.
            for line in response.iter_lines():
                if line.startswith(b"data: {"):
                    event = json.loads(line.removeprefix(b"data: "))
                    if "error" in event:
                        raise GatewayError(event["error"]["message"], request_id)
                    yield event["choices"][0]["delta"].get("content", "")
    except requests.RequestException:
        raise GatewayError("The connection to the gateway broke.", request_id)


def ask_at_once(question, model, skip_cache, times):
    """Sends the same question many times at the same moment. Returns the ids of the requests."""
    def ask_one(_):
        try:
            return ask(question, model, skip_cache)[1]
        except GatewayError as e:
            return e.request_id

    # The login is in Streamlit's session, which a new thread cannot see until we connect the two.
    with ThreadPoolExecutor(times, initializer=add_script_run_ctx, initargs=(None, get_script_run_ctx())) as threads:
        return set(threads.map(ask_one, range(times)))


def get_usage(period):
    return get("/api/usage", params={"period": period})


def get_requests(period):
    return get("/api/requests", params={"period": period})


def get_request(request_id):
    return get(f"/api/requests/{request_id}")


def get_rate_limit():
    return get("/api/rate-limit")


def get_cache():
    return get("/api/cache")


def compare(question, other_question):
    return call("POST", "/api/cache/compare", json={"question": question, "other_question": other_question}).json()


def clear_cache():
    call("DELETE", "/api/cache")


def check_safety(text):
    return call("POST", "/api/safety-check", json={"role": "user", "content": text}).json()


def get_providers():
    return get("/api/providers")


def get_modes():
    """How the fake provider behaves for each of the three names. None if it is not running."""
    try:
        return requests.get(f"{FAKE_PROVIDER_URL}/modes", timeout=2).json()
    except requests.RequestException:
        return None


def set_mode(provider, mode):
    requests.put(f"{FAKE_PROVIDER_URL}/modes/{provider}/{mode}", timeout=2)


def get(path, **options):
    with st.spinner("Loading"):  # only visible when it takes longer than half a second
        return call("GET", path, **options).json()


def call(method, path, headers=None, **options):
    """Sends a request as the user who is logged in. When the login token is too old, gets a new one and tries again."""
    token = st.session_state.tokens["access_token"]
    response = send(method, path, with_login(headers), **options)
    if response.status_code == 401:
        refresh_tokens(token)
        response = send(method, path, with_login(headers), **options)
    return check(response)


def with_login(headers):
    login = {"Authorization": f"Bearer {st.session_state.tokens['access_token']}"}
    if "project" in st.session_state:
        login["X-Project-Id"] = str(st.session_state.project["id"])
    return {**login, **(headers or {})}


def refresh_tokens(old_token):
    """A refresh token works only once. So when many threads need a new login token, only the first one may ask."""
    with refreshing:
        if st.session_state.tokens["access_token"] != old_token:
            return  # another thread was faster
        response = send("POST", "/auth/refresh", json={"refresh_token": st.session_state.tokens["refresh_token"]})
        if response.status_code == 401:
            st.session_state.clear()
            st.session_state.notice = "Your login has ended. Please log in again."
            st.rerun()
        st.session_state.tokens = check(response).json()


def send(method, path, headers=None, **options):
    try:
        return requests.request(method, GATEWAY_URL + path, headers=headers, timeout=TIMEOUT_SECONDS, **options)
    except requests.RequestException:
        raise GatewayError("The gateway is not answering. Start it with start.cmd and try again.")


def check(response):
    if not response.ok:
        raise GatewayError(error_message(response), response.headers.get("X-Request-Id"))
    return response


def error_message(response):
    try:
        return response.json()["error"]["message"]
    except (ValueError, KeyError, TypeError):
        return f"The gateway answered with an error (status {response.status_code})."
