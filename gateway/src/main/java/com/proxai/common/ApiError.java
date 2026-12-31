package com.proxai.common;

public record ApiError(Detail error) {

    public record Detail(String message, String type) {
    }

    public static ApiError of(String message, String type) {
        return new ApiError(new Detail(message, type));
    }
}
