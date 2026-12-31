package com.proxai.provider;

/** The user has already read the beginning, so another model cannot take over. */
public class AnswerBrokeOffException extends RuntimeException {

    public AnswerBrokeOffException(Throwable cause) {
        super("The answer broke off. Please ask again.", cause);
    }
}
