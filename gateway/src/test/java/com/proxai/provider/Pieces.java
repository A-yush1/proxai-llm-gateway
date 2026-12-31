package com.proxai.provider;

import java.util.ArrayList;
import java.util.List;

/** A reader that remembers what it has read. */
class Pieces implements AnswerReader {

    final List<String> all = new ArrayList<>();

    @Override
    public void read(String piece) {
        all.add(piece);
    }

    @Override
    public boolean hasStarted() {
        return !all.isEmpty();
    }
}
