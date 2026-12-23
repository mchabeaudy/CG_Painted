package com.codingame.game.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessageLinesTest {

    @Test
    void aShortMessageStaysOnOneLine() {
        assertEquals("", MessageLines.split(""));
        assertEquals("exactly twenty chars", MessageLines.split("exactly twenty chars"));
    }

    @Test
    void aLongMessageIsCutAtTheSpaceClosestToItsMiddle() {
        assertEquals("going to paint the\ntop left corner now", MessageLines.split("going to paint the top left corner now"));
    }

    @Test
    void aMessageWithoutUsableSpaceIsCutInHalf() {
        assertEquals("a".repeat(20) + "\n" + "a".repeat(20), MessageLines.split("a".repeat(40)));
        assertEquals("a " + "b".repeat(18) + "\n" + "b".repeat(20), MessageLines.split("a " + "b".repeat(38)));
    }

    @Test
    void anEmojiIsNeverCut() {
        String robot = "\uD83E\uDD16";
        assertEquals(robot.repeat(20) + "\n" + robot.repeat(20), MessageLines.split(robot.repeat(40)));
    }
}
