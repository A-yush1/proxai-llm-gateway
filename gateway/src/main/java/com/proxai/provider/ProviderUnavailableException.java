package com.proxai.provider;

public class ProviderUnavailableException extends RuntimeException {

    public ProviderUnavailableException(Throwable cause) {
        super("No AI provider is available. Please try again later.", cause);
    }
}
