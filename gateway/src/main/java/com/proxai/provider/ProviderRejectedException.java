package com.proxai.provider;

public class ProviderRejectedException extends RuntimeException {

    public ProviderRejectedException(Throwable cause) {
        super("The AI provider did not accept this request", cause);
    }
}
