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
 *   0.00        robots of crashed players fade out
 *   0.00 - 0.40  robots walk (or bump)
 *   0.25 - 0.56  portal: shrink and spin into the entrance, pop out of the exit
 *   0.42        PAINT: the square (and duo paint squares) pop in the robot's colour
 *   0.45 - 0.85  bombs: launched at 0.45, roll one square per sub-step (0.45-0.65, 0.65-0.85),
 *                explode at the end of their sub-step (cone painted, robots hit get stun stars)
 * </pre>
 * No entity is created after {@link #init}: effects use pre-created pools.
 */
public class Viewer {

    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08", "robot-01", "robot-08"};
    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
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

    /** Animates one turn from its events. */
    public void update(TurnResult result) {
        effects.startTurn();
        PaintSchedule schedule = new PaintSchedule();

        showCrashes(result.getCrashes());
        animateMoves(result.getMoves());
        result.getPortalJumps().forEach(jump -> robotViews.get(jump.getRobotId()).jump(jump));
        for (PaintEvent paint : result.getPaints()) {
            schedule.paintAt(paint.getPoint(), PAINT_TIME);
            if (paint.isPainted()) {
                effects.robotSplash(paint.getPoint(), paint.getPlayer(), PAINT_TIME);
            }
        }
        animateBombs(result, schedule);
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, PAINT_TIME), schedule.isElastic(p));
        }
        portalViews.forEach(PortalView::idle);
        effects.applyShakes();
        robotViews.values().forEach(RobotView::refresh);
        hud.update(result.getTurn(), scores(), MOVE_END, new boolean[Rules.TEAM_COUNT]);
    }

    /** The robots of crashed players fade out, their panel is greyed out. */
    public void showCrashes(List<Crash> crashes) {
        for (Crash crash : crashes) {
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

    // ------------------------------------------------------------------ bombs

    private void animateBombs(TurnResult result, PaintSchedule schedule) {
        for (BombLaunch launch : result.getLaunches()) {
            robotViews.get(launch.getRobotId()).face(launch.getDirection(), BOMB_START);
            BombView view = freeBombView();
            if (view != null) {
                bombsById.put(launch.getBombId(), view);
                view.launch(launch);
            }
        }
        for (BombRelay relay : result.getRelays()) {
            robotViews.get(relay.getRobotId()).face(relay.getDirection(), bombTime(relay.getSubStep()));
        }
        for (BombMove move : result.getBombMoves()) {
            BombView view = bombsById.get(move.getBombId());
            if (view != null) {
                view.roll(move);
            }
        }
        for (Explosion explosion : result.getExplosions()) {
            double time = bombTime(explosion.getSubStep());
            BombView view = bombsById.remove(explosion.getBombId());
            if (view != null) {
                view.burst(time);
            }
            effects.explosion(explosion.getImpact(), explosion.getPlayer(), time);
            for (Point p : explosion.getCone()) {
                schedule.paintAt(p, time);
            }
            for (int id : explosion.getStunnedRobotIds()) {
                robotViews.get(id).hit(explosion.getPlayer(), time);
            }
        }
        for (Bomb bomb : state.getBombs()) {
            BombView view = bombsById.get(bomb.getId());
            if (view != null) {
                view.refresh(bomb);
            }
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

    // ================================================================ helpers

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

    /** A rolling bomb of the pool. */
    private final class BombView {

        private final Group group;
        private final Sprite sprite;
        private final Sprite glow;

        BombView() {
            glow = graphics.createSprite().setImage("glow.png")
                    .setBaseWidth(tile * 5 / 4).setBaseHeight(tile * 5 / 4)
                    .setAnchor(0.5).setAlpha(0.5).setBlendMode(BlendMode.ADD);
            sprite = graphics.createSprite().setImage("bomb.png")
                    .setBaseWidth(tile * 7 / 10).setBaseHeight(tile * 7 / 10)
                    .setAnchor(0.5);
            group = graphics.createGroup(glow, sprite).setAlpha(0).setZIndex(ZOrder.BOMB);
            boardGroup.add(group);
        }

        void launch(BombLaunch launch) {
            Point p = launch.getFrom();
            graphics.commitEntityState(BOMB_START, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE)
                    .setScale(1, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
            glow.setTint(Palette.PLAYER[launch.getPlayer()], Curve.IMMEDIATE);
            graphics.commitEntityState(BOMB_START + INSTANT, group, glow);
        }

        void roll(BombMove move) {
            double start = bombTime(move.getSubStep() - 1);
            graphics.commitEntityState(start, group);
            group.setX(centerX(move.getTo().getX()), Curve.LINEAR).setY(centerY(move.getTo().getY()), Curve.LINEAR);
            graphics.commitEntityState(bombTime(move.getSubStep()), group);
            sprite.setRotation(sprite.getRotation() + Math.PI, Curve.LINEAR);
            graphics.commitEntityState(bombTime(move.getSubStep()), sprite);
        }

        void burst(double time) {
            graphics.commitEntityState(time, group);
            group.setScale(1.8, Curve.EASE_OUT).setAlpha(0, Curve.EASE_OUT);
            graphics.commitEntityState(Math.min(1, time + 0.1), group);
            tooltips.removeTooltipText(sprite);
        }

        /** End of turn: owner colour and tooltip. */
        void refresh(Bomb bomb) {
            glow.setTint(Palette.PLAYER[bomb.getOwner()]);
            tooltips.setTooltipText(sprite, "Bomb " + bomb.getId() + " (player " + bomb.getOwner() + ")\nposition: "
                    + bomb.getPosition() + "\ndirection: " + bomb.getDirection());
        }
    }

    /** Robot sprite, its shadow, stun stars, id badge and message, grouped so they move together. */
    private final class RobotView {

        private final Robot robot;
        private final Group group;
        private final Sprite sprite;
        private final Sprite stars;
        private final Sprite hitGlow;
        private final Text message;
        private Direction facing;
        private boolean starsShown;
        private double starRotation;
        private boolean tinted;
        private String shownMessage = "";
        private boolean messageBelow;
        private boolean removed;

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

        /** The robots of a crashed player disintegrate (placeholder: they fade out). */
        void disintegrate() {
            group.setAlpha(0, Curve.EASE_IN).setScale(1.4, Curve.EASE_IN);
            graphics.commitEntityState(MOVE_END, group);
            tooltips.removeTooltipText(sprite);
            removed = true;
        }

        /** Hit by an explosion: flash in the bomb owner's colour, wobble and stun stars. */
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
        }

        /** End of turn state: stun, message and tooltip. */
        void refresh() {
            if (removed) {
                return;
            }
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
            if (bombsEnabled) {
                text.append("\ncooldown: ").append(robot.getCooldown());
            }
            text.append("\naction: ").append(robot.getAction().instruction());
            tooltips.setTooltipText(sprite, text.toString());
        }
    }
}
