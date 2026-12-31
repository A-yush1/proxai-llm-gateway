"""Finds personal data in a text and puts a label in its place."""
from presidio_analyzer import AnalyzerEngine, RecognizerRegistry
from presidio_analyzer.nlp_engine import NlpEngineProvider
from presidio_analyzer.predefined_recognizers import (
    CreditCardRecognizer, EmailRecognizer, InAadhaarRecognizer, InPanRecognizer, PhoneRecognizer)
from presidio_anonymizer import AnonymizerEngine
from presidio_anonymizer.entities import OperatorConfig

LABELS = {
    "EMAIL_ADDRESS": "[EMAIL]",
    "PHONE_NUMBER": "[PHONE]",
    "CREDIT_CARD": "[CARD]",
    "IN_AADHAAR": "[AADHAAR]",
    "IN_PAN": "[PAN]",
}
LOWEST_SCORE = 0.4  # Presidio says how sure it is, from 0 to 1. Below this it is only guessing.

recognizers = [
    EmailRecognizer(),
    PhoneRecognizer(supported_regions=("IN", "US")),
    CreditCardRecognizer(),
    InAadhaarRecognizer(),
    InPanRecognizer(),
]
language_model = NlpEngineProvider(nlp_configuration={
    "nlp_engine_name": "spacy",
    "models": [{"lang_code": "en", "model_name": "en_core_web_sm"}],
}).create_engine()
language_model.nlp["en"].disable_pipes("parser", "ner")  # they find grammar and names, which we do not use

analyzer = AnalyzerEngine(RecognizerRegistry(recognizers), language_model, default_score_threshold=LOWEST_SCORE)
anonymizer = AnonymizerEngine()
operators = {kind: OperatorConfig("replace", {"new_value": label}) for kind, label in LABELS.items()}


def mask(text):
    """Returns the text without personal data, and the labels that were put in."""
    found = analyzer.analyze(text, language="en")
    result = anonymizer.anonymize(text, found, operators)
    return result.text, [LABELS[item.entity_type] for item in result.items]


mask("The first call is slow, so we make it here: a@b.com, 98765 43210")
