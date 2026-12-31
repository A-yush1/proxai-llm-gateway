package com.proxai.common;

import java.security.SecureRandom;
import java.util.HexFormat;

public class RandomToken {

    private static final SecureRandom random = new SecureRandom();

    /** 64 characters that nobody can guess. */
    public static String create() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
