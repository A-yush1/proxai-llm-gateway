package com.proxai.ai;

/** Does not say which sentence was the reason, because that would help an attacker. The dashboard shows it. */
public class PromptInjectionException extends RuntimeException {

    public PromptInjectionException() {
        super("This message was blocked, because it looks like an attempt to change the rules of the AI model.");
    }
}
