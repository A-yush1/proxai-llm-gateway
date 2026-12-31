"""Runs the real pages and the real search. Only ProxAI's replies are pretended.

docker compose run --rm company-app python -m unittest
"""
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import httpx2 as httpx
from openai import OpenAI
from streamlit.testing.v1 import AppTest

import assistant
import search
import settings

HANDBOOK = search.Handbook(settings.SAMPLE["document"])


def titles(sections):
    return [section.title for section in sections]


class SearchTest(unittest.TestCase):

    def test_finds_the_section_by_its_meaning(self):
        self.assertEqual("Sick leave", titles(HANDBOOK.find("When do I need a doctor's note?"))[0])
        self.assertEqual("Expenses", titles(HANDBOOK.find("When is my reimbursement paid?"))[0])  # no word is equal

    def test_cuts_at_the_headings(self):
        sections = search.cut("# Rules\n\n## Leave\nYou get 18 days.\n\n### Travel\nTake the train.\n")

        self.assertEqual(["Leave", "Travel"], titles(sections))  # "Rules" has no text of its own
        self.assertEqual("You get 18 days.", sections[0].text)

    def test_cuts_a_long_text_between_two_sentences(self):
        sections = search.cut("Every lamp has a number on it. " * 50)  # 350 words, and no headings

        self.assertEqual([147, 147, 56], [len(section.text.split()) for section in sections])
        self.assertTrue(all(section.text.endswith("on it.") for section in sections))
        self.assertEqual("Every lamp has a number on …", sections[0].title)

    def test_reads_text_files(self):
        self.assertEqual("Größe", search.read("rules.txt", "Größe".encode()))


class AssistantTest(unittest.TestCase):
    """Uses the real OpenAI library, but its requests end here."""

    def setUp(self):
        client = lambda **options: OpenAI(**options, http_client=httpx.Client(transport=httpx.MockTransport(self.proxai)))
        patcher = patch("assistant.OpenAI", client)
        patcher.start()
        self.addCleanup(patcher.stop)
        self.requests = []
        self.pieces = [{"content": "From the "}, {"content": "third day."}, {}]
        self.error = None

    def proxai(self, request):
        self.requests.append(request)
        if self.error:
            return httpx.Response(self.error, json={"error": {"message": "Too many requests.", "type": "rate_limited"}})
        events = [{"id": "1", "choices": [{"index": 0, "delta": piece}]} for piece in self.pieces]
        body = "".join(f"data: {json.dumps(event)}\n\n" for event in events) + "data: [DONE]\n\n"
        return httpx.Response(200, headers={"Content-Type": "text/event-stream", "X-Request-Id": "id-1", "X-Cache": "HIT"},
                              text=body)

    def test_asks_with_the_key_and_the_sections(self):
        pieces, request_id, was_saved = assistant.ask("pxai_1", "When?", HANDBOOK.find("doctor's note"))

        self.assertEqual("From the third day.", "".join(pieces))
        self.assertEqual(("id-1", True), (request_id, was_saved))
        self.assertEqual("Bearer pxai_1", self.requests[0].headers["Authorization"])
        system, user = json.loads(self.requests[0].content)["messages"]
        self.assertIn("## Sick leave\nYou get 10 days", system["content"])
        self.assertEqual("When?", user["content"])  # alone, so that ProxAI compares only the question

    def test_equal_sections_make_an_equal_request(self):
        sections = HANDBOOK.sections[:3]
        assistant.ask("pxai_1", "When?", sections)
        assistant.ask("pxai_1", "When?", sections[::-1])

        self.assertEqual(self.requests[0].content, self.requests[1].content)

    def test_can_ask_for_a_new_answer(self):
        assistant.ask("pxai_1", "When?", [], fresh=True)

        self.assertEqual("no-cache", self.requests[0].headers["Cache-Control"])

    def test_explains_an_error(self):
        self.error = 429
        with self.assertRaisesRegex(assistant.AssistantError, "^Too many requests.$"):
            assistant.ask("pxai_1", "When?", [])
        self.assertEqual(1, len(self.requests))  # it does not try again by itself


class PagesTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        file = patch("settings.FILE", Path(folder.name) / "data" / "settings.json")
        file.start()
        self.addCleanup(file.stop)
        ask = patch("assistant.ask", side_effect=lambda *_, **__: (iter(["You get ", "18 days."]), "c3da2bc6-1", False))
        self.ask = ask.start()
        self.addCleanup(ask.stop)

    def open(self, page=None):
        app = AppTest.from_file("app.py", default_timeout=20).run()
        if page:
            app.switch_page(page).run()
        self.assertFalse(app.exception)
        return app

    def html(self, app):
        return " ".join(element.value for element in app.get("html"))

    def button(self, app, label):
        return next(button for button in app.button if button.label == label)

    def test_first_asks_for_a_key(self):
        app = self.open()
        self.assertIn("One step before", self.html(app))
        self.assertEqual(0, len(app.chat_input))

        app = self.open("views/setup.py")
        app.text_input[0].input(" pxai_123456 ")
        self.button(app, "Test and save").click().run()
        self.assertEqual("pxai_123456", settings.load()["key"])
        self.assertIn("… 3456", app.markdown[0].value)

    def test_does_not_save_a_key_that_does_not_work(self):
        self.ask.side_effect = assistant.AssistantError("This API key is not valid")
        app = self.open("views/setup.py")
        app.text_input[0].input("pxai_wrong")
        self.button(app, "Test and save").click().run()

        self.assertIn("This API key is not valid", app.error[0].value)
        self.assertEqual("", settings.load()["key"])

    def test_answers_and_shows_the_rule(self):
        settings.save(key="pxai_1")
        app = self.open()
        app.chat_input[0].set_value("How many days of <b>annual</b> leave do I get?").run()

        self.assertFalse(app.exception)
        self.assertEqual("You get 18 days.", app.markdown[0].value)
        page = self.html(app)
        self.assertIn("&lt;b&gt;annual&lt;/b&gt;", page)  # shown as text, never run as HTML
        self.assertIn("Every employee gets 18 days", page)
        self.assertIn("New answer", app.caption[1].value)
        self.assertIn("Request c3da2bc6", app.caption[1].value)

        self.button(app, "Ask again").click().run()
        self.assertTrue(self.ask.call_args.args[3])
        self.assertEqual(2, len(app.session_state["history"]))

    def test_an_example_is_asked_after_one_click(self):
        settings.save(key="pxai_1")
        app = self.open()
        app.button[0].click().run()

        self.assertEqual(app.session_state["history"][0]["question"], "When do I need a doctor's note?")

    def test_says_when_the_handbook_does_not_know(self):
        settings.save(key="pxai_1")
        self.ask.side_effect = lambda *_: (iter([assistant.NOT_FOUND]), "id-1", False)
        app = self.open()
        app.chat_input[0].set_value("Is there a gym?").run()

        self.assertIn("ask the HR team", app.markdown[1].value)
        self.assertNotIn("<details", self.html(app))

    def test_shows_an_error_in_the_chat(self):
        settings.save(key="pxai_1")
        self.ask.side_effect = assistant.AssistantError("Too many requests.")
        app = self.open()
        app.chat_input[0].set_value("When?").run()

        self.assertEqual("Too many requests.", app.error[0].value)

    def test_uses_another_handbook(self):
        app = self.open("views/setup.py")
        app.file_uploader[0].set_value(("rules.md", b"## Lunch\nLunch is free.\n", "text/markdown"))
        self.button(app, "Use this file").click().run()
        self.assertEqual("rules.md", settings.load()["name"])
        self.assertIn("Lunch is free.", self.html(app))

        self.button(app, "Go back to the sample handbook").click().run()
        self.assertEqual("Banyan handbook", settings.load()["name"])

    def test_a_visitor_changes_only_what_they_see(self):
        with patch("settings.PUBLIC", True):
            settings.save(key="pxai_ours")  # the first key counts for everybody
            visitor = self.open("views/setup.py")
            visitor.text_input[0].input("pxai_visitor")
            self.button(visitor, "Test and save").click().run()

            self.assertIn("… itor", visitor.markdown[0].value)
            self.assertIn("… ours", self.open("views/setup.py").markdown[0].value)

    def test_refuses_a_file_without_text(self):
        for content in (b"  \n", b"# Only a title\n"):
            app = self.open("views/setup.py")
            app.file_uploader[0].set_value(("scan.txt", content, "text/plain"))
            self.button(app, "Use this file").click().run()

            self.assertIn("Is it a scan?", app.error[0].value)
        self.assertEqual("Banyan handbook", settings.load()["name"])


if __name__ == "__main__":
    unittest.main()
