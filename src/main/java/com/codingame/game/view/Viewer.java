package com.codingame.game.view;

import com.codingame.game.League;
import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Board;
import com.codingame.game.model.Bomb;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.Capture;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.ShotEvent;
import com.codingame.game.model.event.SquareChange;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.BufferedGroup;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;
import com.codingame.gameengine.module.toggle.ToggleModule;
import com.codingame.gameengine.module.tooltip.TooltipModule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the game. It only reads the {@link GameState} and the {@link TurnResult} events: all the
 * rules live in the model.
 *
 * <p>Timeline of a turn (fractions of the frame):
 * <pre>
 *   0.00 - 0.40  robots walk (or bump), they paint their square when they arrive
 *   0.25 - 0.56  portal: shrink and spin into the entrance, pop out of the exit
 *   0.44 - 0.70  shots: a paint blob flies along the path, squares splash one after the other,
 *                the robot hit flashes and gets stun stars
 *   0.42 - 0.78  bombs picked up: shock ring, squares painted by distance, small shake
 *   0.62 - 0.98  captures: squares flip in waves, "+N" rises from the area (flash and shake
 *                for big ones)
 *   0.82 - 1.00  new bombs pop in
 * </pre>
 * No entity is created after {@link #init}: effects use pre-created pools.
 */
public class Viewer {

    public static final int PLAYER0_COLOR = Palette.BLUE;
    public static final int PLAYER1_COLOR = Palette.ORANGE;
    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08"};
    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
    private static final double PAINT_ALPHA = 0.94;
    /** Size of the square art files. */
    private static final int ART = 96;

    // ------------------------------------------------------------- timeline
    private static final double MOVE_END = 0.4;
    private static final double PORTAL_IN = 0.25;
    private static final double PORTAL_OUT = 0.42;
    private static final double PORTAL_END = 0.56;
    private static final double SHOT_START = 0.44;
    private static final double SHOT_STEP = 0.055;
    private static final double BOMB_START = 0.42;
    private static final double BOMB_STEP = 0.07;
    private static final double BOMB_END = 0.78;
    private static final double CAPTURE_START = 0.62;
    private static final double CAPTURE_SPAN = 0.22;
    private static final double SPAWN_START = 0.82;
    private static final double POP = 0.12;

    /** Captures at least this big flash and shake the board. */
    private static final int BIG_CAPTURE = 15;

    // ------------------------------------------------- z order in the board
    private static final int Z_GROUND = 0;
    private static final int Z_PAINT = 1;
    private static final int Z_SPLASH = 2;
    private static final int Z_PORTAL = 3;
    private static final int Z_BOMB = 4;
    private static final int Z_ROBOT = 5;
    private static final int Z_FX = 6;
    private static final int Z_FLASH = 7;
    private static final int Z_TEXT = 8;
    private static final int Z_DEBUG = 9;
    private static final int Z_BOARD = 1;
    private static final int Z_HUD = 2;

    private static final int SPLASH_POOL = 24;
    private static final int RING_POOL = 8;
    private static final int TEXT_POOL = 6;

    private final GraphicEntityModule graphics;
    private final TooltipModule tooltips;
    private final ToggleModule toggles;
    private final GameState state;
    private final Board board;
    private final MapStyle style;
    private final Layout layout;
    /** Shots and bombs are introduced in the same league. */
    private final boolean shootingAndBombs;

    private int tile;
    private int boardX;
    private int boardY;
    private Group boardGroup;
    private Hud hud;
    private List<Player> players;

    private Sprite[][] paint;
    private final Map<Integer, RobotView> robotViews = new HashMap<>();
    private final List<PortalView> portalViews = new ArrayList<>();
    private final List<BombView> bombViews = new ArrayList<>();
    private final Map<Integer, BombView> bombsById = new HashMap<>();
    private final List<Sprite> splashes = new ArrayList<>();
    private final List<Sprite> rings = new ArrayList<>();
    private final List<Text> popups = new ArrayList<>();
    /** Popups shown at the end of the previous turn, faded at the start of the next one. */
    private final List<Text> shownPopups = new ArrayList<>();
    private Rectangle flash;
    private int splashIndex;
    private int ringIndex;
    private int popupIndex;
    /** [start, amplitude] of the board shakes of the turn. */
    private final List<double[]> shakes = new ArrayList<>();

    public Viewer(GraphicEntityModule graphics, TooltipModule tooltips, ToggleModule toggles, League league,
            GameState state, MapStyle style) {
        this.graphics = graphics;
        this.tooltips = tooltips;
        this.toggles = toggles;
        this.state = state;
        this.board = state.getBoard();
        this.style = style;
        this.layout = Layout.forLeague(league.getLevel());
        this.shootingAndBombs = league.hasBombs();
    }

    // =================================================================== init

    public void init(List<Player> players) {
        this.players = players;
        graphics.createSprite().setImage(layout.background)
                .setBaseWidth(graphics.getWorld().getWidth())
                .setBaseHeight(graphics.getWorld().getHeight());

        Layout.Rect frame = layout.frame;
        graphics.createRectangle()
                .setX(frame.x).setY(frame.y).setWidth(frame.width).setHeight(frame.height)
                .setFillColor(Palette.BACKDROP).setLineWidth(0);

        tile = Math.min((frame.width - 2 * MARGIN) / board.getWidth(),
                (frame.height - Hud.HEIGHT - 3 * MARGIN) / board.getHeight());
        int boardWidth = tile * board.getWidth();
        int boardHeight = tile * board.getHeight();
        int blockHeight = boardHeight + MARGIN + Hud.HEIGHT;
        boardX = frame.x + (frame.width - boardWidth) / 2;
        boardY = frame.y + (frame.height - blockHeight) / 2;

        boardGroup = graphics.createGroup().setX(boardX).setY(boardY).setZIndex(Z_BOARD);
        initGround();
        initPaint();
        initPortals();
        state.getRobots().forEach(r -> robotViews.put(r.getId(), new RobotView(r)));
        initPools();
        initDebugOverlay();

        hud = new Hud(graphics, layout, board.paintableCount());
        hud.initPlayers(players);
        hud.initBar(boardX, boardY + boardHeight + MARGIN, boardWidth, style, board.getWidth(), board.getHeight(),
                Z_HUD);
        hud.update(0, scores(), 0, new boolean[Rules.PLAYER_COUNT]);
    }

    /** Static floor (one tiling sprite) and walls with their shadows, rendered once in a buffered group. */
    private void initGround() {
        BufferedGroup ground = graphics.createBufferedGroup().setZIndex(Z_GROUND);
        ground.add(graphics.createTilingSprite().setImage("ground.png")
                .setBaseWidth(tile * board.getWidth()).setBaseHeight(tile * board.getHeight())
                .setTileScale((double) tile / ART));
        int shadowOffset = Math.max(3, tile / 8);
        List<Entity<?>> walls = new ArrayList<>();
        for (Point p : board.points()) {
            if (board.get(p) == Cell.WALL) {
                int x = p.getX() * tile;
                int y = p.getY() * tile;
                ground.add(graphics.createSprite().setImage("shadow.png")
                        .setBaseWidth(tile + shadowOffset).setBaseHeight(tile + shadowOffset)
                        .setX(x).setY(y + shadowOffset / 2));
                walls.add(graphics.createSprite().setImage("wall.png")
                        .setBaseWidth(tile).setBaseHeight(tile).setX(x).setY(y));
            }
        }
        walls.forEach(ground::add);
        boardGroup.add(ground);
    }

    private void initPaint() {
        paint = new Sprite[board.getHeight()][board.getWidth()];
        Group layer = graphics.createGroup().setZIndex(Z_PAINT);
        boardGroup.add(layer);
        for (Point p : board.points()) {
            Cell cell = board.get(p);
            if (cell.isPaintable()) {
                Sprite sprite = graphics.createSprite().setImage("paint.png")
                        .setBaseWidth(tile).setBaseHeight(tile)
                        .setAnchor(0.5)
                        .setX(centerX(p.getX())).setY(centerY(p.getY()));
                if (cell.getOwner() >= 0) {
                    sprite.setTint(Palette.PLAYER[cell.getOwner()]).setAlpha(PAINT_ALPHA);
                } else {
                    sprite.setAlpha(0);
                }
                paint[p.getY()][p.getX()] = sprite;
                layer.add(sprite);
            }
        }
    }

    private void initPortals() {
        List<Portal> portals = state.getPortals();
        for (int i = 0; i < portals.size(); i++) {
            portalViews.add(new PortalView(portals.get(i), (i / 2) % PORTAL_SPRITES.length));
        }
    }

    private void initPools() {
        for (int i = 0; i < SPLASH_POOL; i++) {
            Sprite splash = graphics.createSprite().setImage("splash.png").setAnchor(0.5).setAlpha(0)
                    .setZIndex(Z_SPLASH);
            splashes.add(splash);
            boardGroup.add(splash);
        }
        for (int i = 0; i < RING_POOL; i++) {
            Sprite ring = graphics.createSprite().setImage("ring.png").setAnchor(0.5).setAlpha(0)
                    .setZIndex(Z_FX);
            rings.add(ring);
            boardGroup.add(ring);
        }
        for (int i = 0; i < TEXT_POOL; i++) {
            Text text = graphics.createText("")
                    .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(72)
                    .setFillColor(0xFFFFFF).setStrokeThickness(12)
                    .setAnchor(0.5).setAlpha(0)
                    .setZIndex(Z_TEXT);
            popups.add(text);
            boardGroup.add(text);
        }
        if (shootingAndBombs) {
            for (int i = 0; i < Rules.MAX_BOMBS; i++) {
                bombViews.add(new BombView());
            }
        }
        flash = graphics.createRectangle()
                .setWidth(tile * board.getWidth()).setHeight(tile * board.getHeight())
                .setLineWidth(0).setFillColor(0xFFFFFF).setAlpha(0).setBlendMode(BlendMode.ADD).setZIndex(Z_FLASH);
        boardGroup.add(flash);
    }

    /** Coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(Z_DEBUG);
        int fontSize = Math.max(14, tile * 3 / 10);
        for (int x = 0; x < board.getWidth(); x++) {
            debug.add(debugLabel(String.valueOf(x), x * tile + 3, 1, fontSize));
        }
        for (int y = 1; y < board.getHeight(); y++) {
            debug.add(debugLabel(String.valueOf(y), 3, y * tile + 1, fontSize));
        }
        boardGroup.add(debug);
        toggles.displayOnToggleState(debug, DEBUG_TOGGLE, true);
    }

    private Text debugLabel(String text, int x, int y, int fontSize) {
        return graphics.createText(text)
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(fontSize)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(3)
                .setX(x).setY(y);
    }

    // ================================================================= update

    /** Animates one turn from its events. */
    public void update(TurnResult result) {
        splashIndex = 0;
        ringIndex = 0;
        shakes.clear();
        fadePopups();

        // square -> time of the frame at which it takes its new colour, and how it pops
        Map<Point, Double> paintTimes = new HashMap<>();
        Map<Point, Boolean> elastic = new HashMap<>();
        Map<Integer, Double> arrivals = new HashMap<>();

        for (MoveEvent move : result.getMoves()) {
            RobotView view = robotViews.get(move.getRobotId());
            view.face(move.getDirection(), 0);
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getTo());
                arrivals.put(move.getRobotId(), MOVE_END);
            }
        }
        for (PortalJump jump : result.getPortalJumps()) {
            robotViews.get(jump.getRobotId()).jump(jump);
            arrivals.put(jump.getRobotId(), PORTAL_OUT + 0.04);
        }
        for (ShotEvent shot : result.getShots()) {
            animateShot(shot, paintTimes);
        }
        for (Point p : result.getRobotPaint()) {
            Robot robot = state.robotAt(p).orElse(null);
            double time = robot == null ? MOVE_END : arrivals.getOrDefault(robot.getId(), 0.05);
            paintTimes.put(p, time);
            splash(p, robot == null ? board.get(p).getOwner() : robot.getOwner(), time, 0.8, 0.28);
        }
        for (Explosion explosion : result.getExplosions()) {
            animateExplosion(explosion, paintTimes);
        }
        for (Capture capture : result.getCaptures()) {
            animateCapture(capture, paintTimes, elastic);
        }
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            setPaint(p, change.getAfter(), paintTimes.getOrDefault(p, MOVE_END),
                    elastic.getOrDefault(p, false));
        }
        result.getSpawnedBombs().forEach(this::spawnBomb);
        bombsById.values().forEach(b -> b.idle(result.getSpawnedBombs()));
        portalViews.forEach(PortalView::idle);
        applyShakes();
        robotViews.values().forEach(RobotView::refresh);

        boolean[] pop = new boolean[Rules.PLAYER_COUNT];
        for (int i = 0; i < Rules.PLAYER_COUNT; i++) {
            pop[i] = result.capturedBy(i) > 0;
        }
        hud.update(result.getTurn(), scores(), MOVE_END, pop);
    }

    /** Greys out the robots and the panel of the eliminated players. */
    public void showEliminations() {
        for (Player player : players) {
            if (!player.isActive()) {
                hud.greyOut(player.getIndex());
                state.robotsOf(player.getIndex()).forEach(r -> robotViews.get(r.getId()).sprite.setAlpha(0.35));
            }
        }
    }

    private int[] scores() {
        return new int[] {state.score(0), state.score(1)};
    }

    // ------------------------------------------------------------------ paint

    /** The square takes its new colour at {@code time}: it pops from a small blob. */
    private void setPaint(Point p, Cell cell, double time, boolean elastic) {
        Sprite sprite = paint[p.getY()][p.getX()];
        int owner = cell.getOwner();
        graphics.commitEntityState(time, sprite);
        if (owner < 0) {
            sprite.setAlpha(0, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + POP), sprite);
            return;
        }
        sprite.setTint(Palette.PLAYER[owner], Curve.IMMEDIATE)
                .setAlpha(PAINT_ALPHA, Curve.IMMEDIATE)
                .setScale(0.25, Curve.IMMEDIATE);
        graphics.commitEntityState(time + 0.001, sprite);
        sprite.setScale(1, elastic ? Curve.ELASTIC : Curve.EASE_OUT);
        graphics.commitEntityState(Math.min(1, time + (elastic ? POP * 1.4 : POP)), sprite);
    }

    /** A paint splat that grows and fades on the square. */
    private void splash(Point p, int owner, double time, double size, double duration) {
        if (owner < 0 || splashIndex >= splashes.size()) {
            return;
        }
        Sprite splash = splashes.get(splashIndex++);
        double end = Math.min(1, time + duration);
        double scale = size * tile / ART;
        graphics.commitEntityState(time, splash);
        splash.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE)
                .setTint(Palette.PLAYER[owner], Curve.IMMEDIATE)
                .setRotation((p.getX() * 7 + p.getY() * 13) % 10 * 0.6, Curve.IMMEDIATE)
                .setScale(scale * 0.3, Curve.IMMEDIATE)
                .setAlpha(0.95, Curve.IMMEDIATE);
        graphics.commitEntityState(time + 0.001, splash);
        splash.setScale(scale, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        graphics.commitEntityState(end, splash);
    }

    /** An expanding ring. */
    private void ring(int x, int y, int color, double time, double end, double fromTiles, double toTiles) {
        if (ringIndex >= rings.size()) {
            return;
        }
        Sprite ring = rings.get(ringIndex++);
        graphics.commitEntityState(time, ring);
        ring.setX(x, Curve.IMMEDIATE).setY(y, Curve.IMMEDIATE)
                .setTint(color, Curve.IMMEDIATE)
                .setScale(fromTiles * tile / 128, Curve.IMMEDIATE)
                .setAlpha(1, Curve.IMMEDIATE);
        graphics.commitEntityState(time + 0.001, ring);
        ring.setScale(toTiles * tile / 128, Curve.EASE_OUT).setAlpha(0, Curve.EASE_IN);
        graphics.commitEntityState(Math.min(1, end), ring);
    }

    // ------------------------------------------------------------------ shots

    private void animateShot(ShotEvent shot, Map<Point, Double> paintTimes) {
        RobotView shooter = robotViews.get(shot.getRobotId());
        shooter.face(shot.getDirection(), SHOT_START);
        shooter.recoil(shot.getDirection());
        List<Point> path = shot.getPath();
        int steps = Math.max(1, path.size());
        double end = SHOT_START + SHOT_STEP * steps;
        for (int i = 0; i < path.size(); i++) {
            paintTimes.put(path.get(i), SHOT_START + SHOT_STEP * (i + 1));
        }
        Direction d = shot.getDirection();
        int toX;
        int toY;
        if (path.isEmpty()) {
            // the paint hits the wall right in front of the robot
            toX = centerX(shot.getFrom().getX()) + d.getDx() * tile / 2;
            toY = centerY(shot.getFrom().getY()) + d.getDy() * tile / 2;
        } else {
            Point last = path.get(path.size() - 1);
            toX = centerX(last.getX());
            toY = centerY(last.getY());
            // the last square splashes harder
            splash(last, shot.getPlayer(), end, 1.1, 0.25);
        }
        shooter.fire(toX, toY, d, end);
        if (shot.hasHitRobot()) {
            robotViews.get(shot.getHitRobotId()).hit(shot.getPlayer(), end, shot.isStun());
        }
    }

    // ------------------------------------------------------------------ bombs

    private void animateExplosion(Explosion explosion, Map<Point, Double> paintTimes) {
        BombView bomb = bombsById.remove(explosion.getBombId());
        if (bomb != null) {
            bomb.burst();
        }
        Point c = explosion.getCenter();
        int color = Palette.PLAYER[explosion.getPlayer()];
        ring(centerX(c.getX()), centerY(c.getY()), color, BOMB_START, BOMB_END, 0.4,
                2 * Rules.BOMB_RADIUS + 1.6);
        ring(centerX(c.getX()), centerY(c.getY()), 0xFFFFFF, BOMB_START, BOMB_START + 0.2, 0.2, 2.2);
        splash(c, explosion.getPlayer(), BOMB_START, 2.2, 0.36);
        for (Point p : explosion.getArea()) {
            paintTimes.put(p, BOMB_START + BOMB_STEP * (p.manhattan(c) + 0.4));
        }
        shakes.add(new double[] {BOMB_START, Math.max(2, tile / 14)});
    }

    private void spawnBomb(Bomb bomb) {
        for (BombView view : bombViews) {
            if (!bombsById.containsValue(view)) {
                bombsById.put(bomb.getId(), view);
                view.spawn(bomb);
                return;
            }
        }
    }

    // --------------------------------------------------------------- captures

    private void animateCapture(Capture capture, Map<Point, Double> paintTimes, Map<Point, Boolean> elastic) {
        List<List<Point>> waves = capture.getWaves();
        double step = waves.size() <= 1 ? 0 : Math.min(0.06, CAPTURE_SPAN / (waves.size() - 1));
        long sumX = 0;
        long sumY = 0;
        for (int i = 0; i < waves.size(); i++) {
            double time = CAPTURE_START + step * i;
            for (Point p : waves.get(i)) {
                paintTimes.put(p, time);
                elastic.put(p, true);
                sumX += centerX(p.getX());
                sumY += centerY(p.getY());
            }
        }
        int size = capture.getSize();
        int x = (int) (sumX / size);
        int y = (int) (sumY / size);
        popup(x, y, capture.getPlayer(), size);
        if (size >= BIG_CAPTURE) {
            graphics.commitEntityState(CAPTURE_START, flash);
            flash.setFillColor(Palette.PLAYER[capture.getPlayer()], Curve.IMMEDIATE).setAlpha(0.35, Curve.EASE_OUT);
            graphics.commitEntityState(CAPTURE_START + 0.06, flash);
            flash.setAlpha(0, Curve.EASE_IN);
            graphics.commitEntityState(CAPTURE_START + 0.3, flash);
            shakes.add(new double[] {CAPTURE_START + 0.04, Math.max(4, tile / 8)});
        }
    }

    /** "+N" rising from the captured area, bigger for big captures. Stays visible until the next turn. */
    private void popup(int x, int y, int player, int size) {
        Text text = popups.get(popupIndex);
        popupIndex = (popupIndex + 1) % popups.size();
        double scale = Math.min(1.1, Math.max(0.3, tile / 80.0 * (0.6 + 0.04 * size)));
        int margin = (int) (scale * 70);
        int width = tile * board.getWidth();
        x = Math.max(margin, Math.min(width - margin, x));
        y = Math.max(margin, y);
        graphics.commitEntityState(CAPTURE_START, text);
        text.setText("+" + size + (size >= BIG_CAPTURE ? "!" : ""))
                .setStrokeColor(Palette.PLAYER[player], Curve.IMMEDIATE)
                .setX(x, Curve.IMMEDIATE).setY(y, Curve.IMMEDIATE)
                .setScale(scale * 0.2, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
        graphics.commitEntityState(CAPTURE_START + 0.001, text);
        text.setScale(scale, Curve.ELASTIC);
        graphics.commitEntityState(CAPTURE_START + 0.2, text);
        text.setY(y - tile / 2, Curve.EASE_OUT);
        shownPopups.add(text);
    }

    private void fadePopups() {
        for (Text text : shownPopups) {
            graphics.commitEntityState(0, text);
            text.setAlpha(0, Curve.EASE_IN).setY(text.getY() - tile / 2, Curve.LINEAR);
            graphics.commitEntityState(0.3, text);
        }
        shownPopups.clear();
    }

    private void applyShakes() {
        double free = 0;
        shakes.sort((a, b) -> Double.compare(a[0], b[0]));
        for (double[] shake : shakes) {
            double t = Math.max(shake[0], free);
            if (t + 0.2 > 1) {
                continue;
            }
            int a = (int) shake[1];
            int[][] offsets = {{a, -a / 2}, {-a, a / 2}, {a / 2, a / 2}, {-a / 3, 0}, {0, 0}};
            graphics.commitEntityState(t, boardGroup);
            for (int i = 0; i < offsets.length; i++) {
                boardGroup.setX(boardX + offsets[i][0], Curve.EASE_IN_AND_OUT)
                        .setY(boardY + offsets[i][1], Curve.EASE_IN_AND_OUT);
                graphics.commitEntityState(t + 0.04 * (i + 1), boardGroup);
            }
            free = t + 0.2;
        }
    }

    // ================================================================ helpers

    private int centerX(int x) {
        return x * tile + tile / 2;
    }

    private int centerY(int y) {
        return y * tile + tile / 2;
    }

    private static double angle(Direction d) {
        return Math.atan2(d.getDy(), d.getDx());
    }

    // ================================================================= views

    /** Portal sprite and a swirl spinning the other way. */
    private final class PortalView {

        private final Sprite base;
        private final Sprite swirl;
        private final int color;
        private double rotation;

        PortalView(Portal portal, int pair) {
            Point p = portal.getPosition();
            color = Palette.PORTAL_GLOW[pair];
            base = graphics.createSprite()
                    .setImage(PORTAL_SPRITES[pair])
                    .setBaseWidth(tile).setBaseHeight(tile)
                    .setAnchor(0.5)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(Z_PORTAL);
            swirl = graphics.createSprite()
                    .setImage("swirl.png")
                    .setBaseWidth(tile * 7 / 10).setBaseHeight(tile * 7 / 10)
                    .setAnchor(0.5)
                    .setTint(color)
                    .setAlpha(0.85)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(Z_PORTAL);
            boardGroup.add(base, swirl);
            tooltips.setTooltipText(base, "Portal " + p + "\nleads to " + portal.getExit());
        }

        void idle() {
            rotation += Math.PI / 2;
            base.setRotation(rotation / 3, Curve.LINEAR);
            swirl.setRotation(-rotation, Curve.LINEAR);
        }
    }

    /** A paint bomb of the pool. */
    private final class BombView {

        private final Group group;
        private final Sprite sprite;
        private final Sprite glow;
        private boolean pulse;

        BombView() {
            glow = graphics.createSprite().setImage("glow.png")
                    .setBaseWidth(tile * 3 / 2).setBaseHeight(tile * 3 / 2)
                    .setAnchor(0.5).setTint(0xFFD45A).setAlpha(0.45).setBlendMode(BlendMode.ADD);
            sprite = graphics.createSprite().setImage("bomb.png")
                    .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                    .setAnchor(0.5);
            group = graphics.createGroup(glow, sprite).setAlpha(0).setZIndex(Z_BOMB);
            boardGroup.add(group);
        }

        void spawn(Bomb bomb) {
            Point p = bomb.getPosition();
            graphics.commitEntityState(SPAWN_START, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE)
                    .setScale(0, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
            graphics.commitEntityState(SPAWN_START + 0.001, group);
            group.setScale(1, Curve.ELASTIC);
            ring(centerX(p.getX()), centerY(p.getY()), 0xFFD45A, SPAWN_START, 1, 0.3, 1.8);
            tooltips.setTooltipText(sprite, "Paint bomb " + p + "\npaints every square at distance <= "
                    + Rules.BOMB_RADIUS + "\nwith the colour of the robot picking it up");
            pulse = false;
        }

        /** Breathing glow of the bombs that are lying on the board. */
        void idle(List<Bomb> spawned) {
            if (spawned.stream().anyMatch(b -> bombsById.get(b.getId()) == this)) {
                return;
            }
            pulse = !pulse;
            glow.setScale(pulse ? 1.35 : 1, Curve.EASE_IN_AND_OUT).setAlpha(pulse ? 0.7 : 0.4,
                    Curve.EASE_IN_AND_OUT);
            sprite.setScale(pulse ? 1.08 : 1, Curve.EASE_IN_AND_OUT);
        }

        void burst() {
            graphics.commitEntityState(BOMB_START, group);
            group.setScale(1.8, Curve.EASE_OUT).setAlpha(0, Curve.EASE_OUT);
            graphics.commitEntityState(BOMB_START + 0.1, group);
            tooltips.removeTooltipText(sprite);
        }
    }

    /** Robot sprite, its shadow, stun stars, id badge and message, grouped so they move together. */
    private final class RobotView {

        private final Robot robot;
        private final Group group;
        private final Sprite sprite;
        private final Sprite stars;
        private final Sprite hitGlow;
        private final Sprite projectile;
        private final Text message;
        private Direction facing;
        private boolean starsShown;
        private double starRotation;
        private boolean tinted;
        private String shownMessage = "";
        private boolean messageBelow;

        RobotView(Robot robot) {
            this.robot = robot;
            this.facing = robot.getFacing();
            int size = tile * 9 / 10;
            Sprite shadow = graphics.createSprite().setImage("shadow.png")
                    .setBaseWidth(size).setBaseHeight(size / 2)
                    .setAnchor(0.5).setY(tile * 3 / 10).setAlpha(0.8);
            sprite = graphics.createSprite()
                    .setImage(spriteImage(facing))
                    .setBaseWidth(size).setBaseHeight(size)
                    .setAnchor(0.5);
            hitGlow = graphics.createSprite().setImage("glow.png")
                    .setBaseWidth(tile * 2).setBaseHeight(tile * 2)
                    .setAnchor(0.5).setAlpha(0).setBlendMode(BlendMode.ADD);
            stars = graphics.createSprite().setImage("stun.png")
                    .setBaseWidth(tile * 6 / 5).setBaseHeight(tile * 6 / 5)
                    .setAnchor(0.5).setY(-tile * 2 / 5).setAlpha(0);

            int badgeRadius = Math.max(9, tile / 5);
            Group badge = graphics.createGroup(
                    graphics.createCircle()
                            .setRadius(badgeRadius)
                            .setFillColor(Palette.PLAYER_DARK[robot.getOwner()])
                            .setLineColor(0xFFFFFF).setLineWidth(2),
                    graphics.createText(String.valueOf(robot.getId()))
                            .setFontFamily(Palette.FONT)
                            .setFontSize(badgeRadius * 3 / 2)
                            .setFontWeight(FontWeight.BOLD)
                            .setFillColor(0xFFFFFF)
                            .setAnchor(0.5))
                    .setX(tile / 2 - badgeRadius / 2).setY(-tile / 2 + badgeRadius / 2);

            message = graphics.createText("")
                    .setFontFamily(Palette.FONT)
                    .setFontSize(Math.max(16, Math.min(26, tile * 2 / 5)))
                    .setFontWeight(FontWeight.BOLD)
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(4)
                    .setTextAlign(TextAlign.CENTER)
                    .setAnchorX(0.5).setAnchorY(1)
                    .setY(-tile / 2)
                    .setMaxWidth(tile * 5);
            group = graphics.createGroup(shadow, hitGlow, sprite, stars, badge, message)
                    .setX(centerX(robot.getPosition().getX()))
                    .setY(centerY(robot.getPosition().getY()))
                    .setZIndex(Z_ROBOT);
            boardGroup.add(group);

            projectile = graphics.createSprite().setImage("projectile.png")
                    .setBaseWidth(tile).setBaseHeight(tile / 2)
                    .setAnchorX(0.85).setAnchorY(0.5)
                    .setTint(Palette.PLAYER[robot.getOwner()])
                    .setAlpha(0).setZIndex(Z_FX);
            boardGroup.add(projectile);
            toggles.displayOnToggleState(badge, DEBUG_TOGGLE, true);
            toggles.displayOnToggleState(message, MESSAGES_TOGGLE, true);
            refreshTooltip();
        }

        /** Turns the robot at {@code time}. */
        void face(Direction direction, double time) {
            if (direction != facing) {
                facing = direction;
                if (time > 0) {
                    graphics.commitEntityState(time - 0.01, sprite);
                }
                sprite.setImage(spriteImage(facing));
                graphics.commitEntityState(time, sprite);
            }
        }

        void slideTo(Point p) {
            group.setX(centerX(p.getX()), Curve.EASE_IN_AND_OUT)
                    .setY(centerY(p.getY()), Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(MOVE_END, group);
        }

        /** The robot tries to move but bounces against the obstacle. */
        void bump(Point from, Direction direction) {
            int x = centerX(from.getX());
            int y = centerY(from.getY());
            group.setX(x + direction.getDx() * tile / 4, Curve.EASE_IN)
                    .setY(y + direction.getDy() * tile / 4, Curve.EASE_IN);
            graphics.commitEntityState(MOVE_END * 0.45, group);
            group.setX(x, Curve.EASE_OUT).setY(y, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END, group);
            // a little dizzy wobble
            graphics.commitEntityState(MOVE_END * 0.45, sprite);
            sprite.setRotation(direction.getDx() != 0 ? 0.2 : -0.2, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END * 0.7, sprite);
            sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(MOVE_END, sprite);
        }

        /** Shrinks and spins into the entrance, then pops out of the exit portal. */
        void jump(PortalJump jump) {
            Point exit = jump.getExit();
            graphics.commitEntityState(PORTAL_IN, sprite);
            sprite.setScale(0.05, Curve.EASE_IN).setRotation(2 * Math.PI, Curve.EASE_IN);
            graphics.commitEntityState(PORTAL_OUT - 0.02, sprite);
            graphics.commitEntityState(PORTAL_OUT, group);
            group.setX(centerX(exit.getX()), Curve.IMMEDIATE).setY(centerY(exit.getY()), Curve.IMMEDIATE);
            graphics.commitEntityState(PORTAL_OUT + 0.001, group);
            sprite.setRotation(0, Curve.IMMEDIATE);
            graphics.commitEntityState(PORTAL_OUT, sprite);
            sprite.setScale(1, Curve.ELASTIC);
            graphics.commitEntityState(PORTAL_END, sprite);
            int color = Palette.PLAYER_LIGHT[robot.getOwner()];
            Point in = jump.getEntrance();
            ring(centerX(in.getX()), centerY(in.getY()), color, PORTAL_IN + 0.08, PORTAL_OUT + 0.05, 1.6, 0.3);
            ring(centerX(exit.getX()), centerY(exit.getY()), color, PORTAL_OUT, PORTAL_END + 0.1, 0.3, 1.8);
        }

        /** Small kick back when shooting. */
        void recoil(Direction d) {
            graphics.commitEntityState(SHOT_START, sprite);
            sprite.setX(-d.getDx() * tile / 8, Curve.EASE_OUT).setY(-d.getDy() * tile / 8, Curve.EASE_OUT);
            graphics.commitEntityState(SHOT_START + 0.04, sprite);
            sprite.setX(0, Curve.EASE_IN_AND_OUT).setY(0, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(SHOT_START + 0.16, sprite);
        }

        /** The paint blob flies from the robot to (toX, toY) and disappears at {@code end}. */
        void fire(int toX, int toY, Direction d, double end) {
            int x = centerX(robot.getPosition().getX());
            int y = centerY(robot.getPosition().getY());
            graphics.commitEntityState(SHOT_START, projectile);
            projectile.setX(x + d.getDx() * tile / 3, Curve.IMMEDIATE).setY(y + d.getDy() * tile / 3, Curve.IMMEDIATE)
                    .setRotation(angle(d), Curve.IMMEDIATE)
                    .setScale(0.5, Curve.IMMEDIATE)
                    .setAlpha(1, Curve.IMMEDIATE);
            graphics.commitEntityState(SHOT_START + 0.001, projectile);
            projectile.setX(toX, Curve.LINEAR).setY(toY, Curve.LINEAR).setScale(1.1, Curve.EASE_OUT);
            graphics.commitEntityState(end, projectile);
            projectile.setAlpha(0, Curve.EASE_OUT).setScale(0.6, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, end + 0.04), projectile);
        }

        /** Hit by a shot: flash in the shooter's colour, wobble, and stun stars for an enemy shot. */
        void hit(int shooter, double time, boolean stun) {
            graphics.commitEntityState(time, hitGlow);
            hitGlow.setTint(Palette.PLAYER_LIGHT[shooter], Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE)
                    .setScale(0.6, Curve.IMMEDIATE);
            graphics.commitEntityState(time + 0.001, hitGlow);
            hitGlow.setAlpha(0, Curve.EASE_IN).setScale(1.2, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.25), hitGlow);
            if (!stun) {
                return;
            }
            graphics.commitEntityState(time, sprite);
            sprite.setRotation(0.4, Curve.EASE_OUT);
            graphics.commitEntityState(time + 0.04, sprite);
            sprite.setRotation(-0.3, Curve.EASE_IN_AND_OUT).setTint(Palette.STUN_TINT, Curve.LINEAR);
            graphics.commitEntityState(time + 0.1, sprite);
            sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(time + 0.16, sprite);
            tinted = true;
            if (!starsShown) {
                starsShown = true;
                graphics.commitEntityState(time, stars);
                stars.setAlpha(1, Curve.IMMEDIATE).setScale(0, Curve.IMMEDIATE);
                graphics.commitEntityState(time + 0.001, stars);
                stars.setScale(1, Curve.ELASTIC);
                graphics.commitEntityState(Math.min(1, time + 0.2), stars);
            }
        }

        /** End of turn state: stun, message and tooltip. */
        void refresh() {
            if (robot.isStunned()) {
                // the stars keep spinning while the robot is stunned
                starRotation += Math.PI;
                stars.setRotation(starRotation, Curve.LINEAR);
            } else if (starsShown) {
                starsShown = false;
                graphics.commitEntityState(0.8, stars, sprite);
                stars.setAlpha(0, Curve.EASE_IN).setScale(0.3, Curve.EASE_IN);
                sprite.setTint(0xFFFFFF, Curve.LINEAR);
                tinted = false;
            } else if (tinted) {
                sprite.setTint(0xFFFFFF);
                tinted = false;
            }
            String text = robot.getAction().getMessage();
            text = text == null ? "" : text;
            if (!text.equals(shownMessage)) {
                shownMessage = text;
                message.setText(text);
            }
            // on the top row there is no room above the robot
            boolean below = robot.getPosition().getY() == 0;
            if (below != messageBelow) {
                messageBelow = below;
                message.setAnchorY(below ? 0 : 1).setY(below ? tile / 2 : -tile / 2);
            }
            refreshTooltip();
        }

        private String spriteImage(Direction direction) {
            return ROBOT_SPRITES[robot.getOwner()] + "-" + direction.getSpriteSuffix() + ".png";
        }

        private void refreshTooltip() {
            StringBuilder text = new StringBuilder("Robot ").append(robot.getId())
                    .append(" (player ").append(robot.getOwner()).append(")")
                    .append("\nposition: ").append(robot.getPosition());
            if (robot.isStunned()) {
                text.append("\nstunned: ").append(robot.getStun()).append(robot.getStun() > 1 ? " turns" : " turn");
            }
            if (shootingAndBombs) {
                text.append("\ncooldown: ").append(robot.getCooldown());
            }
            text.append("\naction: ").append(robot.getAction().instruction());
            tooltips.setTooltipText(sprite, text.toString());
        }
    }
}
