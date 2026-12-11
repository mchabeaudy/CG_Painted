package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.League;
import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Board;
import com.codingame.game.model.Bomb;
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
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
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

    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08"};
    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
    private static final int BOMB_GLOW_COLOR = 0xFFD45A;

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
    private BoardContext boardContext;
    private Grid grid;
    private Group boardGroup;
    private Floor floor;
    private Effects effects;
    private Hud hud;
    private List<Player> players;

    private final Map<Integer, RobotView> robotViews = new HashMap<>();
    private final List<PortalView> portalViews = new ArrayList<>();
    private final List<BombView> bombViews = new ArrayList<>();
    private final Map<Integer, BombView> bombsById = new HashMap<>();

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
        grid = new Grid(tile, board.getWidth(), board.getHeight());
        int blockHeight = grid.height() + MARGIN + Hud.HEIGHT;
        int boardX = frame.x + (frame.width - grid.width()) / 2;
        int boardY = frame.y + (frame.height - blockHeight) / 2;

        boardGroup = graphics.createGroup().setX(boardX).setY(boardY).setZIndex(ZOrder.BOARD);
        boardContext = new BoardContext(graphics, tooltips, toggles, boardGroup, boardX, boardY, grid);
        effects = new Effects(boardContext);
        floor = new Floor(boardContext, board);
        floor.create();
        initPortals();
        state.getRobots().forEach(r -> robotViews.put(r.getId(), new RobotView(r)));
        initPools();
        initDebugOverlay();
        initHud(boardX, boardY + grid.height() + MARGIN);
    }

    private void initPortals() {
        List<Portal> portals = state.getPortals();
        for (int i = 0; i < portals.size(); i++) {
            // the two portals of a pair share their sprite
            portalViews.add(new PortalView(portals.get(i), (i / 2) % PORTAL_SPRITES.length));
        }
    }

    /** Effect pools and bombs: no entity is created after init. */
    private void initPools() {
        effects.createPools();
        if (shootingAndBombs) {
            for (int i = 0; i < Rules.MAX_BOMBS; i++) {
                bombViews.add(new BombView());
            }
        }
        effects.createFlash();
    }

    private void initHud(int x, int y) {
        hud = new Hud(graphics, layout, board.paintableCount());
        hud.initPlayers(players);
        hud.initBar(x, y, grid.width(), style, board.getWidth(), board.getHeight(), ZOrder.HUD);
        hud.update(0, scores(), 0, new boolean[Rules.PLAYER_COUNT]);
    }

    /** Coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(ZOrder.DEBUG);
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
        effects.startTurn();
        PaintSchedule schedule = new PaintSchedule();
        Map<Integer, Double> arrivals = new HashMap<>();

        animateMoves(result.getMoves(), arrivals);
        for (PortalJump jump : result.getPortalJumps()) {
            robotViews.get(jump.getRobotId()).jump(jump);
            arrivals.put(jump.getRobotId(), PORTAL_ARRIVAL);
        }
        result.getShots().forEach(shot -> animateShot(shot, schedule));
        paintUnderRobots(result.getRobotPaint(), arrivals, schedule);
        result.getExplosions().forEach(explosion -> animateExplosion(explosion, schedule));
        result.getCaptures().forEach(capture -> animateCapture(capture, schedule));
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, MOVE_END), schedule.isElastic(p));
        }
        result.getSpawnedBombs().forEach(this::spawnBomb);
        bombsById.values().forEach(b -> b.idle(result.getSpawnedBombs()));
        portalViews.forEach(PortalView::idle);
        effects.applyShakes();
        robotViews.values().forEach(RobotView::refresh);
        hud.update(result.getTurn(), scores(), MOVE_END, capturingPlayers(result));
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

    private static boolean[] capturingPlayers(TurnResult result) {
        boolean[] capturing = new boolean[Rules.PLAYER_COUNT];
        for (int i = 0; i < Rules.PLAYER_COUNT; i++) {
            capturing[i] = result.capturedBy(i) > 0;
        }
        return capturing;
    }

    private void animateMoves(List<MoveEvent> moves, Map<Integer, Double> arrivals) {
        for (MoveEvent move : moves) {
            RobotView view = robotViews.get(move.getRobotId());
            view.face(move.getDirection(), 0);
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getTo());
                arrivals.put(move.getRobotId(), MOVE_END);
            }
        }
    }

    /** Robots paint their square when they arrive on it. */
    private void paintUnderRobots(List<Point> squares, Map<Integer, Double> arrivals, PaintSchedule schedule) {
        for (Point p : squares) {
            Robot robot = state.robotAt(p).orElse(null);
            double time = robot == null ? MOVE_END : arrivals.getOrDefault(robot.getId(), PAINT_WITHOUT_MOVE);
            schedule.paintAt(p, time);
            effects.robotSplash(p, robot == null ? board.get(p).getOwner() : robot.getOwner(), time);
        }
    }

    // ------------------------------------------------------------------ shots

    private void animateShot(ShotEvent shot, PaintSchedule schedule) {
        RobotView shooter = robotViews.get(shot.getRobotId());
        Direction d = shot.getDirection();
        shooter.face(d, SHOT_START);
        shooter.recoil(d);
        List<Point> path = shot.getPath();
        int steps = Math.max(1, path.size());
        double end = SHOT_START + SHOT_STEP * steps;
        for (int i = 0; i < path.size(); i++) {
            schedule.paintAt(path.get(i), SHOT_START + SHOT_STEP * (i + 1));
        }
        Grid.Pixel target;
        if (path.isEmpty()) {
            // the paint hits the wall right in front of the robot
            Grid.Pixel from = grid.center(shot.getFrom());
            target = new Grid.Pixel(from.x() + d.getDx() * tile / 2, from.y() + d.getDy() * tile / 2);
        } else {
            Point last = path.get(path.size() - 1);
            target = grid.center(last);
            effects.shotImpactSplash(last, shot.getPlayer(), end);
        }
        shooter.fire(target, d, end);
        if (shot.hasHitRobot()) {
            robotViews.get(shot.getHitRobotId()).hit(shot.getPlayer(), end, shot.isStun());
        }
    }

    // ------------------------------------------------------------------ bombs

    private void animateExplosion(Explosion explosion, PaintSchedule schedule) {
        BombView bomb = bombsById.remove(explosion.getBombId());
        if (bomb != null) {
            bomb.burst();
        }
        Point c = explosion.getCenter();
        effects.explosion(c, explosion.getPlayer());
        for (Point p : explosion.getArea()) {
            schedule.paintAt(p, BOMB_START + BOMB_STEP * (p.manhattan(c) + 0.4));
        }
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

    /** The captured squares flip in waves, then "+N" pops over the area. */
    private void animateCapture(Capture capture, PaintSchedule schedule) {
        List<List<Point>> waves = capture.getWaves();
        double step = waves.size() <= 1 ? 0 : Math.min(CAPTURE_MAX_STEP, CAPTURE_SPAN / (waves.size() - 1));
        long sumX = 0;
        long sumY = 0;
        for (int i = 0; i < waves.size(); i++) {
            double time = CAPTURE_START + step * i;
            for (Point p : waves.get(i)) {
                schedule.paintElasticAt(p, time);
                sumX += grid.centerX(p.getX());
                sumY += grid.centerY(p.getY());
            }
        }
        int size = capture.getSize();
        effects.capture(new Grid.Pixel((int) (sumX / size), (int) (sumY / size)), capture.getPlayer(), size);
    }

    // ================================================================ helpers

    private int centerX(int x) {
        return grid.centerX(x);
    }

    private int centerY(int y) {
        return grid.centerY(y);
    }

    private static double angle(Direction d) {
        return Math.atan2(d.getDy(), d.getDx());
    }

    private void ring(int x, int y, int color, double time, double end, double fromTiles, double toTiles) {
        effects.ring(new Grid.Pixel(x, y), color, time, end, fromTiles, toTiles);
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
                    .setZIndex(ZOrder.PORTAL);
            swirl = graphics.createSprite()
                    .setImage("swirl.png")
                    .setBaseWidth(tile * 7 / 10).setBaseHeight(tile * 7 / 10)
                    .setAnchor(0.5)
                    .setTint(color)
                    .setAlpha(0.85)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(ZOrder.PORTAL);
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
                    .setAnchor(0.5).setTint(BOMB_GLOW_COLOR).setAlpha(0.45).setBlendMode(BlendMode.ADD);
            sprite = graphics.createSprite().setImage("bomb.png")
                    .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                    .setAnchor(0.5);
            group = graphics.createGroup(glow, sprite).setAlpha(0).setZIndex(ZOrder.BOMB);
            boardGroup.add(group);
        }

        void spawn(Bomb bomb) {
            Point p = bomb.getPosition();
            graphics.commitEntityState(SPAWN_START, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE)
                    .setScale(0, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
            graphics.commitEntityState(SPAWN_START + INSTANT, group);
            group.setScale(1, Curve.ELASTIC);
            ring(centerX(p.getX()), centerY(p.getY()), BOMB_GLOW_COLOR, SPAWN_START, 1, 0.3, 1.8);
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
                    .setZIndex(ZOrder.ROBOT);
            boardGroup.add(group);

            projectile = graphics.createSprite().setImage("projectile.png")
                    .setBaseWidth(tile).setBaseHeight(tile / 2)
                    .setAnchorX(0.85).setAnchorY(0.5)
                    .setTint(Palette.PLAYER[robot.getOwner()])
                    .setAlpha(0).setZIndex(ZOrder.FX);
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
            graphics.commitEntityState(PORTAL_OUT + INSTANT, group);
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

        /** The paint blob flies from the robot to {@code target} and disappears at {@code end}. */
        void fire(Grid.Pixel target, Direction d, double end) {
            int x = centerX(robot.getPosition().getX());
            int y = centerY(robot.getPosition().getY());
            graphics.commitEntityState(SHOT_START, projectile);
            projectile.setX(x + d.getDx() * tile / 3, Curve.IMMEDIATE).setY(y + d.getDy() * tile / 3, Curve.IMMEDIATE)
                    .setRotation(angle(d), Curve.IMMEDIATE)
                    .setScale(0.5, Curve.IMMEDIATE)
                    .setAlpha(1, Curve.IMMEDIATE);
            graphics.commitEntityState(SHOT_START + INSTANT, projectile);
            projectile.setX(target.x(), Curve.LINEAR).setY(target.y(), Curve.LINEAR).setScale(1.1, Curve.EASE_OUT);
            graphics.commitEntityState(end, projectile);
            projectile.setAlpha(0, Curve.EASE_OUT).setScale(0.6, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, end + 0.04), projectile);
        }

        /** Hit by a shot: flash in the shooter's colour, wobble, and stun stars for an enemy shot. */
        void hit(int shooter, double time, boolean stun) {
            graphics.commitEntityState(time, hitGlow);
            hitGlow.setTint(Palette.PLAYER_LIGHT[shooter], Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE)
                    .setScale(0.6, Curve.IMMEDIATE);
            graphics.commitEntityState(time + INSTANT, hitGlow);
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
                graphics.commitEntityState(time + INSTANT, stars);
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
