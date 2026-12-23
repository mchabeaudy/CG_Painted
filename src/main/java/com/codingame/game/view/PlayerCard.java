package com.codingame.game.view;

import com.codingame.game.Player;
import com.codingame.game.model.Direction;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.RoundedRectangle;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;
import java.util.ArrayList;
import java.util.List;

/**
 * Card of a player in the side panel of its team: avatar, role and nickname, then a frame per robot with
 * its id, its cooldown bars and a STUN label. Every property is only sent when its value changes.
 */
final class PlayerCard {

    private static final int PADDING = 12;
    private static final int STRIP_HEIGHT = 10;
    private static final int AVATAR_SIZE = 84;
    /** Distance from the top of the card to the first robot frame. */
    private static final int HEADER_HEIGHT = 158;
    private static final int FRAME_GAP = 10;
    private static final int MAX_BAR_HEIGHT = 30;
    private static final int BAR_GAP = 7;
    /** Moment when a stun appears or disappears in the card: the end of the turn. */
    private static final double STUN_TIME = 0.85;

    /** A robot frame. */
    private static final class RobotFrame {
        private final Robot robot;
        private final List<Rectangle> fills = new ArrayList<>();
        private final int[] shownWidths = {-1, -1, -1};
        private int barWidth;
        private Group stunLabel;
        private Text stunText;
        private int shownStun;

        RobotFrame(Robot robot) {
            this.robot = robot;
        }
    }

    private final GraphicEntityModule graphics;
    private final Layout.Rect card;
    private final int player;
    private final boolean left;
    private final boolean painter;
    private final boolean allActions;
    private final List<Entity<?>> entities = new ArrayList<>();
    private final List<RobotFrame> frames = new ArrayList<>();
    private Text bug;
    private boolean crashed;

    /**
     * @param robots the robots of this player
     * @param allActions the league has bombs, swaps and the dash of the painters
     */
    PlayerCard(GraphicEntityModule graphics, Layout.Rect card, Player player, List<Robot> robots, boolean allActions) {
        this.graphics = graphics;
        this.card = card;
        this.player = player.getIndex();
        this.left = Rules.team(this.player) == 0;
        this.painter = robots.get(0).isPainter();
        this.allActions = allActions;
        createHeader(player);
        int top = card.y + HEADER_HEIGHT;
        int height = (card.y + card.height - PADDING - top - FRAME_GAP * (robots.size() - 1)) / robots.size();
        for (int i = 0; i < robots.size(); i++) {
            createFrame(robots.get(i), new Layout.Rect(card.x + PADDING, top + i * (height + FRAME_GAP),
                    card.width - 2 * PADDING, height), robots.size() > 1);
        }
        createBug();
    }

    // ------------------------------------------------------------------ construction

    private <T extends Entity<?>> T add(T entity) {
        entities.add(entity);
        return entity;
    }

    private Text text(String content, int size, int color, int x, int y) {
        return graphics.createText(content)
                .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(size)
                .setFillColor(color).setTextAlign(TextAlign.CENTER)
                .setAnchor(0.5).setX(x).setY(y);
    }

    private int avatarX() {
        return left ? card.x + PADDING + 4 : card.x + card.width - PADDING - 4 - AVATAR_SIZE;
    }

    private int avatarY() {
        return card.y + STRIP_HEIGHT + 14;
    }

    private void createHeader(Player owner) {
        int color = Palette.PLAYER[player];
        add(graphics.createRoundedRectangle()
                .setX(card.x).setY(card.y).setWidth(card.width).setHeight(card.height).setRadius(12)
                .setFillColor(Palette.CARD).setAlpha(0.95)
                .setLineColor(Palette.CARD_LINE).setLineWidth(2));
        // strip in the colour of the player
        add(graphics.createRoundedRectangle()
                .setX(card.x).setY(card.y).setWidth(card.width).setHeight(STRIP_HEIGHT).setRadius(5)
                .setFillColor(color).setLineWidth(0));

        add(graphics.createRectangle()
                .setX(avatarX() - 3).setY(avatarY() - 3).setWidth(AVATAR_SIZE + 6).setHeight(AVATAR_SIZE + 6)
                .setFillColor(color).setLineWidth(0));
        add(graphics.createSprite().setImage(owner.getAvatarToken())
                .setX(avatarX()).setY(avatarY())
                .setBaseWidth(AVATAR_SIZE).setBaseHeight(AVATAR_SIZE));

        int free = card.width - 2 * PADDING - AVATAR_SIZE - 8;
        int roleX = left ? avatarX() + AVATAR_SIZE + free / 2 + 4 : avatarX() - free / 2 - 4;
        add(graphics.createSprite().setImage(painter ? "brush.png" : "fist.png")
                .setBaseWidth(42).setBaseHeight(42)
                .setAnchor(0.5).setTint(color)
                .setX(roleX).setY(avatarY() + 28));
        add(text(painter ? "PAINTER" : "ATTACKER", 19, Palette.PLAYER_LIGHT[player], roleX, avatarY() + 68));
        add(text(owner.getNicknameToken(), 26, 0xFFFFFF, card.centerX(), avatarY() + AVATAR_SIZE + 26))
                .setMaxWidth(card.width - 2 * PADDING);
    }

    /** Robot on the left and bars on its right; the robot of a player with a single one is larger, above its bars. */
    private void createFrame(Robot robot, Layout.Rect rect, boolean severalRobots) {
        RobotFrame frame = new RobotFrame(robot);
        frames.add(frame);
        add(graphics.createRoundedRectangle()
                .setX(rect.x).setY(rect.y).setWidth(rect.width).setHeight(rect.height).setRadius(8)
                .setFillColor(Palette.PLAYER_DARK[player]).setAlpha(0.75).setLineWidth(0));

        int count = barCount();
        int size = severalRobots ? 66 : 108;
        int robotX = severalRobots ? rect.x + 48 : rect.centerX();
        int robotY = severalRobots ? rect.centerY() : rect.y + size * 68 / 100;
        createRobot(robotX, robotY, size);
        if (severalRobots) {
            createIdBadge(robot, robotX + size * 42 / 100, robotY - size * 42 / 100);
        }

        int areaX = severalRobots ? rect.x + 100 : rect.x + 10;
        int areaY = severalRobots ? rect.y : robotY + size * 60 / 100;
        frame.barWidth = rect.x + rect.width - 10 - areaX;
        int areaHeight = rect.y + rect.height - areaY;
        if (count == 0) {
            add(text(painter && severalRobots ? "PAINTS\nAS IT WALKS" : "PAINTS AS IT WALKS\nNO PAINT WHEN STUNNED",
                    15, Palette.PLAYER_LIGHT[player], areaX + frame.barWidth / 2, areaY + areaHeight / 2));
        }
        int barHeight = count == 0 ? 0 : Math.min(MAX_BAR_HEIGHT, (areaHeight - 16 - BAR_GAP * (count - 1)) / count);
        int barY = areaY + (areaHeight - count * barHeight - BAR_GAP * (count - 1)) / 2;
        for (int k = 0; k < count; k++) {
            createBar(frame, k, areaX, barY + k * (barHeight + BAR_GAP), barHeight);
        }
        createStunLabel(frame, robotX, robotY + size * 36 / 100, severalRobots ? 16 : 22);
    }

    /** Dash, bomb, swap for an attacker; a painter only has the dash, from the league with the other actions. */
    private int barCount() {
        if (painter) {
            return allActions ? 1 : 0;
        }
        return allActions ? 3 : 1;
    }

    /** The robot on the base of its role, facing the board, as on the board. */
    private void createRobot(int x, int y, int size) {
        int color = Palette.PLAYER[player];
        if (!painter) {
            add(spikes(size * 128 / 100).setX(x).setY(y));
            add(spikes(size * 114 / 100).setTint(color).setX(x).setY(y));
        }
        add(graphics.createCircle().setRadius(size * 44 / 100)
                .setFillColor(Palette.PLAYER_DARK[player])
                .setLineColor(painter ? 0xFFFFFF : color).setLineWidth(size / 9)
                .setX(x).setY(y));
        if (painter) {
            add(graphics.createCircle().setRadius(size * 43 / 100)
                    .setFillAlpha(0).setLineColor(color).setLineWidth(size / 11)
                    .setX(x).setY(y));
        }
        add(graphics.createSprite()
                .setImage(RobotView.robotSprite(painter, left ? Direction.RIGHT : Direction.LEFT))
                .setBaseWidth(size).setBaseHeight(size)
                .setAnchor(0.5).setTint(Palette.ROBOT[player])
                .setX(x).setY(y));
    }

    private Sprite spikes(int size) {
        return graphics.createSprite().setImage("spikes.png").setBaseWidth(size).setBaseHeight(size).setAnchor(0.5);
    }

    private void createIdBadge(Robot robot, int x, int y) {
        add(graphics.createCircle().setRadius(12)
                .setFillColor(Palette.PLAYER_DARK[player]).setLineColor(0xFFFFFF).setLineWidth(2)
                .setX(x).setY(y));
        add(text(String.valueOf(robot.getId()), 16, 0xFFFFFF, x, y));
    }

    /** A bar with the name of its action; it fills up until the action is ready. */
    private void createBar(RobotFrame frame, int action, int x, int y, int height) {
        add(graphics.createRectangle()
                .setX(x - 1).setY(y - 1).setWidth(frame.barWidth + 2).setHeight(height + 2)
                .setFillColor(Palette.OUTLINE).setLineColor(Palette.CARD_LINE).setLineWidth(1));
        frame.fills.add(add(graphics.createRectangle()
                .setX(x).setY(y).setWidth(frame.barWidth).setHeight(height)
                .setFillColor(Palette.COOLDOWN[action]).setLineWidth(0)));
        add(text(Palette.COOLDOWN_NAMES[action], 16, 0xFFFFFF, x + frame.barWidth / 2, y + height / 2)
                .setStrokeColor(Palette.OUTLINE).setStrokeThickness(4));
    }

    private void createStunLabel(RobotFrame frame, int x, int y, int fontSize) {
        int width = fontSize * 5;
        int height = fontSize * 3 / 2;
        // the pill is created before the text: the entities of a group are drawn in their creation order
        RoundedRectangle pill = graphics.createRoundedRectangle()
                .setWidth(width).setHeight(height).setRadius(height / 2)
                .setX(-width / 2).setY(-height / 2)
                .setFillColor(Palette.OUTLINE).setLineColor(Palette.STAR_YELLOW).setLineWidth(2);
        frame.stunText = text("STUN", fontSize, Palette.STAR_YELLOW, 0, 0);
        frame.stunLabel = add(graphics.createGroup(pill, frame.stunText).setX(x).setY(y).setAlpha(0));
    }

    private void createBug() {
        bug = text("BUG", 64, Palette.BUG_RED, avatarX() + AVATAR_SIZE / 2, avatarY() + AVATAR_SIZE / 2)
                .setStrokeColor(0xFFFFFF).setStrokeThickness(6)
                .setRotation(-0.25)
                .setAlpha(0);
    }

    // ------------------------------------------------------------------ updates

    /** Cooldowns and stuns of the end of the turn. */
    void update() {
        if (!crashed) {
            frames.forEach(this::updateBars);
            frames.forEach(this::updateStun);
        }
    }

    private void updateBars(RobotFrame frame) {
        Robot robot = frame.robot;
        double[] times = {Timeline.DASH_END, Timeline.BOMB_START + 0.12, Timeline.SWAP_END};
        int[] durations = {Rules.dashCooldown(robot.getRole()), Rules.BOMB_COOLDOWN, Rules.SWAP_COOLDOWN};
        int[] cooldowns = {robot.getDashCooldown(), robot.getBombCooldown(), robot.getSwapCooldown()};
        for (int k = 0; k < frame.fills.size(); k++) {
            int width = frame.barWidth * (durations[k] - cooldowns[k]) / durations[k];
            if (width != frame.shownWidths[k]) {
                frame.shownWidths[k] = width;
                Rectangle fill = frame.fills.get(k);
                fill.setWidth(width, Curve.EASE_OUT)
                        .setFillColor(cooldowns[k] == 0 ? Palette.COOLDOWN[k] : Palette.COOLDOWN_DIM[k], Curve.LINEAR);
                Timeline.commit(graphics, Math.min(1, times[k]), fill);
            }
        }
    }

    private void updateStun(RobotFrame frame) {
        int stun = frame.robot.getStun();
        if (stun == frame.shownStun) {
            return;
        }
        if (stun > 0) {
            frame.stunText.setText("STUN ×" + stun);
        }
        if (stun == 0 || frame.shownStun == 0) {
            Timeline.commit(graphics, STUN_TIME, frame.stunLabel);
            frame.stunLabel.setAlpha(stun > 0 ? 1 : 0);
        }
        frame.shownStun = stun;
    }

    /** The card of a crashed player is greyed out and stamped BUG. */
    void greyOut() {
        if (crashed) {
            return;
        }
        crashed = true;
        entities.forEach(entity -> entity.setAlpha(entity.getAlpha() * 0.4));
        Timeline.commit(graphics, 0.1, bug);
        bug.setAlpha(1, Curve.IMMEDIATE).setScale(2.4, Curve.IMMEDIATE);
        Timeline.commit(graphics, 0.1 + Timeline.INSTANT, bug);
        bug.setScale(1, Curve.ELASTIC);
        Timeline.commit(graphics, 0.4, bug);
    }
}
