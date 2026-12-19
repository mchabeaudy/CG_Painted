package com.codingame.game.view;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Line;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Short lived effects drawn from pre-created pools: paint splashes, expanding rings, flashes,
 * debris of crashed robots, dash trails, brush strokes, links between allies and the board shakes.
 */
final class Effects {

    /** Pools of splashes, strokes and streaks are per player: their colour is set once (smaller replay). */
    private static final int PLAYERS = Rules.PLAYER_COUNT;
    private static final int SPLASH_POOL = 8;
    private static final int RING_POOL = 24;
    private static final int PIXEL_POOL = 48;
    private static final int FLASH_POOL = 10;
    private static final int STREAK_POOL = 3;
    private static final int STROKE_POOL = 4;
    private static final int LINE_POOL = 10;
    private static final int TEXT_POOL = 8;
    /** Debris of a crashed robot: a DEBRIS_GRID x DEBRIS_GRID grid of pixels. */
    static final int DEBRIS_GRID = 4;
    private static final int PIXEL_ART_SIZE = 32;
    private static final int BURST_ART_SIZE = 128;
    private static final int STREAK_ART_WIDTH = 256;
    private static final int STREAK_ART_HEIGHT = 64;
    private static final int STROKE_ART_WIDTH = 128;
    private static final double SPLASH_ALPHA = 0.95;
    private static final double SPLASH_START_SCALE = 0.3;
    /** Rotation of a splash, in steps of this angle chosen from the square, so it looks random. */
    private static final double SPLASH_ROTATION_STEP = 0.6;

    private static final double SHAKE_DURATION = 0.2;
    private static final double SHAKE_STEP = 0.04;

    private final BoardContext board;

    private static List<Pool<Sprite>> playerPools() {
        List<Pool<Sprite>> pools = new ArrayList<>();
        for (int i = 0; i < PLAYERS; i++) {
            pools.add(new Pool<>());
        }
        return pools;
    }

    /** A pool of sprites handed out in order and recycled every turn. */
    private static final class Pool<T> {

        private final List<T> items = new ArrayList<>();
        private int index;

        /** The next free item, null when the pool is exhausted. */
        T next() {
            return index < items.size() ? items.get(index++) : null;
        }
    }

    private final List<Pool<Sprite>> splashes = playerPools();
    private final Pool<Sprite> rings = new Pool<>();
    private final Pool<Sprite> pixels = new Pool<>();
    private final Pool<Sprite> flashes = new Pool<>();
    private final List<Pool<Sprite>> streaks = playerPools();
    private final List<Pool<Sprite>> strokes = playerPools();
    private final Pool<Line> lines = new Pool<>();
    private final Pool<Text> texts = new Pool<>();
    /** Squares where a text popped up this frame, so that close texts are staggered instead of overlapping. */
    private final List<Grid.Pixel> popped = new ArrayList<>();
    private final List<Shake> shakes = new ArrayList<>();

    /** A shake of the board starting at {@code start}, of {@code amplitude} pixels. */
    private record Shake(double start, int amplitude) {
    }

    Effects(BoardContext board) {
        this.board = board;
    }

    // ================================================================== pools

    /** Creates all the pools. */
    void createPools() {
        for (int player = 0; player < PLAYERS; player++) {
            for (int i = 0; i < SPLASH_POOL; i++) {
                splashes.get(player).items.add(createPooledSprite("splash.png", ZOrder.SPLASH).setTint(Palette.PLAYER[player]));
            }
        }
        for (int i = 0; i < RING_POOL; i++) {
            rings.items.add(createPooledSprite("ring.png", ZOrder.FX));
        }
        for (int i = 0; i < PIXEL_POOL; i++) {
            pixels.items.add(createPooledSprite("pixel.png", ZOrder.FX));
        }
        for (int i = 0; i < FLASH_POOL; i++) {
            Sprite flash = createPooledSprite("burst.png", ZOrder.FLASH);
            flash.setBlendMode(BlendMode.ADD);
            flashes.items.add(flash);
        }
        for (int player = 0; player < PLAYERS; player++) {
            for (int i = 0; i < STREAK_POOL; i++) {
                Sprite streak = createPooledSprite("streak.png", ZOrder.FX).setTint(Palette.PLAYER_LIGHT[player]);
                streak.setAnchorX(1).setBlendMode(BlendMode.ADD);
                streaks.get(player).items.add(streak);
            }
            for (int i = 0; i < STROKE_POOL; i++) {
                Sprite stroke = createPooledSprite("stroke.png", ZOrder.SPLASH).setTint(Palette.PLAYER_LIGHT[player]);
                stroke.setAnchorX(0);
                strokes.get(player).items.add(stroke);
            }
        }
        for (int i = 0; i < LINE_POOL; i++) {
            Line line = board.graphics().createLine().setAlpha(0).setLineWidth(1).setZIndex(ZOrder.FX);
            board.add(line);
            lines.items.add(line);
        }
        for (int i = 0; i < TEXT_POOL; i++) {
            Text text = board.graphics().createText("")
                    .setFontFamily(Palette.FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(Math.max(18, board.tile() * 3 / 10))
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(Palette.OUTLINE)
                    .setStrokeThickness(Math.max(4, board.tile() / 14))
                    .setAnchor(0.5)
                    .setAlpha(0)
                    .setZIndex(ZOrder.TEXT);
            board.add(text);
            texts.items.add(text);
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
        List<Pool<?>> all = new ArrayList<>(List.of(rings, pixels, flashes, lines, texts));
        all.addAll(splashes);
        all.addAll(streaks);
        all.addAll(strokes);
        all.forEach(pool -> pool.index = 0);
        shakes.clear();
        popped.clear();
    }

    // ================================================================ splashes

    /** Splash of a robot painting its square. */
    void robotSplash(Point p, int owner, double time) {
        splash(p, owner, time, 0.8, 0.28);
    }

    /** A paint splat that grows and fades on the square. */
    private void splash(Point p, int owner, double time, double size, double duration) {
        if (owner < 0) {
            return;
        }
        Sprite splash = splashes.get(owner).next();
        if (splash == null) {
            return;
        }
        double end = Math.min(1, time + duration);
        double scale = Timeline.round3(size * board.tile() / Grid.ART_SIZE);
        Grid grid = board.grid();
        splash.setX(grid.centerX(p.getX()), Curve.NONE).setY(grid.centerY(p.getY()), Curve.NONE)
                .setRotation((p.getX() * 7 + p.getY() * 13) % 10 * SPLASH_ROTATION_STEP, Curve.NONE)
                .setScale(Timeline.round3(scale * SPLASH_START_SCALE), Curve.NONE)
                .setAlpha(SPLASH_ALPHA, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), splash);
        splash.setScale(scale, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        board.commit(end, splash);
    }

    // =================================================================== rings

    /** A ring expanding (or shrinking) from {@code fromTiles} to {@code toTiles} squares wide. */
    void ring(Grid.Pixel at, int color, double time, double end, double fromTiles, double toTiles) {
        Sprite ring = rings.next();
        if (ring == null) {
            return;
        }
        int tile = board.tile();
        ring.setX(at.x(), Curve.NONE).setY(at.y(), Curve.NONE)
                .setTint(color, Curve.NONE)
                .setScale(Timeline.round3(fromTiles * tile / Grid.RING_ART_SIZE), Curve.NONE)
                .setAlpha(1, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), ring);
        ring.setScale(Timeline.round3(toTiles * tile / Grid.RING_ART_SIZE), Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        board.commit(Math.min(1, end), ring);
    }

    // =============================================================== explosion

    /**
     * Shock rings, a flash, a big splash and a small shake for a bomb exploding at {@code time}.
     * Two bombs exploding against each other flash white and bigger.
     */
    void explosion(Point center, int player, double time, boolean clash) {
        Grid.Pixel at = board.grid().center(center);
        ring(at, Palette.PLAYER[player], time, time + 0.3, 0.4, 3.2);
        flash(at, clash ? 0xFFFFFF : Palette.PLAYER_LIGHT[player], time, clash ? 3.0 : 2.0, 0.22, 0.8);
        splash(center, player, time, 2.0, 0.3);
        shake(time, Math.max(2, board.tile() / (clash ? 10 : 14)));
    }

    /** Impact of a tackle on the victim's square: burst, shock ring, short shake and a "TACKLE!" popping up. */
    void tackle(Point victim, int player, double time) {
        Grid.Pixel at = board.grid().center(victim);
        flash(at, 0xFFFFFF, time, 1.7, 0.2, 0.7);
        ring(at, Palette.PLAYER_LIGHT[player], time, time + 0.25, 0.3, 2.0);
        shake(time, Math.max(2, board.tile() / 12));
        popText(at, "TACKLE!", Palette.PLAYER_LIGHT[player], time, time + 0.3);
    }

    /** A star shaped flash that pops and fades. */
    void flash(Grid.Pixel at, int color, double time, double tiles, double duration) {
        flash(at, color, time, tiles, duration, 0.85);
    }

    /** A star shaped flash of the given opacity. */
    void flash(Grid.Pixel at, int color, double time, double tiles, double duration, double opacity) {
        Sprite flash = flashes.next();
        if (flash == null) {
            return;
        }
        double scale = Timeline.round3(tiles * board.tile() / BURST_ART_SIZE);
        flash.setX(at.x(), Curve.NONE).setY(at.y(), Curve.NONE)
                .setTint(color, Curve.NONE)
                .setScale(Timeline.round3(scale * 0.3), Curve.NONE).setRotation(0, Curve.NONE)
                .setAlpha(opacity, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), flash);
        flash.setScale(scale, Curve.EASE_OUT).setRotation(0.5, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        board.commit(Math.min(1, time + duration), flash);
    }

    // ================================================================ droplets

    /** Debris of a robot of {@code size} pixels disintegrating in a grid of pixels. */
    void debris(Grid.Pixel at, int size, int owner, int seed, double time) {
        Random random = new Random(seed);
        int tile = board.tile();
        double cell = (double) size / DEBRIS_GRID;
        int[] colors = {Palette.PLAYER[owner], Palette.PLAYER_LIGHT[owner], 0xFFFFFF, 0x6B7388, 0x2A2F3C};
        for (int row = 0; row < DEBRIS_GRID; row++) {
            for (int col = 0; col < DEBRIS_GRID; col++) {
                double x0 = at.x() + (col - (DEBRIS_GRID - 1) / 2.0) * cell;
                double y0 = at.y() + (row - (DEBRIS_GRID - 1) / 2.0) * cell;
                double dx = (col - (DEBRIS_GRID - 1) / 2.0) * tile * 0.35 + (random.nextDouble() - 0.5) * tile * 0.3;
                double dy = (row - (DEBRIS_GRID - 1) / 2.0) * tile * 0.3 - tile * (0.15 + random.nextDouble() * 0.4);
                double scale = Timeline.round3(cell / PIXEL_ART_SIZE);
                Sprite pixel = pixels.next();
                if (pixel == null) {
                    return;
                }
                double burst = time + 0.1;
                double end = Math.min(1, time + 0.45);
                        pixel.setX((int) x0, Curve.NONE).setY((int) y0, Curve.NONE)
                        .setTint(colors[random.nextInt(colors.length)], Curve.NONE)
                        .setScale(scale, Curve.NONE).setRotation(0, Curve.NONE)
                        .setAlpha(1, Curve.NONE);
                board.commit(Math.max(time, Timeline.INSTANT), pixel);
                pixel.setX((int) (x0 + dx), Curve.EASE_OUT).setY((int) (y0 + dy), Curve.EASE_OUT)
                        .setRotation((random.nextDouble() - 0.5) * 4, Curve.EASE_OUT);
                board.commit(Math.min(1, burst), pixel);
                pixel.setX((int) (x0 + dx * 1.4), Curve.LINEAR).setY((int) (y0 + dy + tile * 0.9), Curve.EASE_IN)
                        .setScale(Timeline.round3(scale * 0.4), Curve.EASE_IN).setAlpha(0, Curve.EASE_IN)
                        .setRotation((random.nextDouble() - 0.5) * 8, Curve.LINEAR);
                board.commit(end, pixel);
            }
        }
    }

    // ==================================================================== links

    /** A glowing link between two robots, visible from {@code time} to {@code end}. */
    void link(Grid.Pixel a, Grid.Pixel b, int color, double time, double end) {
        Line line = lines.next();
        if (line == null) {
            return;
        }
        int tile = board.tile();
        line.setX(a.x(), Curve.NONE).setY(a.y(), Curve.NONE)
                .setX2(b.x(), Curve.NONE).setY2(b.y(), Curve.NONE)
                .setLineColor(color, Curve.NONE)
                .setLineWidth(Math.max(6, tile / 5), Curve.NONE)
                .setAlpha(0, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), line);
        line.setAlpha(0.95, Curve.EASE_OUT).setLineWidth(Math.max(10, tile / 3), Curve.EASE_OUT);
        board.commit(Math.min(1, time + (end - time) * 0.4), line);
        line.setAlpha(0, Curve.EASE_IN).setLineWidth(Math.max(4, tile / 8), Curve.EASE_IN);
        board.commit(Math.min(1, end), line);
    }

    /** A short word that pops above {@code at}, floats up and fades out. */
    void popText(Grid.Pixel at, String content, int color, double time, double end) {
        Text text = texts.next();
        if (text == null) {
            return;
        }
        int tile = board.tile();
        // a text popping close to an earlier one starts higher (and rises higher) so that they stay readable
        int rank = 0;
        for (Grid.Pixel other : popped) {
            if (Math.abs(other.x() - at.x()) < tile * 2 && Math.abs(other.y() - at.y()) < tile * 3 / 2) {
                rank++;
            }
        }
        popped.add(at);
        int lift = rank * tile * 11 / 20;
        text.setText(content)
                .setX(at.x(), Curve.NONE).setY(at.y() - tile * 3 / 4 - lift, Curve.NONE)
                .setFillColor(color, Curve.NONE)
                .setScale(0.3, Curve.NONE).setAlpha(1, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), text);
        text.setScale(1, Curve.ELASTIC).setY(at.y() - tile - lift, Curve.EASE_OUT);
        board.commit(Math.min(1, time + (end - time) * 0.35), text);
        text.setY(at.y() - tile * 3 / 2 - lift, Curve.LINEAR).setAlpha(0, Curve.EASE_IN);
        board.commit(Math.min(1, end), text);
    }

    /** "NO PAINT" under a painter that is knocked out and paints nothing this turn. */
    void noPaint(Grid.Pixel at, double time, double end) {
        Text text = texts.next();
        if (text == null) {
            return;
        }
        int tile = board.tile();
        text.setText("NO PAINT")
                .setX(at.x(), Curve.NONE).setY(at.y() + tile * 3 / 5, Curve.NONE)
                .setFillColor(Palette.NO_PAINT, Curve.NONE)
                .setScale(0.8, Curve.NONE).setAlpha(1, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), text);
        text.setY(at.y() + tile * 4 / 5, Curve.LINEAR).setScale(1, Curve.EASE_OUT);
        board.commit(Math.min(1, time + (end - time) * 0.6), text);
        text.setAlpha(0, Curve.EASE_IN);
        board.commit(Math.min(1, end), text);
    }

    // ================================================================ dash, brush

    /**
     * The motion trail of a dash: a bright bar that grows behind the dasher, from {@code from}
     * (at {@code start}) up to {@code to} (at {@code end}), then fades out.
     */
    void streak(Grid.Pixel from, Grid.Pixel to, int owner, double start, double end) {
        Sprite streak = streaks.get(owner).next();
        if (streak == null) {
            return;
        }
        int tile = board.tile();
        double length = Math.hypot(to.x() - from.x(), to.y() - from.y());
        double angle = Math.atan2(to.y() - from.y(), to.x() - from.x());
        double height = Timeline.round3(tile * 0.8 / STREAK_ART_HEIGHT);
        // anchored on its bright head (right end): the head follows the dasher, the tail stays behind
        double full = Timeline.round3(Math.max(length + tile * 0.6, tile) / STREAK_ART_WIDTH);
        streak.setX(from.x(), Curve.NONE).setY(from.y(), Curve.NONE)
                .setRotation(angle, Curve.NONE)
                .setScaleX(0.05, Curve.NONE).setScaleY(height, Curve.NONE)
                .setAlpha(0.95, Curve.NONE);
        board.commit(Math.max(start, Timeline.INSTANT), streak);
        streak.setX(to.x(), Curve.EASE_OUT).setY(to.y(), Curve.EASE_OUT)
                .setScaleX(full, Curve.EASE_OUT);
        board.commit(end, streak);
        streak.setAlpha(0, Curve.EASE_IN).setScaleY(Timeline.round3(height * 0.3), Curve.EASE_IN);
        board.commit(Math.min(1, end + 0.18), streak);
    }

    /** A brush stroke wiping across the square in the direction of travel, in the painter's colour. */
    void brushStroke(Point p, Direction direction, int owner, double time) {
        Sprite stroke = strokes.get(owner).next();
        if (stroke == null) {
            return;
        }
        int tile = board.tile();
        Grid grid = board.grid();
        double angle = Math.atan2(direction.getDy(), direction.getDx());
        double scale = Timeline.round3(tile * 0.92 / STROKE_ART_WIDTH);
        double x = grid.centerX(p.getX()) - direction.getDx() * tile * 0.46;
        double y = grid.centerY(p.getY()) - direction.getDy() * tile * 0.46;
        stroke.setX((int) x, Curve.NONE).setY((int) y, Curve.NONE)
                .setRotation(angle, Curve.NONE)
                .setScaleX(Timeline.round3(scale * 0.1), Curve.NONE).setScaleY(Timeline.round3(scale * 0.9), Curve.NONE)
                .setAlpha(1, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), stroke);
        stroke.setScaleX(scale, Curve.EASE_OUT);
        board.commit(Math.min(1, time + 0.08), stroke);
        stroke.setAlpha(0, Curve.EASE_IN).setScaleY(Timeline.round3(scale * 0.7), Curve.EASE_IN);
        board.commit(Math.min(1, time + 0.28), stroke);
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
