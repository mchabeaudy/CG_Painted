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
import com.codingame.game.model.event.SquareChange;
import com.codingame.gameengine.module.entities.BitmapText;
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
 * <p>Timeline of a turn (fractions of the frame): robots walk during [0, {@link #MOVE_END}] and
 * jump through portals, then the paint of the shots, of the robots and of the bombs appears, and
 * finally the captured areas flip in waves.
 */
public class Viewer {

    public static final int PLAYER0_COLOR = 0x2E8BFF;
    public static final int PLAYER1_COLOR = 0xFF8A1E;
    private static final int[] PLAYER_COLORS = {PLAYER0_COLOR, PLAYER1_COLOR};
    private static final int[] PLAYER_DARK_COLORS = {0x0B2E5C, 0x5C2E05};
    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08"};
    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    /** Font of the canvas texts. Lato is the CodinGame font, the others are fallbacks. */
    private static final String FONT = "Lato, Arial, Helvetica, sans-serif";

    private static final int BACKDROP_COLOR = 0x1B1F27;
    private static final int TRACK_COLOR = 0x2E3440;
    private static final int STUN_TINT = 0x777777;
    private static final int HUD_HEIGHT = 50;
    private static final int MARGIN = 10;

    /** Robots reach their destination at this point of the frame. */
    private static final double MOVE_END = 0.4;
    private static final double SHOT_TIME = 0.5;
    private static final double ROBOT_PAINT_TIME = 0.55;
    private static final double EXPLOSION_TIME = 0.65;
    private static final double CAPTURE_START = 0.75;
    private static final double CAPTURE_END = 0.95;

    private static final int Z_BOARD = 1;
    private static final int Z_PAINT = 2;
    private static final int Z_PORTAL = 3;
    private static final int Z_BOMB = 4;
    private static final int Z_ROBOT = 5;
    private static final int Z_DEBUG = 6;
    private static final int Z_HUD = 7;

    private final GraphicEntityModule graphics;
    private final TooltipModule tooltips;
    private final ToggleModule toggles;
    private final GameState state;
    private final Board board;
    private final MapStyle style;
    private final Layout layout;

    private int tile;
    private int boardX;
    private int boardY;
    private int boardWidth;

    private Rectangle[][] paintRects;
    private final Map<Integer, RobotView> robotViews = new HashMap<>();
    private final Map<Integer, Entity<?>> bombViews = new HashMap<>();
    /** Entities of each player drawn in the side panels, greyed out when the player is eliminated. */
    private final List<List<Entity<?>>> playerEntities = new ArrayList<>();
    private List<Player> players;

    private final BitmapText[] scores = new BitmapText[Rules.PLAYER_COUNT];
    private Rectangle bar0;
    private Rectangle bar1;
    private Text percent0;
    private Text percent1;
    private Text turnText;
    private int paintable;

    public Viewer(GraphicEntityModule graphics, TooltipModule tooltips, ToggleModule toggles, League league,
            GameState state, MapStyle style) {
        this.graphics = graphics;
        this.tooltips = tooltips;
        this.toggles = toggles;
        this.state = state;
        this.board = state.getBoard();
        this.style = style;
        this.layout = Layout.forLeague(league.getLevel());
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
                .setFillColor(BACKDROP_COLOR).setLineWidth(0);

        tile = Math.min((frame.width - 2 * MARGIN) / board.getWidth(),
                (frame.height - HUD_HEIGHT - 3 * MARGIN) / board.getHeight());
        boardWidth = tile * board.getWidth();
        int blockHeight = tile * board.getHeight() + MARGIN + HUD_HEIGHT;
        boardX = frame.x + (frame.width - boardWidth) / 2;
        boardY = frame.y + (frame.height - blockHeight) / 2;
        paintable = board.paintableCount();

        initBoard();
        initPortals();
        state.getRobots().forEach(r -> robotViews.put(r.getId(), new RobotView(r)));
        initDebugOverlay();
        initPlayers();
        initHud();
        updateHud(0);
    }

    private void initBoard() {
        BufferedGroup ground = graphics.createBufferedGroup().setZIndex(Z_BOARD);
        paintRects = new Rectangle[board.getHeight()][board.getWidth()];
        for (Point p : board.points()) {
            Cell cell = board.get(p);
            ground.add(graphics.createSprite()
                    .setImage(cell == Cell.WALL ? "wall.png" : "ground-tile.png")
                    .setBaseWidth(tile).setBaseHeight(tile)
                    .setX(p.getX() * tile).setY(p.getY() * tile));
            if (cell.isPaintable()) {
                paintRects[p.getY()][p.getX()] = graphics.createRectangle()
                        .setWidth(tile - 2).setHeight(tile - 2)
                        .setX(cellX(p.getX()) + 1).setY(cellY(p.getY()) + 1)
                        .setLineWidth(0)
                        .setZIndex(Z_PAINT);
                setPaint(p, cell);
            }
        }
        ground.setX(boardX).setY(boardY);
    }

    private void initPortals() {
        List<Portal> portals = state.getPortals();
        for (int i = 0; i < portals.size(); i++) {
            Portal portal = portals.get(i);
            Point p = portal.getPosition();
            Sprite sprite = graphics.createSprite()
                    .setImage(PORTAL_SPRITES[(i / 2) % PORTAL_SPRITES.length])
                    .setBaseWidth(tile).setBaseHeight(tile)
                    .setAnchor(0.5)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(Z_PORTAL);
            tooltips.setTooltipText(sprite, "Portal\nposition: " + p + "\nleads to: " + portal.getExit());
        }
    }

    /** Coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(Z_DEBUG);
        int fontSize = Math.max(14, tile * 3 / 10);
        for (int x = 0; x < board.getWidth(); x++) {
            debug.add(debugLabel(String.valueOf(x), cellX(x) + 3, boardY + 1, fontSize));
        }
        for (int y = 1; y < board.getHeight(); y++) {
            debug.add(debugLabel(String.valueOf(y), boardX + 3, cellY(y) + 1, fontSize));
        }
        toggles.displayOnToggleState(debug, DEBUG_TOGGLE, true);
    }

    private Text debugLabel(String text, int x, int y, int fontSize) {
        return graphics.createText(text)
                .setFontFamily(FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(fontSize)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(3)
                .setX(x).setY(y);
    }

    private void initPlayers() {
        for (Player player : players) {
            int i = player.getIndex();
            Layout.PlayerSlot slot = layout.players.get(i);
            boolean left = i == 0;
            List<Entity<?>> entities = new ArrayList<>();

            entities.add(graphics.createRectangle()
                    .setX(slot.avatar.x).setY(slot.avatar.y)
                    .setWidth(slot.avatar.width).setHeight(slot.avatar.height)
                    .setFillColor(0x3B4252).setLineColor(PLAYER_COLORS[i]).setLineWidth(4));
            entities.add(graphics.createSprite()
                    .setImage(player.getAvatarToken())
                    .setX(slot.avatar.x + 2).setY(slot.avatar.y + 2)
                    .setBaseWidth(slot.avatar.width - 4).setBaseHeight(slot.avatar.height - 4));

            int nameSize = Math.min(36, slot.name.height * 11 / 20);
            entities.add(graphics.createText(player.getNicknameToken())
                    .setFontFamily(FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(nameSize)
                    .setFillColor(PLAYER_COLORS[i])
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(4)
                    .setAnchor(0.5)
                    .setX(slot.name.centerX()).setY(slot.name.centerY())
                    .setMaxWidth(slot.name.width - 20));

            // the robot of the player, facing the board, between the avatar and the board
            // (the silver frame of the artwork is about 8 pixels wide around the avatar)
            int gapStart = left ? slot.avatar.x + slot.avatar.width + 8 : slot.name.x;
            int gapEnd = left ? slot.name.x + slot.name.width : slot.avatar.x - 8;
            int icon = Math.min(gapEnd - gapStart - 4, slot.avatar.height / 2);
            entities.add(graphics.createSprite()
                    .setImage(ROBOT_SPRITES[i] + (left ? "-r.png" : "-l.png"))
                    .setBaseWidth(icon).setBaseHeight(icon)
                    .setAnchor(0.5)
                    .setX((gapStart + gapEnd) / 2).setY(slot.avatar.centerY()));
            playerEntities.add(entities);
        }
        scores[0] = scoreText(layout.player0Score, PLAYER0_COLOR);
        scores[1] = scoreText(layout.player1Score, PLAYER1_COLOR);
    }

    private BitmapText scoreText(Layout.Rect rect, int color) {
        return graphics.createBitmapText()
                .setText("0")
                .setFont("americanCaptain")
                .setFontSize(layout.scoreFontSize)
                .setTint(color)
                .setTextAlign(TextAlign.CENTER)
                .setAnchor(0.5)
                .setX(rect.centerX()).setY(rect.centerY())
                .setMaxWidth(rect.width);
    }

    /** Territory bar, turn counter and map style under the board. */
    private void initHud() {
        int y = boardY + tile * board.getHeight() + MARGIN;
        int height = HUD_HEIGHT;
        int middle = y + height / 2;
        graphics.createRectangle()
                .setX(boardX).setY(y).setWidth(boardWidth).setHeight(height)
                .setFillColor(TRACK_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar0 = graphics.createRectangle()
                .setX(boardX).setY(y).setWidth(0).setHeight(height)
                .setFillColor(PLAYER0_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar1 = graphics.createRectangle()
                .setX(boardX + boardWidth).setY(y).setWidth(0).setHeight(height)
                .setFillColor(PLAYER1_COLOR).setLineWidth(0).setZIndex(Z_HUD);

        int pillWidth = height * 6;
        graphics.createRoundedRectangle()
                .setX(boardX + (boardWidth - pillWidth) / 2).setY(y + 4)
                .setWidth(pillWidth).setHeight(height - 8).setRadius((height - 8) / 2)
                .setFillColor(0x11151C)
                .setLineColor(0x8F9BB3).setLineWidth(2).setZIndex(Z_HUD);

        int fontSize = height * 11 / 20;
        percent0 = hudText(boardX + 14, middle, 0, fontSize);
        percent1 = hudText(boardX + boardWidth - 14, middle, 1, fontSize);
        turnText = hudText(boardX + boardWidth / 2, middle, 0.5, fontSize * 8 / 10);
    }

    private Text hudText(int x, int y, double anchorX, int fontSize) {
        return graphics.createText("")
                .setFontFamily(FONT)
                .setFontSize(fontSize)
                .setFontWeight(FontWeight.BOLD)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(4)
                .setAnchorX(anchorX).setAnchorY(0.5)
                .setX(x).setY(y)
                .setZIndex(Z_HUD);
    }

    // ================================================================= update

    /** Animates one turn from its events. */
    public void update(TurnResult result) {
        for (MoveEvent move : result.getMoves()) {
            RobotView view = robotViews.get(move.getRobotId());
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getTo());
            }
        }
        for (PortalJump jump : result.getPortalJumps()) {
            robotViews.get(jump.getRobotId()).jumpTo(jump.getExit());
        }
        for (Explosion explosion : result.getExplosions()) {
            Entity<?> bomb = bombViews.remove(explosion.getBombId());
            bomb.setScale(2, Curve.EASE_OUT).setAlpha(0, Curve.EASE_OUT);
            graphics.commitEntityState(EXPLOSION_TIME, bomb);
        }
        result.getSpawnedBombs().forEach(this::createBomb);
        animatePaint(result);
        robotViews.values().forEach(RobotView::refresh);
        updateHud(result.getTurn());
    }

    /** Greys out the robots and the panel of the eliminated players. */
    public void showEliminations() {
        for (Player player : players) {
            if (!player.isActive()) {
                playerEntities.get(player.getIndex()).forEach(entity -> entity.setAlpha(0.3));
                state.robotsOf(player.getIndex()).forEach(r -> robotViews.get(r.getId()).sprite.setAlpha(0.35));
            }
        }
    }

    /** Each changed square takes its final colour when the event that painted it happens. */
    private void animatePaint(TurnResult result) {
        Map<Point, Double> times = new HashMap<>();
        result.getShots().forEach(shot -> shot.getPainted().forEach(p -> times.put(p, SHOT_TIME)));
        result.getRobotPaint().forEach(p -> times.put(p, ROBOT_PAINT_TIME));
        for (Explosion explosion : result.getExplosions()) {
            explosion.getPainted().forEach(p -> times.put(p, EXPLOSION_TIME));
        }
        for (Capture capture : result.getCaptures()) {
            List<List<Point>> waves = capture.getWaves();
            for (int i = 0; i < waves.size(); i++) {
                double time = CAPTURE_START + (CAPTURE_END - CAPTURE_START) * i / waves.size();
                waves.get(i).forEach(p -> times.put(p, time));
            }
        }
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            Rectangle rect = paintRects[p.getY()][p.getX()];
            double time = times.getOrDefault(p, ROBOT_PAINT_TIME);
            graphics.commitEntityState(Math.max(0, time - 0.05), rect);
            setPaint(p, change.getAfter());
            graphics.commitEntityState(time, rect);
        }
    }

    private void setPaint(Point p, Cell cell) {
        Rectangle rect = paintRects[p.getY()][p.getX()];
        int owner = cell.getOwner();
        if (owner < 0) {
            rect.setAlpha(0);
        } else {
            rect.setFillColor(PLAYER_COLORS[owner]).setAlpha(0.75);
        }
    }

    private void createBomb(Bomb bomb) {
        Point p = bomb.getPosition();
        Group view = graphics.createGroup(
                graphics.createCircle()
                        .setRadius(tile * 3 / 10)
                        .setFillColor(0x222222)
                        .setLineColor(0xFFD23F).setLineWidth(3),
                graphics.createCircle()
                        .setRadius(Math.max(3, tile / 10))
                        .setFillColor(0xFFD23F)
                        .setX(tile / 6).setY(-tile / 6))
                .setX(centerX(p.getX())).setY(centerY(p.getY()))
                .setScale(0)
                .setZIndex(Z_BOMB);
        graphics.commitEntityState(CAPTURE_END, view);
        view.setScale(1, Curve.ELASTIC);
        tooltips.setTooltipText(view, "Paint bomb\nposition: " + p);
        bombViews.put(bomb.getId(), view);
    }

    private void updateHud(int turn) {
        int s0 = state.score(0);
        int s1 = state.score(1);
        scores[0].setText(String.valueOf(s0));
        scores[1].setText(String.valueOf(s1));
        int w0 = boardWidth * s0 / paintable;
        int w1 = boardWidth * s1 / paintable;
        if (w0 != bar0.getWidth()) {
            graphics.commitEntityState(ROBOT_PAINT_TIME, bar0);
            bar0.setWidth(w0, Curve.EASE_OUT);
        }
        if (w1 != bar1.getWidth()) {
            graphics.commitEntityState(ROBOT_PAINT_TIME, bar1);
            bar1.setWidth(w1, Curve.EASE_OUT).setX(boardX + boardWidth - w1, Curve.EASE_OUT);
        }
        percent0.setText(Math.round(100.0 * s0 / paintable) + "%");
        percent1.setText(Math.round(100.0 * s1 / paintable) + "%");
        String turnLabel = turn == 0 ? "READY" : "TURN " + turn + " / " + Rules.MAX_TURNS;
        turnText.setText(turnLabel + "  " + style.getDisplayName().toUpperCase());
    }

    // ================================================================ helpers

    private int cellX(int x) {
        return boardX + x * tile;
    }

    private int cellY(int y) {
        return boardY + y * tile;
    }

    private int centerX(int x) {
        return cellX(x) + tile / 2;
    }

    private int centerY(int y) {
        return cellY(y) + tile / 2;
    }

    /** Robot sprite, its id badge and its message, grouped so they move together. */
    private final class RobotView {

        private final Robot robot;
        private final Group group;
        private final Sprite sprite;
        private final Text message;
        private Direction facing;
        private boolean stunned;
        private boolean messageBelow;

        RobotView(Robot robot) {
            this.robot = robot;
            this.facing = robot.getFacing();
            int size = tile * 9 / 10;
            sprite = graphics.createSprite()
                    .setImage(spriteImage())
                    .setBaseWidth(size).setBaseHeight(size)
                    .setAnchor(0.5);

            int badgeRadius = Math.max(9, tile / 5);
            Group badge = graphics.createGroup(
                    graphics.createCircle()
                            .setRadius(badgeRadius)
                            .setFillColor(PLAYER_DARK_COLORS[robot.getOwner()])
                            .setLineColor(0xFFFFFF).setLineWidth(2),
                    graphics.createText(String.valueOf(robot.getId()))
                            .setFontFamily(FONT)
                            .setFontSize(badgeRadius * 3 / 2)
                            .setFontWeight(FontWeight.BOLD)
                            .setFillColor(0xFFFFFF)
                            .setAnchor(0.5))
                    .setX(tile / 2 - badgeRadius / 2).setY(-tile / 2 + badgeRadius / 2);

            message = graphics.createText("")
                    .setFontFamily(FONT)
                    .setFontSize(Math.max(16, tile * 2 / 5))
                    .setFontWeight(FontWeight.BOLD)
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(4)
                    .setTextAlign(TextAlign.CENTER)
                    .setAnchorX(0.5).setAnchorY(1)
                    .setY(-tile / 2)
                    .setMaxWidth(tile * 5);
            group = graphics.createGroup(sprite, badge, message)
                    .setX(centerX(robot.getPosition().getX()))
                    .setY(centerY(robot.getPosition().getY()))
                    .setZIndex(Z_ROBOT);
            toggles.displayOnToggleState(badge, DEBUG_TOGGLE, true);
            toggles.displayOnToggleState(message, MESSAGES_TOGGLE, true);
            refreshTooltip();
        }

        void slideTo(Point p) {
            updateFacing();
            group.setX(centerX(p.getX()), Curve.EASE_IN_AND_OUT)
                    .setY(centerY(p.getY()), Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(MOVE_END, group);
        }

        /** Shrinks on the entrance, then grows back on the exit portal. */
        void jumpTo(Point p) {
            group.setScale(0.2, Curve.EASE_IN);
            graphics.commitEntityState(MOVE_END + 0.05, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE);
            graphics.commitEntityState(MOVE_END + 0.06, group);
            group.setScale(1, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END + 0.15, group);
        }

        /** The robot tries to move but bounces against the obstacle. */
        void bump(Point from, Direction direction) {
            updateFacing();
            int x = centerX(from.getX());
            int y = centerY(from.getY());
            group.setX(x + direction.getDx() * tile / 5, Curve.EASE_OUT)
                    .setY(y + direction.getDy() * tile / 5, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END / 2, group);
            group.setX(x, Curve.EASE_IN_AND_OUT).setY(y, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(MOVE_END, group);
        }

        /** End of turn state: facing, stun, message and tooltip. */
        void refresh() {
            updateFacing();
            if (robot.isStunned() != stunned) {
                stunned = robot.isStunned();
                sprite.setTint(stunned ? STUN_TINT : 0xFFFFFF);
                graphics.commitEntityState(SHOT_TIME, sprite);
            }
            String text = robot.getAction().getMessage();
            message.setText(text == null ? "" : text);
            // on the top row there is no room above the robot
            boolean below = robot.getPosition().getY() == 0;
            if (below != messageBelow) {
                messageBelow = below;
                message.setAnchorY(below ? 0 : 1).setY(below ? tile / 2 : -tile / 2);
            }
            refreshTooltip();
        }

        private void updateFacing() {
            if (robot.getFacing() != facing) {
                facing = robot.getFacing();
                sprite.setImage(spriteImage());
                graphics.commitEntityState(0, sprite);
            }
        }

        private String spriteImage() {
            return ROBOT_SPRITES[robot.getOwner()] + "-" + facing.getSpriteSuffix() + ".png";
        }

        private void refreshTooltip() {
            tooltips.setTooltipText(sprite, "Robot " + robot.getId()
                    + "\nplayer: " + robot.getOwner()
                    + "\nposition: " + robot.getPosition()
                    + "\nstun: " + robot.getStun()
                    + "\ncooldown: " + robot.getCooldown()
                    + "\naction: " + robot.getAction().instruction());
        }
    }
}
