package com.codingame.game.view;

import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Short lived effects drawn from pre-created pools: paint splashes, expanding rings, "+N" capture
 * pop-ups, the board flash, and the board shakes.
 */
final class Effects {

    private static final int SPLASH_POOL = 24;
    private static final int RING_POOL = 8;
    private static final int POPUP_POOL = 6;

    /** Captures at least this big flash and shake the board. */
    static final int BIG_CAPTURE = 15;

    private static final double SPLASH_ALPHA = 0.95;
    private static final double SPLASH_START_SCALE = 0.3;
    /** Rotation of a splash, in steps of this angle chosen from the square, so it looks random. */
    private static final double SPLASH_ROTATION_STEP = 0.6;

    private static final int POPUP_FONT_SIZE = 72;
    private static final int POPUP_STROKE = 12;
    private static final double POPUP_START_SCALE = 0.2;
    private static final double POPUP_GROWN = Timeline.CAPTURE_START + 0.2;
    private static final double POPUP_FADE_END = 0.3;
    /** Pixels kept between a pop-up and the borders of the board, at scale 1. */
    private static final int POPUP_MARGIN = 70;

    private static final double FLASH_ALPHA = 0.35;
    private static final double FLASH_PEAK = Timeline.CAPTURE_START + 0.06;
    private static final double FLASH_END = Timeline.CAPTURE_START + 0.3;

    private static final double SHAKE_DURATION = 0.2;
    private static final double SHAKE_STEP = 0.04;

    private final BoardContext board;

    private final List<Sprite> splashes = new ArrayList<>();
    private final List<Sprite> rings = new ArrayList<>();
    private final List<Text> popups = new ArrayList<>();
    /** Popups shown at the end of the previous turn, faded at the start of the next one. */
    private final List<Text> shownPopups = new ArrayList<>();
    private Rectangle flash;
    private int splashIndex;
    private int ringIndex;
    private int popupIndex;
    private final List<Shake> shakes = new ArrayList<>();

    /** A shake of the board starting at {@code start}, of {@code amplitude} pixels. */
    private record Shake(double start, int amplitude) {
    }

    Effects(BoardContext board) {
        this.board = board;
    }

    // ================================================================== pools

    /** Creates the splash, ring and pop-up pools. */
    void createPools() {
        for (int i = 0; i < SPLASH_POOL; i++) {
            splashes.add(createPooledSprite("splash.png", ZOrder.SPLASH));
        }
        for (int i = 0; i < RING_POOL; i++) {
            rings.add(createPooledSprite("ring.png", ZOrder.FX));
        }
        for (int i = 0; i < POPUP_POOL; i++) {
            Text text = board.graphics().createText("")
                    .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(POPUP_FONT_SIZE)
                    .setFillColor(0xFFFFFF).setStrokeThickness(POPUP_STROKE)
                    .setAnchor(0.5).setAlpha(0)
                    .setZIndex(ZOrder.TEXT);
            popups.add(text);
            board.add(text);
        }
    }

    private Sprite createPooledSprite(String image, int zIndex) {
        Sprite sprite = board.graphics().createSprite().setImage(image).setAnchor(0.5).setAlpha(0)
                .setZIndex(zIndex);
        board.add(sprite);
        return sprite;
    }

    /** Creates the rectangle covering the board that flashes on big captures. */
    void createFlash() {
        Grid grid = board.grid();
        flash = board.graphics().createRectangle()
                .setWidth(grid.width()).setHeight(grid.height())
                .setLineWidth(0).setFillColor(0xFFFFFF).setAlpha(0).setBlendMode(BlendMode.ADD)
                .setZIndex(ZOrder.FLASH);
        board.add(flash);
    }

    /** Recycles the pools and fades the pop-ups of the previous turn. */
    void startTurn() {
        splashIndex = 0;
        ringIndex = 0;
        shakes.clear();
        fadePopups();
    }

    // ================================================================ splashes

    /** Splash of a robot painting its square. */
    void robotSplash(Point p, int owner, double time) {
        splash(p, owner, time, 0.8, 0.28);
    }

    /** Splash on the last square reached by a shot: it splashes harder. */
    void shotImpactSplash(Point p, int owner, double time) {
        splash(p, owner, time, 1.1, 0.25);
    }

    /** A paint splat that grows and fades on the square. */
    private void splash(Point p, int owner, double time, double size, double duration) {
        if (owner < 0 || splashIndex >= splashes.size()) {
            return;
        }
        Sprite splash = splashes.get(splashIndex++);
        double end = Math.min(1, time + duration);
        double scale = size * board.tile() / Grid.ART_SIZE;
        Grid grid = board.grid();
        board.commit(time, splash);
        splash.setX(grid.centerX(p.getX()), Curve.IMMEDIATE).setY(grid.centerY(p.getY()), Curve.IMMEDIATE)
                .setTint(Palette.PLAYER[owner], Curve.IMMEDIATE)
                .setRotation((p.getX() * 7 + p.getY() * 13) % 10 * SPLASH_ROTATION_STEP, Curve.IMMEDIATE)
                .setScale(scale * SPLASH_START_SCALE, Curve.IMMEDIATE)
                .setAlpha(SPLASH_ALPHA, Curve.IMMEDIATE);
        board.commit(time + Timeline.INSTANT, splash);
        splash.setScale(scale, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        board.commit(end, splash);
    }

    // =================================================================== rings

    /** A ring expanding (or shrinking) from {@code fromTiles} to {@code toTiles} squares wide. */
    void ring(Grid.Pixel at, int color, double time, double end, double fromTiles, double toTiles) {
        if (ringIndex >= rings.size()) {
            return;
        }
        Sprite ring = rings.get(ringIndex++);
        int tile = board.tile();
        board.commit(time, ring);
        ring.setX(at.x(), Curve.IMMEDIATE).setY(at.y(), Curve.IMMEDIATE)
                .setTint(color, Curve.IMMEDIATE)
                .setScale(fromTiles * tile / Grid.RING_ART_SIZE, Curve.IMMEDIATE)
                .setAlpha(1, Curve.IMMEDIATE);
        board.commit(time + Timeline.INSTANT, ring);
        ring.setScale(toTiles * tile / Grid.RING_ART_SIZE, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        board.commit(Math.min(1, end), ring);
    }

    // =============================================================== explosion

    /** Shock rings, a big splash and a small shake for a bomb exploding. */
    void explosion(Point center, int player) {
        Grid.Pixel at = board.grid().center(center);
        ring(at, Palette.PLAYER[player], Timeline.BOMB_START, Timeline.BOMB_END, 0.4,
                2 * Rules.BOMB_RADIUS + 1.6);
        ring(at, 0xFFFFFF, Timeline.BOMB_START, Timeline.BOMB_START + 0.2, 0.2, 2.2);
        splash(center, player, Timeline.BOMB_START, 2.2, 0.36);
        shake(Timeline.BOMB_START, Math.max(2, board.tile() / 14));
    }

    // ================================================================ captures

    /** "+N" over the captured area; big captures also flash and shake the board. */
    void capture(Grid.Pixel center, int player, int size) {
        popup(center.x(), center.y(), player, size);
        if (size >= BIG_CAPTURE) {
            flashBoard(Palette.PLAYER[player]);
            shake(Timeline.CAPTURE_START + 0.04, Math.max(4, board.tile() / 8));
        }
    }

    /** "+N" rising from the captured area, bigger for big captures. Stays visible until the next turn. */
    private void popup(int x, int y, int player, int size) {
        Text text = popups.get(popupIndex);
        popupIndex = (popupIndex + 1) % popups.size();
        int tile = board.tile();
        double scale = Math.min(1.1, Math.max(0.3, tile / 80.0 * (0.6 + 0.04 * size)));
        int margin = (int) (scale * POPUP_MARGIN);
        x = Math.max(margin, Math.min(board.grid().width() - margin, x));
        y = Math.max(margin, y);
        board.commit(Timeline.CAPTURE_START, text);
        text.setText("+" + size + (size >= BIG_CAPTURE ? "!" : ""))
                .setStrokeColor(Palette.PLAYER[player], Curve.IMMEDIATE)
                .setX(x, Curve.IMMEDIATE).setY(y, Curve.IMMEDIATE)
                .setScale(scale * POPUP_START_SCALE, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
        board.commit(Timeline.CAPTURE_START + Timeline.INSTANT, text);
        text.setScale(scale, Curve.ELASTIC);
        board.commit(POPUP_GROWN, text);
        text.setY(y - tile / 2, Curve.EASE_OUT);
        shownPopups.add(text);
    }

    private void fadePopups() {
        for (Text text : shownPopups) {
            board.commit(0, text);
            text.setAlpha(0, Curve.EASE_IN).setY(text.getY() - board.tile() / 2, Curve.LINEAR);
            board.commit(POPUP_FADE_END, text);
        }
        shownPopups.clear();
    }

    private void flashBoard(int color) {
        board.commit(Timeline.CAPTURE_START, flash);
        flash.setFillColor(color, Curve.IMMEDIATE).setAlpha(FLASH_ALPHA, Curve.EASE_OUT);
        board.commit(FLASH_PEAK, flash);
        flash.setAlpha(0, Curve.EASE_IN);
        board.commit(FLASH_END, flash);
    }

    // ================================================================== shakes

    private void shake(double start, int amplitude) {
        shakes.add(new Shake(start, amplitude));
    }

    /** Plays the shakes of the turn one after the other; those that would not end in the frame are dropped. */
    void applyShakes() {
        double free = 0;
        shakes.sort(Comparator.comparingDouble(Shake::start));
        for (Shake shake : shakes) {
            double start = Math.max(shake.start(), free);
            if (start + SHAKE_DURATION > 1) {
                continue;
            }
            playShake(start, shake.amplitude());
            free = start + SHAKE_DURATION;
        }
    }

    private void playShake(double start, int a) {
        int[][] offsets = {{a, -a / 2}, {-a, a / 2}, {a / 2, a / 2}, {-a / 3, 0}, {0, 0}};
        board.commit(start, board.group());
        for (int i = 0; i < offsets.length; i++) {
            board.group().setX(board.originX() + offsets[i][0], Curve.EASE_IN_AND_OUT)
                    .setY(board.originY() + offsets[i][1], Curve.EASE_IN_AND_OUT);
            board.commit(start + SHAKE_STEP * (i + 1), board.group());
        }
    }
}
