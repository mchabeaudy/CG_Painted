package com.codingame.game.view;

import com.codingame.game.League;
import com.codingame.game.Player;
import com.codingame.game.model.Box;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Outcome;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Teleport;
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
import java.util.Set;

/**
 * Draws the game. The viewer only reads the {@link GameState}: all the rules live in the model.
 *
 * <p>Timeline of a turn (fractions of the frame): robots and boxes move during
 * [0, {@link #MOVE_END}], then the squares painted this turn splash in until the end of the frame
 * while the territory bar and the scores catch up.
 */
public class Viewer {

    public static final int TEAM1_COLOR = 0x2BD94E;
    public static final int TEAM2_COLOR = 0xE33BE3;
    private static final int TEAM1_DARK = 0x0B4F1A;
    private static final int TEAM2_DARK = 0x4F0B4F;

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    /** Font of the canvas texts. Lato is the CodinGame font, the others are fallbacks. */
    private static final String FONT = "Lato, Arial, Helvetica, sans-serif";

    private static final int BACKDROP_COLOR = 0x1B1F27;
    private static final int TRACK_COLOR = 0x2E3440;
    private static final int HUD_HEIGHT = 50;
    private static final int MARGIN = 10;

    /** Robots reach their destination at this point of the frame, the paint splashes afterwards. */
    private static final double MOVE_END = 0.6;

    private static final int Z_BOARD = 1;
    private static final int Z_PAINT = 2;
    private static final int Z_TELEPORT = 3;
    private static final int Z_BOX = 4;
    private static final int Z_ROBOT = 5;
    private static final int Z_DEBUG = 6;
    private static final int Z_HUD = 7;

    private final GraphicEntityModule graphics;
    private final TooltipModule tooltips;
    private final ToggleModule toggles;
    private final League league;
    private final GameState state;
    private final Layout layout;
    private final int maxTurns;

    private int tile;
    private int boardX;
    private int boardY;
    private int boardWidth;

    private Sprite[][] paintSprites;
    private final Map<Robot, RobotView> robotViews = new HashMap<>();
    private final Map<Box, Sprite> boxSprites = new HashMap<>();
    private final Map<Teleport, Sprite> teleportSprites = new HashMap<>();
    /** Entities of each player drawn in the side panels, greyed out when the player is eliminated. */
    private final List<List<Entity<?>>> playerEntities = new ArrayList<>();
    private final boolean[] eliminated = new boolean[4];

    private BitmapText score1;
    private BitmapText score2;
    private Rectangle bar1;
    private Rectangle bar2;
    private Text percent1;
    private Text percent2;
    private Text turnText;
    private int paintable;

    public Viewer(GraphicEntityModule graphics, TooltipModule tooltips, ToggleModule toggles, League league,
            GameState state, int maxTurns) {
        this.graphics = graphics;
        this.tooltips = tooltips;
        this.toggles = toggles;
        this.league = league;
        this.state = state;
        this.layout = Layout.forLeague(league.getLevel());
        this.maxTurns = maxTurns;
    }

    // =================================================================== init

    public void init(List<Player> players) {
        graphics.createSprite().setImage(layout.background)
                .setBaseWidth(graphics.getWorld().getWidth())
                .setBaseHeight(graphics.getWorld().getHeight());

        Layout.Rect frame = layout.frame;
        graphics.createRectangle()
                .setX(frame.x).setY(frame.y).setWidth(frame.width).setHeight(frame.height)
                .setFillColor(BACKDROP_COLOR).setLineWidth(0);

        tile = Math.min((frame.width - 2 * MARGIN) / state.getWidth(),
                (frame.height - HUD_HEIGHT - 3 * MARGIN) / state.getHeight());
        boardWidth = tile * state.getWidth();
        int blockHeight = tile * state.getHeight() + MARGIN + HUD_HEIGHT;
        boardX = frame.x + (frame.width - boardWidth) / 2;
        boardY = frame.y + (frame.height - blockHeight) / 2;
        paintable = state.paintableCount();

        initBoard();
        initTeleports();
        initBoxes();
        initRobots();
        initDebugOverlay();
        initPlayers(players);
        initHud();
        updateHud(0);
    }

    private void initBoard() {
        BufferedGroup ground = graphics.createBufferedGroup().setZIndex(Z_BOARD);
        paintSprites = new Sprite[state.getHeight()][state.getWidth()];
        for (int y = 0; y < state.getHeight(); y++) {
            for (int x = 0; x < state.getWidth(); x++) {
                Cell cell = state.getCell(Point.of(x, y));
                ground.add(graphics.createSprite()
                        .setImage(cell == Cell.WALL ? "wall.png" : "ground-tile.png")
                        .setBaseWidth(tile).setBaseHeight(tile)
                        .setX(x * tile).setY(y * tile));
                if (cell.isPaintable()) {
                    Sprite paint = graphics.createSprite()
                            .setImage(paintImage(cell == Cell.NEUTRAL ? Cell.TEAM1 : cell))
                            .setBaseWidth(tile).setBaseHeight(tile)
                            .setAnchor(0.5)
                            .setX(centerX(x)).setY(centerY(y))
                            .setAlpha(cell == Cell.NEUTRAL ? 0 : 1)
                            .setZIndex(Z_PAINT);
                    paintSprites[y][x] = paint;
                }
            }
        }
        ground.setX(boardX).setY(boardY);
    }

    private void initTeleports() {
        for (Teleport tp : state.getTeleports()) {
            Point p = tp.getPosition();
            Point other = tp.getPaired().getPosition();
            Sprite sprite = graphics.createSprite()
                    .setImage(tp.getGroupId() == 1 ? "tp-01.png" : "tp-02.png")
                    .setBaseWidth(tile).setBaseHeight(tile)
                    .setAnchor(0.5)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(Z_TELEPORT);
            tooltips.setTooltipText(sprite, "Teleport " + tp.getGroupId() + "\nposition: " + p
                    + "\nleads to: " + other);
            teleportSprites.put(tp, sprite);
        }
    }

    private void initBoxes() {
        for (Box box : state.getBoxes()) {
            Point p = box.getPosition();
            Sprite sprite = graphics.createSprite()
                    .setImage("box.png")
                    .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                    .setAnchor(0.5)
                    .setX(centerX(p.getX())).setY(centerY(p.getY()))
                    .setZIndex(Z_BOX);
            boxSprites.put(box, sprite);
            tooltips.setTooltipText(sprite, boxTooltip(box));
        }
    }

    private void initRobots() {
        for (Robot robot : state.getRobots()) {
            robotViews.put(robot, new RobotView(robot, robotSprite(robot.getPlayerIndex())));
        }
    }

    /** Coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(Z_DEBUG);
        int fontSize = Math.max(14, tile * 3 / 10);
        for (int x = 0; x < state.getWidth(); x++) {
            debug.add(debugLabel(String.valueOf(x), cellX(x) + 3, boardY + 1, fontSize));
        }
        for (int y = 1; y < state.getHeight(); y++) {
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

    private void initPlayers(List<Player> players) {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            Layout.PlayerSlot slot = layout.players.get(i);
            boolean left = slot.avatar.centerX() < graphics.getWorld().getWidth() / 2;
            int teamColor = player.getTeamId() == 1 ? TEAM1_COLOR : TEAM2_COLOR;
            List<Entity<?>> entities = new ArrayList<>();

            entities.add(graphics.createRectangle()
                    .setX(slot.avatar.x).setY(slot.avatar.y)
                    .setWidth(slot.avatar.width).setHeight(slot.avatar.height)
                    .setFillColor(0x3B4252).setLineColor(teamColor).setLineWidth(4));
            entities.add(graphics.createSprite()
                    .setImage(player.getAvatarToken())
                    .setX(slot.avatar.x + 2).setY(slot.avatar.y + 2)
                    .setBaseWidth(slot.avatar.width - 4).setBaseHeight(slot.avatar.height - 4));

            int nameSize = Math.min(36, slot.name.height * 11 / 20);
            entities.add(graphics.createText(player.getNicknameToken())
                    .setFontFamily(FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(nameSize)
                    .setFillColor(teamColor)
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(4)
                    .setAnchor(0.5)
                    .setX(slot.name.centerX()).setY(slot.name.centerY())
                    .setMaxWidth(slot.name.width - 20));

            // the robots of the player, facing the board, between the avatar and the board
            // (the silver frame of the artwork is about 8 pixels wide around the avatar)
            int gapStart = left ? slot.avatar.x + slot.avatar.width + 8 : slot.name.x;
            int gapEnd = left ? slot.name.x + slot.name.width : slot.avatar.x - 8;
            int icon = Math.min(gapEnd - gapStart - 4, slot.avatar.height / 2);
            entities.add(graphics.createSprite()
                    .setImage(robotSprite(i) + (left ? "-r.png" : "-l.png"))
                    .setBaseWidth(icon).setBaseHeight(icon)
                    .setAnchor(0.5)
                    .setX((gapStart + gapEnd) / 2).setY(slot.avatar.centerY()));
            playerEntities.add(entities);
        }
        score1 = scoreText(layout.team1Score, TEAM1_COLOR);
        score2 = scoreText(layout.team2Score, TEAM2_COLOR);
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

    /** Territory bar and turn counter under the board. */
    private void initHud() {
        int y = boardY + tile * state.getHeight() + MARGIN;
        int height = HUD_HEIGHT;
        int middle = y + height / 2;
        graphics.createRectangle()
                .setX(boardX).setY(y).setWidth(boardWidth).setHeight(height)
                .setFillColor(TRACK_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar1 = graphics.createRectangle()
                .setX(boardX).setY(y).setWidth(0).setHeight(height)
                .setFillColor(TEAM1_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar2 = graphics.createRectangle()
                .setX(boardX + boardWidth).setY(y).setWidth(0).setHeight(height)
                .setFillColor(TEAM2_COLOR).setLineWidth(0).setZIndex(Z_HUD);

        int pillWidth = height * 5;
        graphics.createRoundedRectangle()
                .setX(boardX + (boardWidth - pillWidth) / 2).setY(y + 4)
                .setWidth(pillWidth).setHeight(height - 8).setRadius((height - 8) / 2)
                .setFillColor(0x11151C)
                .setLineColor(0x8F9BB3).setLineWidth(2).setZIndex(Z_HUD);

        int fontSize = height * 11 / 20;
        percent1 = hudText(boardX + 14, middle, 0, fontSize);
        percent2 = hudText(boardX + boardWidth - 14, middle, 1, fontSize);
        turnText = hudText(boardX + boardWidth / 2, middle, 0.5, fontSize * 9 / 10);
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

    /**
     * Animates one turn.
     *
     * @param outcomes      result of each resolved action, in resolution order
     * @param painted       squares whose colour changed this turn
     * @param activePlayers indexes of the players still in the game
     */
    public void update(int turn, List<Outcome> outcomes, List<Point> painted, Set<Integer> activePlayers) {
        for (Outcome outcome : outcomes) {
            animate(outcome);
        }
        for (Point p : painted) {
            animatePaint(p);
        }
        for (Robot robot : state.getRobots()) {
            robotViews.get(robot).refresh(activePlayers.contains(robot.getPlayerIndex()));
        }
        for (Map.Entry<Box, Sprite> entry : boxSprites.entrySet()) {
            tooltips.setTooltipText(entry.getValue(), boxTooltip(entry.getKey()));
        }
        for (int i = 0; i < playerEntities.size(); i++) {
            if (!eliminated[i] && !activePlayers.contains(i)) {
                eliminated[i] = true;
                for (Entity<?> entity : playerEntities.get(i)) {
                    entity.setAlpha(0.3);
                }
            }
        }
        // portals slowly spin
        for (Sprite sprite : teleportSprites.values()) {
            sprite.setRotation(turn * Math.PI / 6);
        }
        updateHud(turn);
    }

    private void animate(Outcome outcome) {
        RobotView view = robotViews.get(outcome.getRobot());
        switch (outcome.getType()) {
            case MOVED:
                view.slideTo(outcome.getTo());
                break;
            case PUSHED:
            case PULLED:
                view.slideTo(outcome.getTo());
                Point boxTo = outcome.getBox().getPosition();
                Sprite box = boxSprites.get(outcome.getBox());
                box.setX(centerX(boxTo.getX()), Curve.EASE_IN_AND_OUT)
                        .setY(centerY(boxTo.getY()), Curve.EASE_IN_AND_OUT);
                graphics.commitEntityState(MOVE_END, box);
                break;
            case TELEPORTED:
                flashTeleport(outcome.getFrom());
                flashTeleport(outcome.getTo());
                view.teleportTo(outcome.getTo());
                break;
            case BLOCKED:
                view.bump(outcome.getDirection());
                break;
            case IDLE:
            default:
                view.updateFacing();
                break;
        }
    }

    private void flashTeleport(Point p) {
        for (Map.Entry<Teleport, Sprite> entry : teleportSprites.entrySet()) {
            if (entry.getKey().getPosition().equals(p)) {
                Sprite sprite = entry.getValue();
                sprite.setScale(1.3, Curve.EASE_OUT);
                graphics.commitEntityState(MOVE_END / 2, sprite);
                sprite.setScale(1, Curve.EASE_IN);
                graphics.commitEntityState(MOVE_END, sprite);
            }
        }
    }

    /** The previous colour stays until the robot arrives, then the new paint splashes in. */
    private void animatePaint(Point p) {
        Sprite sprite = paintSprites[p.getY()][p.getX()];
        graphics.commitEntityState(MOVE_END - 0.05, sprite);
        sprite.setImage(paintImage(state.getCell(p))).setAlpha(1).setScale(0.3);
        graphics.commitEntityState(MOVE_END, sprite);
        sprite.setScale(1, Curve.ELASTIC);
    }

    private void updateHud(int turn) {
        int s1 = state.score(1);
        int s2 = state.score(2);
        score1.setText(String.valueOf(s1));
        score2.setText(String.valueOf(s2));
        int w1 = boardWidth * s1 / paintable;
        int w2 = boardWidth * s2 / paintable;
        // the bars grow while the new paint splashes in
        if (w1 != bar1.getWidth()) {
            graphics.commitEntityState(MOVE_END, bar1);
            bar1.setWidth(w1, Curve.EASE_OUT);
        }
        if (w2 != bar2.getWidth()) {
            graphics.commitEntityState(MOVE_END, bar2);
            bar2.setWidth(w2, Curve.EASE_OUT).setX(boardX + boardWidth - w2, Curve.EASE_OUT);
        }
        percent1.setText(Math.round(100.0 * s1 / paintable) + "%");
        percent2.setText(Math.round(100.0 * s2 / paintable) + "%");
        turnText.setText(turn == 0 ? "READY" : "TURN " + turn + " / " + maxTurns);
    }

    // ================================================================ helpers

    private String robotSprite(int playerIndex) {
        if (league.getPlayerCount() == 4) {
            return new String[]{"robot-01", "robot-02", "robot-08", "robot-09"}[playerIndex];
        }
        return playerIndex == 0 ? "robot-01" : "robot-08";
    }

    private static String paintImage(Cell cell) {
        return cell == Cell.TEAM2 ? "magenta-tile.jpg" : "green-tile.png";
    }

    private static String boxTooltip(Box box) {
        return "Box\nposition: " + box.getPosition();
    }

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
        private final String spriteBase;
        private final Group group;
        private final Sprite sprite;
        private final Text message;
        private Direction facing;
        private boolean active = true;
        private boolean messageBelow;

        RobotView(Robot robot, String spriteBase) {
            this.robot = robot;
            this.spriteBase = spriteBase;
            this.facing = robot.getFacing();
            int size = tile * 9 / 10;
            boolean team1 = robot.getTeam() == 1;
            sprite = graphics.createSprite()
                    .setImage(spriteImage())
                    .setBaseWidth(size).setBaseHeight(size)
                    .setAnchor(0.5);

            int badgeRadius = Math.max(9, tile / 5);
            Group badge = graphics.createGroup(
                    graphics.createCircle()
                            .setRadius(badgeRadius)
                            .setFillColor(team1 ? TEAM1_DARK : TEAM2_DARK)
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

        /** Shrinks and fades out, jumps, then grows back on the other portal. */
        void teleportTo(Point p) {
            updateFacing();
            group.setAlpha(0, Curve.EASE_IN).setScale(0.2, Curve.EASE_IN);
            graphics.commitEntityState(MOVE_END / 2, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE);
            graphics.commitEntityState(MOVE_END / 2 + 0.01, group);
            group.setAlpha(1, Curve.EASE_OUT).setScale(1, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END, group);
        }

        /** The robot tries to move but bounces against the obstacle. */
        void bump(Direction direction) {
            updateFacing();
            if (direction == null) {
                return;
            }
            int x = centerX(robot.getPosition().getX());
            int y = centerY(robot.getPosition().getY());
            group.setX(x + direction.getDx() * tile / 5, Curve.EASE_OUT)
                    .setY(y + direction.getDy() * tile / 5, Curve.EASE_OUT);
            graphics.commitEntityState(MOVE_END / 2, group);
            group.setX(x, Curve.EASE_IN_AND_OUT).setY(y, Curve.EASE_IN_AND_OUT);
            graphics.commitEntityState(MOVE_END, group);
        }

        void refresh(boolean playerActive) {
            updateFacing();
            String text = playerActive && robot.getAction() != null && robot.getAction().getMessage() != null
                    ? robot.getAction().getMessage() : "";
            message.setText(text);
            // on the top row there is no room above the robot
            boolean below = robot.getPosition().getY() == 0;
            if (below != messageBelow) {
                messageBelow = below;
                message.setAnchorY(below ? 0 : 1).setY(below ? tile / 2 : -tile / 2);
            }
            if (active && !playerActive) {
                // robots of eliminated players are greyed out
                sprite.setAlpha(0.35);
                active = false;
            }
            refreshTooltip();
        }

        void updateFacing() {
            if (robot.getFacing() != facing) {
                facing = robot.getFacing();
                sprite.setImage(spriteImage());
                graphics.commitEntityState(0, sprite);
            }
        }

        private String spriteImage() {
            return spriteBase + "-" + facing.getSpriteSuffix() + ".png";
        }

        private void refreshTooltip() {
            StringBuilder text = new StringBuilder()
                    .append("Robot ").append(robot.getId())
                    .append("\nplayer: ").append(robot.getPlayerIndex())
                    .append(" (team ").append(robot.getTeam()).append(')')
                    .append("\nposition: ").append(robot.getPosition())
                    .append("\ninitiative: ").append(robot.getInitiative());
            if (robot.getAction() != null) {
                text.append("\naction: ").append(robot.getAction().instruction());
            }
            tooltips.setTooltipText(sprite, text.toString());
        }
    }
}
