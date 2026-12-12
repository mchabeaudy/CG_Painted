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
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.BombRelay;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.WakeUp;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Circle;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.RoundedRectangle;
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
 *   0.00 - 0.20  robots of crashed players glitch, break into pixels and a BUG pops up
 *   0.00 - 0.40  robots walk (or bump)
 *   0.25 - 0.56  portal: shrink and spin into the entrance, pop out of the exit
 *   0.42        PAINT: the robot squashes, the square splashes and pops in the robot's colour; allies painting side by side
 *               are linked and the squares of the line of 4 pop one after the other
 *   0.45 - 0.85  bombs: launched at 0.45, roll one square per sub-step (0.45-0.65, 0.65-0.85),
 *                relayed (kick, new colour) or exploded at the end of their sub-step (the T cone
 *                is painted from the impact outwards, robots hit get stun stars)
 *   0.86 - 1.00  wake-up of stunned robots next to an active ally
 * </pre>
 * No entity is created after {@link #init}: effects use pre-created pools.
 */
public class Viewer {

    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08", "robot-01", "robot-08"};
    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
    /** Rotation of a rolling bomb (radius 0.35 square) per square travelled. */
    private static final double ROLL_ANGLE = 1 / 0.35;
    /** Size of the bomb sprite pool per robot; bombs beyond it are not drawn. */
    private static final int BOMB_POOL_PER_ROBOT = 3;

    private final GraphicEntityModule graphics;
    private final TooltipModule tooltips;
    private final ToggleModule toggles;
    private final GameState state;
    private final Board board;
    private final MapStyle style;
    private final Layout layout;
    private final boolean bombsEnabled;

    private int tile;
    private BoardContext boardContext;
    private Grid grid;
    private Group boardGroup;
    private Floor floor;
    private Effects effects;
    private Hud hud;
    private List<Player> players;
    /** True between the first event of a frame (crash or turn) and the end of {@link #update}. */
    private boolean frameOpen;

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
        this.layout = Layout.standard();
        this.bombsEnabled = league.hasBombs();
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
        if (bombsEnabled) {
            for (int i = 0; i < BOMB_POOL_PER_ROBOT * state.getRobots().size(); i++) {
                bombViews.add(new BombView());
            }
        }
    }

    private void initHud(int x, int y) {
        hud = new Hud(graphics, layout, board.paintableCount());
        hud.initPlayers(players);
        hud.initBar(x, y, grid.width(), style, board.getWidth(), board.getHeight(), ZOrder.HUD);
        hud.update(0, scores(), 0, new boolean[Rules.TEAM_COUNT]);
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

    /** Recycles the effect pools once per frame (a crash and the turn that follows share a frame). */
    private void openFrame() {
        if (!frameOpen) {
            frameOpen = true;
            effects.startTurn();
        }
    }

    /** Animates one turn from its events. */
    public void update(TurnResult result) {
        openFrame();
        PaintSchedule schedule = new PaintSchedule();

        robotViews.values().forEach(RobotView::startUpdate);
        showCrashes(result.getCrashes());
        animateMoves(result.getMoves());
        result.getPortalJumps().forEach(jump -> robotViews.get(jump.getRobotId()).jump(jump));
        animatePaints(result.getPaints(), schedule);
        animateBombs(result, schedule);
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, PAINT_TIME), schedule.isElastic(p));
        }
        animateWakeUps(result.getWakeUps());
        portalViews.forEach(PortalView::idle);
        effects.applyShakes();
        robotViews.values().forEach(RobotView::refresh);
        hud.update(result.getTurn(), scores(), BOMB_START, new boolean[Rules.TEAM_COUNT]);
        robotViews.values().forEach(RobotView::endUpdate);
        frameOpen = false;
    }

    /** The robots of crashed players disintegrate and a BUG pops up, their card is greyed out. */
    public void showCrashes(List<Crash> crashes) {
        for (Crash crash : crashes) {
            openFrame();
            hud.greyOut(crash.getPlayer());
            for (int id : crash.getRobotIds()) {
                RobotView view = robotViews.get(id);
                if (view != null) {
                    view.disintegrate();
                }
            }
        }
    }

    private int[] scores() {
        return new int[] {state.teamScore(0), state.teamScore(1)};
    }

    private void animateMoves(List<MoveEvent> moves) {
        for (MoveEvent move : moves) {
            RobotView view = robotViews.get(move.getRobotId());
            view.face(move.getDirection(), 0);
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getTo());
            }
        }
    }

    // ------------------------------------------------------------------ paint

    /**
     * PAINT: the robot squashes and splashes its square. Allies painting side by side are linked by a glowing
     * beam and the two extra squares of the line of 4 pop right after the first two.
     */
    private void animatePaints(List<PaintEvent> paints, PaintSchedule schedule) {
        List<Long> linked = new ArrayList<>();
        for (PaintEvent paint : paints) {
            Point p = paint.getPoint();
            RobotView view = robotViews.get(paint.getRobotId());
            double time = PAINT_TIME;
            if (paint.isDuo()) {
                time += DUO_STAGGER;
                schedule.paintElasticAt(p, time);
                long key = Math.min(paint.getRobotId(), paint.getPartnerRobotId()) * 1000L
                        + Math.max(paint.getRobotId(), paint.getPartnerRobotId());
                if (!linked.contains(key)) {
                    linked.add(key);
                    Grid.Pixel a = grid.center(state.getRobot(paint.getRobotId()).getPosition());
                    Grid.Pixel b = grid.center(state.getRobot(paint.getPartnerRobotId()).getPosition());
                    effects.link(a, b, Palette.PLAYER_LIGHT[paint.getPlayer()], PAINT_TIME - 0.05, PAINT_TIME + 0.3);
                    Grid.Pixel middle = new Grid.Pixel((a.x() + b.x()) / 2, (a.y() + b.y()) / 2);
                    effects.flash(middle, Palette.PLAYER_LIGHT[paint.getPlayer()], PAINT_TIME, 1.6, 0.18);
                    effects.popText(middle, "DUO!", Palette.TEAM_LIGHT[Rules.team(paint.getPlayer())], PAINT_TIME,
                            PAINT_TIME + 0.4);
                }
            } else {
                schedule.paintAt(p, time);
                view.paintPulse(PAINT_TIME);
            }
            if (paint.isPainted()) {
                effects.robotSplash(p, paint.getPlayer(), time);
            }
        }
    }

    // ------------------------------------------------------------------ bombs

    private void animateBombs(TurnResult result, PaintSchedule schedule) {
        for (BombLaunch launch : result.getLaunches()) {
            RobotView robot = robotViews.get(launch.getRobotId());
            robot.face(launch.getDirection(), BOMB_START);
            robot.lunge(launch.getDirection(), BOMB_START);
            BombView view = freeBombView();
            if (view != null) {
                bombsById.put(launch.getBombId(), view);
                view.launch(launch, robot.robot.getAction().getFuse());
            }
        }
        // sub-step after sub-step so that the commits of every entity stay in chronological order
        for (int subStep = 0; subStep <= Rules.BOMB_SPEED; subStep++) {
            for (BombMove move : result.getBombMoves(subStep)) {
                BombView view = bombsById.get(move.getBombId());
                if (view != null) {
                    view.roll(move);
                }
            }
            for (BombRelay relay : result.getRelays()) {
                if (relay.getSubStep() == subStep) {
                    relay(relay);
                }
            }
            for (Explosion explosion : result.getExplosions()) {
                if (explosion.getSubStep() == subStep) {
                    explode(explosion, schedule);
                }
            }
        }
        for (Bomb bomb : state.getBombs()) {
            BombView view = bombsById.get(bomb.getId());
            if (view != null) {
                view.refresh(bomb);
            }
        }
    }

    /** The ball is kicked in a new direction by an ally, and now has its colour. */
    private void relay(BombRelay relay) {
        double time = bombTime(relay.getSubStep());
        RobotView robot = robotViews.get(relay.getRobotId());
        robot.face(relay.getDirection(), time);
        robot.lunge(relay.getDirection(), time);
        BombView view = bombsById.get(relay.getBombId());
        if (view != null) {
            view.relay(relay);
        }
        Grid.Pixel at = grid.center(relay.getAt());
        effects.ring(at, Palette.PLAYER[relay.getNewOwner()], time, time + 0.2, 0.3, 1.8);
        effects.flash(at, Palette.PLAYER_LIGHT[relay.getNewOwner()], time, 1.5, 0.16);
        effects.popText(at, "RELAY!", Palette.PLAYER_LIGHT[relay.getNewOwner()], time, Math.min(1, time + 0.3));
    }

    private void explode(Explosion explosion, PaintSchedule schedule) {
        double time = bombTime(explosion.getSubStep());
        BombView view = bombsById.remove(explosion.getBombId());
        if (view != null) {
            view.burst(time);
        }
        Point impact = explosion.getImpact();
        effects.explosion(impact, explosion.getPlayer(), time, explosion.getCause() == Explosion.Cause.BOMB);
        // the T cone is painted from the impact outwards
        for (Point p : explosion.getCone()) {
            double paintTime = Math.min(0.99, time + CONE_STAGGER * distance(p, impact));
            schedule.paintAt(p, paintTime);
        }
        for (int id : explosion.getStunnedRobotIds()) {
            robotViews.get(id).hit(explosion.getPlayer(), time);
        }
    }

    private BombView freeBombView() {
        for (BombView view : bombViews) {
            if (!bombsById.containsValue(view)) {
                return view;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- wake-up

    /** An active ally next to a stunned robot helps it: green beam, flash and rising "+". */
    private void animateWakeUps(List<WakeUp> wakeUps) {
        for (WakeUp wake : wakeUps) {
            Grid.Pixel helper = grid.center(state.getRobot(wake.getHelperRobotId()).getPosition());
            Grid.Pixel target = grid.center(state.getRobot(wake.getRobotId()).getPosition());
            effects.link(helper, target, Palette.HEAL_GREEN, WAKE, WAKE + 0.14);
            effects.flash(target, Palette.HEAL_GREEN, WAKE, 1.4, 0.14, 0.6);
            effects.ring(target, Palette.HEAL_GREEN, WAKE, WAKE + 0.14, 0.4, 1.6);
            effects.plus(helper, target, Palette.HEAL_GREEN, WAKE, 1);
            effects.popText(target, "WAKE UP!", Palette.HEAL_GREEN, WAKE, 1);
        }
    }

    // ================================================================ helpers

    private static int distance(Point a, Point b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY());
    }

    private int centerX(int x) {
        return grid.centerX(x);
    }

    private int centerY(int y) {
        return grid.centerY(y);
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

    /**
     * A rolling bomb of the pool: a ball tinted with its owner's colour that really rolls (its
     * rotation follows the distance travelled) and shows its fuse when it has one.
     */
    private final class BombView {

        private final Group group;
        private final Sprite sprite;
        private final Sprite glow;
        private final Sprite halo;
        private final Text fuseText;
        private double angle;
        private int fuse = Bomb.NO_FUSE;

        BombView() {
            int size = tile * 7 / 10;
            glow = graphics.createSprite().setImage("glow.png")
                    .setBaseWidth(tile * 5 / 4).setBaseHeight(tile * 5 / 4)
                    .setAnchor(0.5).setAlpha(0.5).setBlendMode(BlendMode.ADD);
            halo = graphics.createSprite().setImage("ring.png")
                    .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                    .setAnchor(0.5);
            sprite = graphics.createSprite().setImage("bomb.png")
                    .setBaseWidth(size).setBaseHeight(size)
                    .setAnchor(0.5);
            fuseText = graphics.createText("")
                    .setFontFamily(Palette.FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(Math.max(16, tile * 4 / 10))
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(5)
                    .setAnchor(0.5)
                    .setY(tile / 14)
                    .setAlpha(0);
            group = graphics.createGroup(glow, halo, sprite, fuseText).setAlpha(0).setZIndex(ZOrder.BOMB);
            boardGroup.add(group);
        }

        void launch(BombLaunch launch, int launchFuse) {
            Point p = launch.getFrom();
            fuse = launchFuse;
            graphics.commitEntityState(BOMB_START, group, sprite, halo, glow, fuseText);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE)
                    .setScale(0.3, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
            tint(Palette.PLAYER[launch.getPlayer()]);
            showFuse();
            graphics.commitEntityState(BOMB_START + INSTANT, group, sprite, halo, glow, fuseText);
            group.setScale(1, Curve.ELASTIC);
            graphics.commitEntityState(BOMB_START + 0.1, group);
        }

        /** Rolls one square: the ball turns by the angle matching the distance travelled. */
        void roll(BombMove move) {
            double start = bombTime(move.getSubStep() - 1);
            double end = bombTime(move.getSubStep());
            int sign = move.getTo().getX() + move.getTo().getY() > move.getFrom().getX() + move.getFrom().getY()
                    ? 1 : -1;
            graphics.commitEntityState(start, group, sprite);
            group.setX(centerX(move.getTo().getX()), Curve.LINEAR).setY(centerY(move.getTo().getY()), Curve.LINEAR);
            angle += sign * ROLL_ANGLE;
            sprite.setRotation(angle, Curve.LINEAR);
            graphics.commitEntityState(end, group, sprite);
            if (fuse > 0) {
                graphics.commitEntityState(end - INSTANT, fuseText);
                fuse--;
                showFuse();
                graphics.commitEntityState(end, fuseText);
            }
        }

        /** The bomb now belongs to the relayer: new colour, new fuse. */
        void relay(BombRelay relay) {
            double time = bombTime(relay.getSubStep());
            graphics.commitEntityState(time, halo, glow, fuseText);
            fuse = relay.getFuse();
            tint(Palette.PLAYER[relay.getNewOwner()]);
            showFuse();
            graphics.commitEntityState(time + INSTANT, halo, glow, fuseText);
        }

        void burst(double time) {
            graphics.commitEntityState(time, group);
            group.setScale(1.8, Curve.EASE_OUT).setAlpha(0, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.1), group);
            tooltips.removeTooltipText(sprite);
        }

        /** The ball is black: its owner's colour is the halo and the glow around it. */
        private void tint(int color) {
            halo.setTint(color, Curve.IMMEDIATE);
            glow.setTint(color, Curve.IMMEDIATE);
        }

        private void showFuse() {
            fuseText.setText(fuse >= 0 ? String.valueOf(fuse) : "").setAlpha(fuse >= 0 ? 1 : 0, Curve.IMMEDIATE);
        }

        /** End of turn: owner colour, fuse and tooltip. */
        void refresh(Bomb bomb) {
            fuse = bomb.getFuse();
            showFuse();
            tint(Palette.PLAYER[bomb.getOwner()]);
            tooltips.setTooltipText(sprite, "Bomb " + bomb.getId() + " (player " + bomb.getOwner() + ")\nposition: "
                    + bomb.getPosition() + "\ndirection: " + bomb.getDirection()
                    + (bomb.getFuse() >= 0 ? "\nfuse: " + bomb.getFuse() : ""));
        }
    }

    /**
     * Robot sprite on a disc of its player's colour, its shadow, stun stars and label, bomb
     * cooldown bar, id badge and message, grouped so they move together.
     */
    private final class RobotView {

        private final Robot robot;
        private final Group group;
        private final Sprite sprite;
        private final Sprite stars;
        private final Sprite hitGlow;
        private final Text message;
        private final Group stunLabel;
        private final Text stunText;
        private final Rectangle cooldownFill;
        private final int cooldownWidth;
        private final Text bug;
        private Direction facing;
        private boolean starsShown;
        private double starRotation;
        private boolean tinted;
        private String shownMessage = "";
        private String shownStun = "";
        private int shownCooldownWidth = -1;
        private boolean messageBelow;
        private boolean removed;
        /** Frames since the crash (BUG text): 0 during the crash frame, -1 when there was no crash. */
        private int bugAge = -1;

        RobotView(Robot robot) {
            this.robot = robot;
            this.facing = robot.getFacing();
            int owner = robot.getOwner();
            int size = tile * 9 / 10;
            Sprite shadow = graphics.createSprite().setImage("shadow.png")
                    .setBaseWidth(size).setBaseHeight(size / 2)
                    .setAnchor(0.5).setY(tile * 3 / 10).setAlpha(0.8);
            // the colour of the player, so that allies of a team are told apart
            int ringWidth = Math.max(4, tile / 12);
            Group disc = graphics.createGroup(
                    graphics.createCircle()
                            .setRadius(tile * 47 / 100)
                            .setFillColor(Palette.PLAYER[owner]).setAlpha(0.4)
                            .setLineColor(0xFFFFFF).setLineWidth(ringWidth + 4),
                    graphics.createCircle()
                            .setRadius(tile * 47 / 100)
                            .setLineColor(Palette.PLAYER[owner]).setLineWidth(ringWidth));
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
                            .setFillColor(Palette.PLAYER_DARK[owner])
                            .setLineColor(0xFFFFFF).setLineWidth(2),
                    graphics.createText(String.valueOf(robot.getId()))
                            .setFontFamily(Palette.FONT)
                            .setFontSize(badgeRadius * 3 / 2)
                            .setFontWeight(FontWeight.BOLD)
                            .setFillColor(0xFFFFFF)
                            .setAnchor(0.5))
                    .setX(tile / 2 - badgeRadius / 2).setY(-tile / 2 + badgeRadius / 2);

            int labelHeight = Math.max(20, tile * 3 / 10);
            int labelWidth = tile * 27 / 20;
            RoundedRectangle pill = graphics.createRoundedRectangle()
                    .setWidth(labelWidth).setHeight(labelHeight).setRadius(labelHeight / 2)
                    .setX(-labelWidth / 2).setY(tile * 3 / 10 - labelHeight / 2)
                    .setFillColor(0x12141C).setAlpha(0.92)
                    .setLineColor(Palette.STAR_YELLOW).setLineWidth(2);
            stunText = graphics.createText("STUNNED")
                    .setFontFamily(Palette.FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(labelHeight * 62 / 100)
                    .setFillColor(Palette.STAR_YELLOW)
                    .setAnchor(0.5)
                    .setY(tile * 3 / 10)
                    .setMaxWidth(labelWidth - 8);
            stunLabel = graphics.createGroup(pill, stunText).setAlpha(0);

            cooldownWidth = tile * 7 / 10;
            int barHeight = Math.max(5, tile / 14);
            int barY = tile * 46 / 100 - barHeight / 2;
            Rectangle cooldownTrack = graphics.createRectangle()
                    .setX(-cooldownWidth / 2 - 1).setY(barY - 1)
                    .setWidth(cooldownWidth + 2).setHeight(barHeight + 2)
                    .setFillColor(0x05070B).setAlpha(bombsEnabled ? 0.85 : 0).setLineWidth(0);
            cooldownFill = graphics.createRectangle()
                    .setX(-cooldownWidth / 2).setY(barY)
                    .setWidth(cooldownWidth).setHeight(barHeight)
                    .setFillColor(Palette.READY).setAlpha(bombsEnabled ? 1 : 0).setLineWidth(0);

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
            group = graphics.createGroup(shadow, disc, hitGlow, sprite, stars, badge, stunLabel, cooldownTrack,
                    cooldownFill, message)
                    .setX(centerX(robot.getPosition().getX()))
                    .setY(centerY(robot.getPosition().getY()))
                    .setZIndex(ZOrder.ROBOT);
            boardGroup.add(group);

            bug = graphics.createText("BUG")
                    .setFontFamily(Palette.FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(Math.max(36, tile * 6 / 10))
                    .setFillColor(Palette.BUG_RED)
                    .setStrokeColor(0xFFFFFF)
                    .setStrokeThickness(Math.max(5, tile / 10))
                    .setAnchor(0.5)
                    .setRotation(-0.15)
                    .setAlpha(0)
                    .setZIndex(ZOrder.TEXT);
            boardGroup.add(bug);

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

        /** The robot lunges towards {@code direction} (throwing or kicking a bomb) and comes back. */
        void lunge(Direction direction, double time) {
            graphics.commitEntityState(time, sprite);
            sprite.setX(direction.getDx() * tile * 16 / 100, Curve.EASE_OUT)
                    .setY(direction.getDy() * tile * 16 / 100, Curve.EASE_OUT);
            graphics.commitEntityState(time + 0.05, sprite);
            sprite.setX(0, Curve.EASE_IN_AND_OUT).setY(0, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(time + 0.14, sprite);
        }

        /** PAINT: the robot squashes and stretches while it paints. */
        void paintPulse(double time) {
            graphics.commitEntityState(time, sprite);
            sprite.setScale(1.16, Curve.EASE_OUT);
            graphics.commitEntityState(time + 0.06, sprite);
            sprite.setScale(0.92, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(time + 0.12, sprite);
            sprite.setScale(1, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(time + 0.19, sprite);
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

        /**
         * The robot of a crashed player glitches, breaks into pixels (its paint stays) and a big
         * BUG pops up above it.
         */
        void disintegrate() {
            if (removed) {
                return;
            }
            removed = true;
            bugAge = 0;
            int x = group.getX();
            int y = group.getY();
            int shake = Math.max(3, tile / 14);
            graphics.commitEntityState(0, group, sprite);
            sprite.setTint(Palette.BUG_RED, Curve.LINEAR);
            for (int k = 1; k <= 4; k++) {
                group.setX(x + (k % 2 == 0 ? -shake : shake), Curve.LINEAR).setAlpha(k % 2 == 0 ? 1 : 0.5, Curve.LINEAR);
                graphics.commitEntityState(DISINTEGRATE_TIME * k / 5, group, sprite);
            }
            group.setX(x, Curve.LINEAR).setAlpha(0, Curve.IMMEDIATE);
            graphics.commitEntityState(DISINTEGRATE_TIME, group);

            Grid.Pixel at = new Grid.Pixel(x, y);
            effects.debris(at, tile * 9 / 10, robot.getOwner(), 31 * robot.getId() + 7, DISINTEGRATE_TIME);
            effects.flash(at, 0xFFE3E8, DISINTEGRATE_TIME, 1.8, 0.16);
            effects.ring(at, Palette.BUG_RED, DISINTEGRATE_TIME, DISINTEGRATE_TIME + 0.25, 0.4, 2.2);

            graphics.commitEntityState(DISINTEGRATE_TIME, bug);
            bug.setX(x, Curve.IMMEDIATE).setY(Math.max(y - tile * 7 / 10, bug.getFontSize()), Curve.IMMEDIATE)
                    .setScale(0.2, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
            graphics.commitEntityState(DISINTEGRATE_TIME + INSTANT, bug);
            bug.setScale(1.3, Curve.EASE_OUT);
            graphics.commitEntityState(DISINTEGRATE_TIME + 0.12, bug);
            bug.setScale(1, Curve.EASE_IN_AND_OUT).setRotation(-0.08, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(DISINTEGRATE_TIME + 0.2, bug);
            tooltips.removeTooltipText(sprite);
        }

        /** Start of a frame: the BUG of the previous frame fades out. */
        void startUpdate() {
            if (bugAge == 1) {
                graphics.commitEntityState(0.3, bug);
                bug.setAlpha(0, Curve.EASE_IN).setScale(1.4, Curve.EASE_IN);
                graphics.commitEntityState(0.55, bug);
                bugAge = 2;
            }
        }

        void endUpdate() {
            if (bugAge == 0) {
                bugAge = 1;
            }
        }

        /** Hit by an explosion: flash in the bomb owner's colour, wobble, stun stars and label. */
        void hit(int shooter, double time) {
            graphics.commitEntityState(time, hitGlow);
            hitGlow.setTint(Palette.PLAYER_LIGHT[shooter], Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE)
                    .setScale(0.6, Curve.IMMEDIATE);
            graphics.commitEntityState(Math.min(1, time + INSTANT), hitGlow);
            hitGlow.setAlpha(0, Curve.EASE_IN).setScale(1.2, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.25), hitGlow);
            graphics.commitEntityState(time, sprite);
            sprite.setRotation(0.4, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.04), sprite);
            sprite.setRotation(-0.3, Curve.EASE_IN_AND_OUT).setTint(Palette.STUN_TINT, Curve.LINEAR);
            graphics.commitEntityState(Math.min(1, time + 0.1), sprite);
            sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.16), sprite);
            tinted = true;
            if (!starsShown) {
                starsShown = true;
                graphics.commitEntityState(time, stars);
                stars.setAlpha(1, Curve.IMMEDIATE).setScale(0, Curve.IMMEDIATE);
                graphics.commitEntityState(Math.min(1, time + INSTANT), stars);
                stars.setScale(1, Curve.ELASTIC);
                graphics.commitEntityState(Math.min(1, time + 0.2), stars);
            }
            // the label pops up
            graphics.commitEntityState(time, stunLabel, stunText);
            shownStun = stunLabelText();
            stunText.setText(shownStun);
            stunLabel.setAlpha(1, Curve.IMMEDIATE).setScale(0.3, Curve.IMMEDIATE);
            graphics.commitEntityState(Math.min(1, time + INSTANT), stunLabel, stunText);
            stunLabel.setScale(1, Curve.ELASTIC);
            graphics.commitEntityState(Math.min(1, time + 0.2), stunLabel);
        }

        private String stunLabelText() {
            return "STUNNED ×" + robot.getStun();
        }

        /** End of turn state: stun, cooldown, message and tooltip. */
        void refresh() {
            if (removed) {
                return;
            }
            if (robot.isStunned()) {
                // the stars keep spinning while the robot is stunned
                starRotation += Math.PI;
                stars.setRotation(starRotation, Curve.LINEAR);
                String text = stunLabelText();
                if (!text.equals(shownStun)) {
                    shownStun = text;
                    stunText.setText(text);
                }
                stunLabel.setAlpha(1);
            } else if (starsShown) {
                starsShown = false;
                graphics.commitEntityState(WAKE, stars, sprite, stunLabel);
                stars.setAlpha(0, Curve.EASE_IN).setScale(0.3, Curve.EASE_IN);
                stunLabel.setAlpha(0, Curve.EASE_IN).setScale(0.5, Curve.EASE_IN);
                sprite.setTint(0xFFFFFF, Curve.LINEAR);
                tinted = false;
            } else if (tinted) {
                sprite.setTint(0xFFFFFF);
                tinted = false;
            }
            refreshCooldown();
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

        /** The bar empties when a bomb is launched and fills up until the next one is available. */
        private void refreshCooldown() {
            if (!bombsEnabled) {
                return;
            }
            int cooldown = robot.getCooldown();
            int width = cooldownWidth * (Rules.BOMB_COOLDOWN - cooldown) / Rules.BOMB_COOLDOWN;
            if (width != shownCooldownWidth) {
                shownCooldownWidth = width;
                graphics.commitEntityState(BOMB_START, cooldownFill);
                cooldownFill.setWidth(width, Curve.EASE_OUT)
                        .setFillColor(cooldown == 0 ? Palette.READY : Palette.CHARGING, Curve.LINEAR);
                graphics.commitEntityState(BOMB_START + 0.12, cooldownFill);
            }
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
            if (bombsEnabled) {
                text.append("\nbomb: ").append(robot.getCooldown() == 0 ? "ready" : "cooldown " + robot.getCooldown());
            }
            text.append("\naction: ").append(robot.getAction().instruction());
            tooltips.setTooltipText(sprite, text.toString());
        }
    }
}
