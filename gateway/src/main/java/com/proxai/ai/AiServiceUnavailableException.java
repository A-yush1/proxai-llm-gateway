package com.proxai.ai;

public class AiServiceUnavailableException extends RuntimeException {

    public AiServiceUnavailableException(Throwable cause) {
        super("The AI service is not available. Without it, new questions are not sent, because they could contain "
                + "personal data.", cause);
    }
}
