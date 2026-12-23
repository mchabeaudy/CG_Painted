package com.codingame.game.view;

/**
 * Splits the message of a robot into at most two lines, so that the whole message (at most
 * {@link com.codingame.game.action.Action#MAX_MESSAGE_LENGTH} characters) can be read.
 */
final class MessageLines {

    /** Longest message shown on a single line, in characters. */
    static final int ONE_LINE = 20;
    /** Longest line made by cutting at a space; when no space allows it the message is cut in half. */
    static final int MAX_LINE = 24;

    private MessageLines() {
    }

    /** The message, with a line break at the space closest to its middle when it is long. */
    static String split(String message) {
        int length = length(message);
        if (length <= ONE_LINE) {
            return message;
        }
        String best = null;
        int bestLongest = MAX_LINE + 1;
        for (int i = message.indexOf(' '); i >= 0; i = message.indexOf(' ', i + 1)) {
            String first = message.substring(0, i);
            String second = message.substring(i + 1);
            int longest = Math.max(length(first), length(second));
            if (longest < bestLongest) {
                bestLongest = longest;
                best = first + "\n" + second;
            }
        }
        if (best != null) {
            return best;
        }
        int half = message.offsetByCodePoints(0, (length + 1) / 2);
        return message.substring(0, half) + "\n" + message.substring(half);
    }

    /** Number of characters: an emoji counts for one. */
    private static int length(String text) {
        return text.codePointCount(0, text.length());
    }
}
