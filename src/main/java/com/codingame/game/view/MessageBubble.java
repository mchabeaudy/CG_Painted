package com.codingame.game.view;

import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.RoundedRectangle;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;

/**
 * The message of a robot in a dark bubble, above it (below it on the top row). The bubble is moved
 * sideways when needed, so that it stays on the board.
 */
final class MessageBubble {

    private static final int MIN_FONT_SIZE = 16;
    private static final int MAX_FONT_SIZE = 24;
    private static final String NARROW = " .,;:!|'`ijlIft()[]";
    private static final String WIDE = "mwMW@%";

    private final Grid grid;
    private final int fontSize;
    private final Group group;
    private final RoundedRectangle background;
    private final Text text;
    private String shownMessage = "";
    private int width;
    private int height;
    private int shownX;
    private int shownY;

    MessageBubble(GraphicEntityModule graphics, Grid grid, int borderColor) {
        this.grid = grid;
        fontSize = Math.max(MIN_FONT_SIZE, Math.min(MAX_FONT_SIZE, grid.tile() * 2 / 5));
        background = graphics.createRoundedRectangle()
                .setRadius(8).setWidth(1).setHeight(1)
                .setFillColor(Palette.BACKDROP).setAlpha(0.88)
                .setLineColor(borderColor).setLineWidth(2);
        text = graphics.createText("")
                .setFontFamily(Palette.FONT).setFontSize(fontSize).setFontWeight(FontWeight.BOLD)
                .setFillColor(0xFFFFFF).setTextAlign(TextAlign.CENTER)
                .setAnchor(0.5);
        group = graphics.createGroup(background, text).setAlpha(0);
    }

    Group group() {
        return group;
    }

    /** Shows {@code message} (none when empty) for a robot that ends its turn on column {@code x}, row {@code y}. */
    void show(String message, int x, int y) {
        if (!message.equals(shownMessage)) {
            if (message.isEmpty() || shownMessage.isEmpty()) {
                group.setAlpha(message.isEmpty() ? 0 : 1, Curve.NONE);
            }
            shownMessage = message;
            if (!message.isEmpty()) {
                resize(MessageLines.split(message));
            }
        }
        if (message.isEmpty()) {
            return;
        }
        int half = width / 2;
        int center = grid.centerX(x);
        int bubbleX = Math.max(half, Math.min(grid.width() - half, center)) - center;
        int distance = grid.tile() * 58 / 100 + height / 2;
        int bubbleY = y == 0 ? distance : -distance;
        if (bubbleX != shownX || bubbleY != shownY) {
            shownX = bubbleX;
            shownY = bubbleY;
            group.setX(bubbleX, Curve.NONE).setY(bubbleY, Curve.NONE);
        }
    }

    private void resize(String lines) {
        double longest = 0;
        int count = 0;
        for (String line : lines.split("\n")) {
            longest = Math.max(longest, line.codePoints().mapToDouble(MessageBubble::characterWidth).sum());
            count++;
        }
        width = (int) Math.ceil(longest * fontSize) + fontSize;
        height = count * fontSize * 5 / 4 + fontSize / 2;
        text.setText(lines);
        background.setWidth(width, Curve.NONE).setHeight(height, Curve.NONE)
                .setX(-width / 2, Curve.NONE).setY(-height / 2, Curve.NONE);
    }

    /** Approximate width of a bold character, in font sizes (the referee cannot measure a text). */
    private static double characterWidth(int character) {
        if (character > 0x2FF) {
            return 1.25;
        }
        if (NARROW.indexOf(character) >= 0) {
            return 0.33;
        }
        if (WIDE.indexOf(character) >= 0) {
            return 0.95;
        }
        return Character.isUpperCase(character) ? 0.72 : 0.59;
    }
}
