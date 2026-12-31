package com.proxai.security;

import org.springframework.http.HttpStatus;

import com.proxai.common.RefusedException;

/**
 * Who is asking, and for which project. The name, such as "key:5" or "user:7", is used to count requests.
 * The app is for the log: the name of the API key, or "Dashboard" for a person.
 */
public record Caller(long projectId, Role role, String name, String app) {

    public void mustBeOwner() {
        if (role != Role.OWNER) {
            throw new RefusedException(HttpStatus.FORBIDDEN, "Only an owner of the project may do this");
        }
    }
}
