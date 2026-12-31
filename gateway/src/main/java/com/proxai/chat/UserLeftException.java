package com.proxai.chat;

/** The user closed the connection before the answer was complete. */
public class UserLeftException extends RuntimeException {

    public UserLeftException(Throwable cause) {
        super("The user has left", cause);
    }
}
