package com.codingame.game.view;

import com.codingame.game.model.Point;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Sprite;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Short lived effects drawn from pre-created pools: paint splashes, expanding rings and the board
 * shakes.
 */
final class Effects {

    private static final int SPLASH_POOL = 24;
    private static final int RING_POOL = 16;
    private static final double SPLASH_ALPHA = 0.95;
    private static final double SPLASH_START_SCALE = 0.3;
    /** Rotation of a splash, in steps of this angle chosen from the square, so it looks random. */
    private static final double SPLASH_ROTATION_STEP = 0.6;

    private static final double SHAKE_DURATION = 0.2;
    private static final double SHAKE_STEP = 0.04;

    private final BoardContext board;

    private final List<Sprite> splashes = new ArrayList<>();
    private final List<Sprite> rings = new ArrayList<>();
    private int splashIndex;
    private int ringIndex;
    private final List<Shake> shakes = new ArrayList<>();

    /** A shake of the board starting at {@code start}, of {@code amplitude} pixels. */
    private record Shake(double start, int amplitude) {
    }

    Effects(BoardContext board) {
        this.board = board;
    }

    // ================================================================== pools

    /** Creates the splash and ring pools. */
    void createPools() {
        for (int i = 0; i < SPLASH_POOL; i++) {
            splashes.add(createPooledSprite("splash.png", ZOrder.SPLASH));
        }
        for (int i = 0; i < RING_POOL; i++) {
            rings.add(createPooledSprite("ring.png", ZOrder.FX));
        }
    }

    private Sprite createPooledSprite(String image, int zIndex) {
        Sprite sprite = board.graphics().createSprite().setImage(image).setAnchor(0.5).setAlpha(0)
                .setZIndex(zIndex);
        board.add(sprite);
        return sprite;
    }

    /** Recycles the pools. */
    void startTurn() {
        splashIndex = 0;
        ringIndex = 0;
        shakes.clear();
    }

    // ================================================================ splashes

    /** Splash of a robot painting its square. */
    void robotSplash(Point p, int owner, double time) {
        splash(p, owner, time, 0.8, 0.28);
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

    /** Shock rings, a big splash and a small shake for a bomb exploding at {@code time}. */
    void explosion(Point center, int player, double time) {
        Grid.Pixel at = board.grid().center(center);
        ring(at, Palette.PLAYER[player], time, time + 0.3, 0.4, 3.2);
        ring(at, 0xFFFFFF, time, time + 0.15, 0.2, 2.2);
        splash(center, player, time, 2.0, 0.3);
        shake(time, Math.max(2, board.tile() / 14));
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
