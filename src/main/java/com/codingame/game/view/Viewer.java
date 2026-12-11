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
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;
import com.codingame.gameengine.module.toggle.ToggleModule;
import com.codingame.gameengine.module.tooltip.TooltipModule;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the game. The viewer only reads the {@link GameState}: all the rules live in the model.
 */
public class Viewer {

    public static final int TEAM1_COLOR = 0x2BD94E;
    public static final int TEAM2_COLOR = 0xE33BE3;

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int BACKDROP_COLOR = 0x1B1F27;
    private static final int TRACK_COLOR = 0x2E3440;
    private static final int HUD_HEIGHT = 58;
    private static final int MARGIN = 10;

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
                (frame.height - HUD_HEIGHT - 2 * MARGIN) / state.getHeight());
        boardWidth = tile * state.getWidth();
        boardX = frame.x + (frame.width - boardWidth) / 2;
        boardY = frame.y + MARGIN;
        paintable = state.paintableCount();

        initBoard();
        initTeleports();
        initBoxes();
        initRobots(players);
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
            tooltips.setTooltipText(sprite, "Teleport (group " + tp.getGroupId() + ")\nposition: " + p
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
            tooltips.setTooltipText(sprite, "Box\nposition: " + p);
        }
    }

    private void initRobots(List<Player> players) {
        for (Robot robot : state.getRobots()) {
            RobotView view = new RobotView(robot, robotSprite(robot.getPlayerIndex()),
                    players.get(robot.getPlayerIndex()).getNicknameToken());
            robotViews.put(robot, view);
        }
    }

    /** Small coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(Z_DEBUG);
        int fontSize = Math.max(12, tile / 4);
        for (int x = 0; x < state.getWidth(); x++) {
            debug.add(debugLabel(String.valueOf(x), cellX(x) + 2, boardY + 1, fontSize));
        }
        for (int y = 1; y < state.getHeight(); y++) {
            debug.add(debugLabel(String.valueOf(y), boardX + 2, cellY(y) + 1, fontSize));
        }
        toggles.displayOnToggleState(debug, DEBUG_TOGGLE, true);
    }

    private Text debugLabel(String text, int x, int y, int fontSize) {
        return graphics.createText(text)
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
            int teamColor = player.getTeamId() == 1 ? TEAM1_COLOR : TEAM2_COLOR;
            graphics.createRectangle()
                    .setX(slot.avatar.x).setY(slot.avatar.y)
                    .setWidth(slot.avatar.width).setHeight(slot.avatar.height)
                    .setFillColor(0x737373).setLineColor(teamColor).setLineWidth(4);
            graphics.createSprite()
                    .setImage(player.getAvatarToken())
                    .setX(slot.avatar.x).setY(slot.avatar.y)
                    .setBaseWidth(slot.avatar.width).setBaseHeight(slot.avatar.height);
            graphics.createBitmapText()
                    .setText(player.getNicknameToken())
                    .setFont("Minecraft")
                    .setFontSize(20)
                    .setTint(teamColor)
                    .setAnchorY(0.5)
                    .setX(slot.name.x + 8).setY(slot.name.centerY())
                    .setMaxWidth(slot.name.width - 16);
            // little robot icon next to the avatar so players know which robots are theirs
            int icon = slot.avatar.height / 3;
            graphics.createSprite()
                    .setImage(robotSprite(i) + "-r.png")
                    .setBaseWidth(icon).setBaseHeight(icon)
                    .setAnchor(0.5)
                    .setX(slot.avatar.x + slot.avatar.width).setY(slot.avatar.y + slot.avatar.height);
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
        int height = layout.frame.y + layout.frame.height - MARGIN - y;
        graphics.createRoundedRectangle()
                .setX(boardX).setY(y).setWidth(boardWidth).setHeight(height)
                .setRadius(height / 2).setFillColor(TRACK_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar1 = graphics.createRectangle()
                .setX(boardX).setY(y).setWidth(0).setHeight(height)
                .setFillColor(TEAM1_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        bar2 = graphics.createRectangle()
                .setX(boardX + boardWidth).setY(y).setWidth(0).setHeight(height)
                .setFillColor(TEAM2_COLOR).setLineWidth(0).setZIndex(Z_HUD);
        int fontSize = height * 6 / 10;
        percent1 = hudText(boardX + height / 2, y + height / 2, 0, fontSize);
        percent2 = hudText(boardX + boardWidth - height / 2, y + height / 2, 1, fontSize);
        turnText = hudText(boardX + boardWidth / 2, y + height / 2, 0.5, fontSize);
    }

    private Text hudText(int x, int y, double anchorX, int fontSize) {
        return graphics.createText("")
                .setFontSize(fontSize)
                .setFontWeight(FontWeight.BOLD)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(4)
                .setAnchorX(anchorX).setAnchorY(0.5)
                .setX(x).setY(y)
                .setZIndex(Z_HUD + 1);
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
            tooltips.setTooltipText(entry.getValue(), "Box\nposition: " + entry.getKey().getPosition());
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
                boxSprites.get(outcome.getBox())
                        .setX(centerX(boxTo.getX()), Curve.EASE_IN_AND_OUT)
                        .setY(centerY(boxTo.getY()), Curve.EASE_IN_AND_OUT);
                break;
            case TELEPORTED:
                view.teleportTo(outcome.getTo());
                break;
            case BLOCKED:
                view.bump(outcome.getDirection());
                break;
            case IDLE:
            default:
                break;
        }
    }

    /** The previous colour stays until the robot arrives, then the new paint splashes in. */
    private void animatePaint(Point p) {
        Sprite sprite = paintSprites[p.getY()][p.getX()];
        graphics.commitEntityState(0.45, sprite);
        sprite.setImage(paintImage(state.getCell(p))).setAlpha(1).setScale(0.25);
        graphics.commitEntityState(0.5, sprite);
        sprite.setScale(1, Curve.ELASTIC);
    }

    private void updateHud(int turn) {
        int s1 = state.score(1);
        int s2 = state.score(2);
        score1.setText(String.valueOf(s1));
        score2.setText(String.valueOf(s2));
        int w1 = boardWidth * s1 / paintable;
        int w2 = boardWidth * s2 / paintable;
        bar1.setWidth(w1, Curve.EASE_OUT);
        bar2.setWidth(w2, Curve.EASE_OUT).setX(boardX + boardWidth - w2, Curve.EASE_OUT);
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

    /** Robot sprite, its id badge and its speech bubble, grouped so they move together. */
    private final class RobotView {

        private final Robot robot;
        private final String spriteBase;
        private final String ownerName;
        private final Group group;
        private final Sprite sprite;
        private final Text message;
        private Direction facing;
        private boolean active = true;

        RobotView(Robot robot, String spriteBase, String ownerName) {
            this.robot = robot;
            this.spriteBase = spriteBase;
            this.ownerName = ownerName;
            this.facing = robot.getFacing();
            int size = tile * 9 / 10;
            sprite = graphics.createSprite()
                    .setImage(spriteImage())
                    .setBaseWidth(size).setBaseHeight(size)
                    .setAnchor(0.5);
            Text badge = graphics.createText(String.valueOf(robot.getId()))
                    .setFontSize(Math.max(14, tile * 2 / 5))
                    .setFontWeight(FontWeight.BOLD)
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(robot.getTeam() == 1 ? 0x0B5F1F : 0x5F0B5F)
                    .setStrokeThickness(4)
                    .setAnchor(0.5)
                    .setX(tile * 3 / 10).setY(-tile * 3 / 10);
            message = graphics.createText("")
                    .setFontSize(Math.max(16, tile * 2 / 5))
                    .setFontWeight(FontWeight.BOLD)
                    .setFillColor(0xFFFFFF)
                    .setStrokeColor(0x000000)
                    .setStrokeThickness(4)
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
        }

        /** Fade out, jump, fade in. */
        void teleportTo(Point p) {
            updateFacing();
            graphics.commitEntityState(0, group);
            group.setAlpha(0).setScale(0.2);
            graphics.commitEntityState(0.4, group);
            group.setX(centerX(p.getX()), Curve.IMMEDIATE).setY(centerY(p.getY()), Curve.IMMEDIATE);
            graphics.commitEntityState(0.5, group);
            group.setAlpha(1, Curve.EASE_OUT).setScale(1, Curve.EASE_OUT);
        }

        /** The robot tries to move but bounces against the obstacle. */
        void bump(Direction direction) {
            updateFacing();
            if (direction == null) {
                return;
            }
            int x = centerX(robot.getPosition().getX());
            int y = centerY(robot.getPosition().getY());
            graphics.commitEntityState(0, group);
            group.setX(x + direction.getDx() * tile / 5, Curve.EASE_OUT)
                    .setY(y + direction.getDy() * tile / 5, Curve.EASE_OUT);
            graphics.commitEntityState(0.3, group);
            group.setX(x, Curve.EASE_IN_AND_OUT).setY(y, Curve.EASE_IN_AND_OUT);
        }

        void refresh(boolean playerActive) {
            updateFacing();
            String text = playerActive && robot.getAction().getMessage() != null
                    ? robot.getAction().getMessage() : "";
            message.setText(text);
            if (active && !playerActive) {
                // robots of eliminated players are greyed out
                sprite.setAlpha(0.35);
                active = false;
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
            return spriteBase + "-" + facing.getSpriteSuffix() + ".png";
        }

        private void refreshTooltip() {
            tooltips.setTooltipText(sprite, "Robot " + robot.getId() + " (" + ownerName + ")"
                    + "\nteam: " + robot.getTeam()
                    + "\nposition: " + robot.getPosition()
                    + "\ninitiative: " + robot.getInitiative()
                    + "\naction: " + robot.getAction().instruction());
        }
    }
}
