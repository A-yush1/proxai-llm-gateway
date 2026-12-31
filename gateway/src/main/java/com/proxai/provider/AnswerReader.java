package com.proxai.provider;

/** Gets the pieces of an answer while the model is still writing it. */
public interface AnswerReader {

    /** For apps that want the whole answer at once. */
    AnswerReader NOBODY = new AnswerReader() {
        @Override
        public void read(String piece) {
        }

        @Override
        public boolean hasStarted() {
            return false;
        }
    };

    void read(String piece);

    /** True after the first piece. From then on, no other provider can take over. */
    boolean hasStarted();
}
