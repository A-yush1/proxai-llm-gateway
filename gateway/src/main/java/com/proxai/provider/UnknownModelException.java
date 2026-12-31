package com.proxai.provider;

import java.util.Set;
import java.util.TreeSet;

public class UnknownModelException extends RuntimeException {

    public UnknownModelException(String model, Set<String> knownModels) {
        super("Unknown model '" + model + "'. Use one of these: " + String.join(", ", new TreeSet<>(knownModels)));
    }
}
