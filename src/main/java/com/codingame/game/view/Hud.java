package com.codingame.game.view;

import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Direction;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import com.codingame.gameengine.module.entities.BitmapText;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Side panels, one per team (team score and a card for each of its two players) and the bar
 * under the board (territory of each team, turn counter, map name). Every property is only sent
 * when its value changes.
 */
final class Hud {

    static final int HEIGHT = 58;
    private static final String[] COLOR_NAMES = {"DEEP BLUE", "ORANGE", "SKY BLUE", "AMBER"};
    private static final int TEAMS = Rules.TEAM_COUNT;
    private static final int PLAYERS = Rules.PLAYER_COUNT;
    private static final int AVATAR_SIZE = 88;
    private static final int BAR_GAP = 8;
    private static final int BAR_HEIGHT = 11;
    private static final int SCORE_FONT_SIZE = 54;
    /** The turn counter changes this long after the start of the frame (a text changes at the commit that sets it). */
    private static final double TURN_TEXT_TIME = Timeline.INSTANT;

    private final GraphicEntityModule graphics;
    private final Layout layout;
    private final int paintable;

    private final List<List<Entity<?>>> playerEntities = new ArrayList<>();
    private final Text[] bugs = new Text[PLAYERS];
    /** Cooldown bars of every attacker robot: dash, bomb, swap (one bar in league 1), by robot id. */
    private final Map<Integer, List<Rectangle>> cooldownBars = new HashMap<>();
    private final Map<Integer, int[]> shownBarWidths = new HashMap<>();
    private int barWidth;
    private final boolean[] crashed = new boolean[PLAYERS];
    private final BitmapText[] scores = new BitmapText[TEAMS];
    private final int[] shownScores = {-1, -1};
    private final Rectangle[] bars = new Rectangle[TEAMS];
    private final int[] barWidths = new int[TEAMS];
    private final Text[] percents = new Text[TEAMS];
    private final String[] shownPercents = new String[TEAMS];
    private Text turnText;
    private int x;
    private int width;

    Hud(GraphicEntityModule graphics, Layout layout, int paintable) {
        this.graphics = graphics;
        this.layout = layout;
        this.paintable = paintable;
    }

    // ------------------------------------------------------------ side panels

    /**
     * One panel per team: the team score on top, then a card per player (avatar, robot with the
     * player's colour, nickname, name of the colour).
     */
    void initPlayers(List<Player> players, List<Robot> robots, boolean allActions) {
        for (int i = 0; i < PLAYERS; i++) {
            playerEntities.add(new ArrayList<>());
        }
        for (int team = 0; team < TEAMS; team++) {
            Layout.Rect panel = layout.panel(team);
            graphics.createRoundedRectangle()
                    .setX(panel.x).setY(panel.y).setWidth(panel.width).setHeight(panel.height).setRadius(16)
                    .setFillColor(0x090C12).setAlpha(0.97)
                    .setLineColor(Palette.TEAM[team]).setLineWidth(4);
            Layout.Rect band = layout.scoreBand(team);
            scores[team] = graphics.createBitmapText()
                    .setText("0")
                    .setFont("americanCaptain")
                    .setFontSize(SCORE_FONT_SIZE)
                    .setTint(Palette.TEAM[team])
                    .setTextAlign(TextAlign.CENTER)
                    .setAnchor(0.5)
                    .setX(band.centerX()).setY(band.centerY())
                    .setMaxWidth(band.width - 20);
        }
        for (Player player : players) {
            initCard(player, robots, allActions);
        }
    }

    private void initCard(Player player, List<Robot> robots, boolean allActions) {
        int i = player.getIndex();
        int team = Rules.team(i);
        boolean left = team == 0;
        Layout.Rect card = layout.card(team, i / TEAMS);
        List<Entity<?>> entities = playerEntities.get(i);

        entities.add(graphics.createRoundedRectangle()
                .setX(card.x).setY(card.y).setWidth(card.width).setHeight(card.height).setRadius(12)
                .setFillColor(Palette.PLAYER_DARK[i]).setAlpha(0.9)
                .setLineColor(Palette.PLAYER[i]).setLineWidth(3));

        int avatar = AVATAR_SIZE;
        int avatarX = left ? card.x + 14 : card.x + card.width - 14 - avatar;
        int avatarY = card.y + 14;
        entities.add(graphics.createRectangle()
                .setX(avatarX - 3).setY(avatarY - 3).setWidth(avatar + 6).setHeight(avatar + 6)
                .setFillColor(Palette.PLAYER[i]).setLineWidth(0));
        entities.add(graphics.createSprite()
                .setImage(player.getAvatarToken())
                .setX(avatarX).setY(avatarY)
                .setBaseWidth(avatar).setBaseHeight(avatar));

        // the robot of the player, facing the board, on the base of its role
        boolean painter = player.getRole() == Role.PAINTER;
        int free = card.width - 28 - avatar;
        int disc = Math.min(free - 6, 76);
        int robotX = left ? avatarX + avatar + 14 + free / 2 : avatarX - 14 - free / 2;
        int robotY = avatarY + avatar / 2;
        entities.add(graphics.createCircle()
                .setRadius(disc / 2)
                .setFillColor(Palette.PLAYER[i]).setAlpha(0.35)
                .setLineColor(Palette.PLAYER[i]).setLineWidth(4)
                .setX(robotX).setY(robotY));
        if (!painter) {
            entities.add(graphics.createSprite().setImage("spikes.png")
                    .setBaseWidth(disc * 118 / 100).setBaseHeight(disc * 118 / 100)
                    .setAnchor(0.5).setTint(Palette.PLAYER[i])
                    .setX(robotX).setY(robotY));
        }
        entities.add(graphics.createSprite()
                .setImage(RobotView.robotSprite(painter, left ? Direction.RIGHT : Direction.LEFT))
                .setBaseWidth(disc - 6).setBaseHeight(disc - 6)
                .setAnchor(0.5).setTint(Palette.ROBOT[i])
                .setX(robotX).setY(robotY));

        int textX = card.centerX();
        entities.add(graphics.createText(player.getNicknameToken())
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(26)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(Palette.OUTLINE)
                .setStrokeThickness(5)
                .setAnchor(0.5)
                .setX(textX).setY(card.y + 12 + avatar + 18)
                .setMaxWidth(card.width - 20));
        entities.add(graphics.createText(COLOR_NAMES[i])
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(16)
                .setFillColor(Palette.PLAYER[i] == Palette.BLUE ? Palette.PLAYER_LIGHT[i] : Palette.PLAYER[i])
                .setStrokeColor(Palette.OUTLINE)
                .setStrokeThickness(4)
                .setAnchor(0.5)
                .setX(textX).setY(card.y + 12 + avatar + 42));
        initRole(entities, card, i, painter, robots, allActions);

        bugs[i] = graphics.createText("BUG")
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(64)
                .setFillColor(Palette.BUG_RED)
                .setStrokeColor(0xFFFFFF)
                .setStrokeThickness(6)
                .setAnchor(0.5)
                .setRotation(-0.25)
                .setX(avatarX + avatar / 2).setY(avatarY + avatar / 2)
                .setAlpha(0);
    }

    /**
     * The role of the player: a pill with its icon and name (PAINTER / ATTACKER), then for a
     * painter a reminder of what it does, for an attacker the cooldown bars of each of its robots.
     */
    private void initRole(List<Entity<?>> entities, Layout.Rect card, int player, boolean painter,
            List<Robot> robots, boolean allActions) {
        int cx = card.centerX();
        int pillY = card.y + 12 + AVATAR_SIZE + 72;
        int pillWidth = 176;
        int pillHeight = 30;
        int accent = painter ? 0xFFFFFF : Palette.ATTACK_YELLOW;
        entities.add(graphics.createRoundedRectangle()
                .setX(cx - pillWidth / 2).setY(pillY - pillHeight / 2).setWidth(pillWidth).setHeight(pillHeight)
                .setRadius(painter ? pillHeight / 2 : 6)
                .setFillColor(0x0C1018).setAlpha(0.95)
                .setLineColor(accent).setLineWidth(2));
        entities.add(graphics.createSprite().setImage(painter ? "brush.png" : "fist.png")
                .setBaseWidth(pillHeight - 6).setBaseHeight(pillHeight - 6)
                .setAnchor(0.5).setTint(Palette.PLAYER_LIGHT[player])
                .setX(cx - pillWidth / 2 + pillHeight / 2 + 4).setY(pillY));
        entities.add(graphics.createText(painter ? "PAINTER" : "ATTACKER")
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(20)
                .setFillColor(0xFFFFFF)
                .setAnchor(0.5)
                .setX(cx + pillHeight / 2).setY(pillY));
        int y = pillY + pillHeight / 2 + 14;
        // a painter has only the dash (from the league with the other actions); before, it has nothing to show
        if (painter && (!allActions)) {
            entities.add(hudCaption("PAINTS AS IT WALKS", cx, y + 8, 0xB8C4E0));
            entities.add(hudCaption("NO PAINT WHEN STUNNED", cx, y + 28, 0x8892AD));
            return;
        }
        int count = allActions && !painter ? 3 : 1;
        int total = card.width - 28;
        barWidth = (total - BAR_GAP * (count - 1)) / count;
        int x0 = card.x + 14;
        for (int k = 0; k < count; k++) {
            entities.add(hudCaption(Palette.COOLDOWN_NAMES[k], x0 + k * (barWidth + BAR_GAP) + barWidth / 2, y,
                    Palette.COOLDOWN[k]));
        }
        int row = 0;
        for (Robot robot : robots) {
            if (robot.getOwner() != player) {
                continue;
            }
            List<Rectangle> fills = new ArrayList<>();
            int rowY = y + 12 + row * (BAR_HEIGHT + 7);
            for (int k = 0; k < count; k++) {
                int x = x0 + k * (barWidth + BAR_GAP);
                entities.add(graphics.createRectangle()
                        .setX(x - 1).setY(rowY - 1).setWidth(barWidth + 2).setHeight(BAR_HEIGHT + 2)
                        .setFillColor(0x05070B).setLineColor(0x2A3248).setLineWidth(1));
                Rectangle fill = graphics.createRectangle()
                        .setX(x).setY(rowY).setWidth(barWidth).setHeight(BAR_HEIGHT)
                        .setFillColor(Palette.COOLDOWN[k]).setLineWidth(0);
                entities.add(fill);
                fills.add(fill);
            }
            cooldownBars.put(robot.getId(), fills);
            shownBarWidths.put(robot.getId(), new int[] {-1, -1, -1});
            row++;
        }
    }

    private Text hudCaption(String text, int x, int y, int color) {
        return graphics.createText(text)
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(13)
                .setFillColor(color)
                .setAnchor(0.5)
                .setX(x).setY(y);
    }

    /** The card of a crashed player is greyed out and stamped BUG. */
    void greyOut(int player) {
        if (crashed[player]) {
            return;
        }
        crashed[player] = true;
        playerEntities.get(player).forEach(entity -> entity.setAlpha(entity.getAlpha() * 0.4));
        Text bug = bugs[player];
        Timeline.commit(graphics, 0.1, bug);
        bug.setAlpha(1, Curve.IMMEDIATE).setScale(2.4, Curve.IMMEDIATE);
        Timeline.commit(graphics, 0.1 + Timeline.INSTANT, bug);
        bug.setScale(1, Curve.ELASTIC);
        Timeline.commit(graphics, 0.4, bug);
    }

    // ------------------------------------------------------------- bottom bar

    void initBar(int x, int y, int width, MapStyle style, int boardWidth, int boardHeight, int zIndex) {
        this.x = x;
        this.width = width;
        int trackY = y + 8;
        int trackHeight = HEIGHT - 16;
        int middle = y + HEIGHT / 2;

        graphics.createRectangle()
                .setX(x - 3).setY(trackY - 3).setWidth(width + 6).setHeight(trackHeight + 6)
                .setFillColor(0x05070B).setLineColor(0x4A5570).setLineWidth(2).setZIndex(zIndex);
        graphics.createRectangle()
                .setX(x).setY(trackY).setWidth(width).setHeight(trackHeight)
                .setFillColor(Palette.TRACK).setLineWidth(0).setZIndex(zIndex);
        for (int i = 0; i < TEAMS; i++) {
            bars[i] = graphics.createRectangle()
                    .setX(i == 0 ? x : x + width).setY(trackY).setWidth(0).setHeight(trackHeight)
                    .setFillColor(Palette.TEAM[i]).setLineWidth(0).setZIndex(zIndex);
        }
        graphics.createSprite().setImage("gloss.png")
                .setX(x).setY(trackY).setBaseWidth(width).setBaseHeight(trackHeight)
                .setZIndex(zIndex);
        // tick marking the middle of the board: whoever crosses it is winning
        graphics.createRectangle()
                .setX(x + width / 2 - 1).setY(trackY - 6).setWidth(2).setHeight(trackHeight + 12)
                .setFillColor(0xFFFFFF).setAlpha(0.5).setLineWidth(0).setZIndex(zIndex);

        int pillWidth = 250;
        graphics.createRoundedRectangle()
                .setX(x + (width - pillWidth) / 2).setY(y).setWidth(pillWidth).setHeight(HEIGHT)
                .setRadius(HEIGHT / 2)
                .setFillColor(0x0C1018).setLineColor(0x8F9BB3).setLineWidth(2).setZIndex(zIndex);
        turnText = graphics.createText("")
                .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(24)
                .setFillColor(0xFFFFFF)
                .setAnchor(0.5).setX(x + width / 2).setY(middle - 9).setZIndex(zIndex);
        graphics.createText(style.getDisplayName().toUpperCase() + "  ·  " + boardWidth + "×" + boardHeight)
                .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(15)
                .setFillColor(0x9FB3D9)
                .setAnchor(0.5).setX(x + width / 2).setY(middle + 13).setZIndex(zIndex);

        for (int i = 0; i < TEAMS; i++) {
            percents[i] = graphics.createText("")
                    .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(24)
                    .setFillColor(0xFFFFFF).setStrokeColor(Palette.OUTLINE).setStrokeThickness(4)
                    .setAnchorX(i == 0 ? 0 : 1).setAnchorY(0.5)
                    .setX(i == 0 ? x + 12 : x + width - 12).setY(middle)
                    .setZIndex(zIndex);
        }
    }

    /** The bars of the attacker cards follow the cooldowns of the robots (they fill up until the action is ready). */
    private void updateCooldowns(List<Robot> robots) {
        double[] times = {Timeline.DASH_END, Timeline.BOMB_START + 0.12, Timeline.SWAP_END};
        for (Robot robot : robots) {
            List<Rectangle> fills = cooldownBars.get(robot.getId());
            if (fills == null || crashed[robot.getOwner()]) {
                continue;
            }
            int[] durations = {Rules.dashCooldown(robot.getRole()), Rules.BOMB_COOLDOWN, Rules.SWAP_COOLDOWN};
            int[] cooldowns = {robot.getDashCooldown(), robot.getBombCooldown(), robot.getSwapCooldown()};
            int[] shown = shownBarWidths.get(robot.getId());
            for (int k = 0; k < fills.size(); k++) {
                int width = barWidth * (durations[k] - cooldowns[k]) / durations[k];
                if (width != shown[k]) {
                    shown[k] = width;
                    fills.get(k).setWidth(width, Curve.EASE_OUT)
                            .setFillColor(cooldowns[k] == 0 ? Palette.COOLDOWN[k] : Palette.COOLDOWN_DIM[k], Curve.LINEAR);
                    Timeline.commit(graphics, Math.min(1, times[k]), fills.get(k));
                }
            }
        }
    }

    /**
     * Shows the turn and the team scores of the end of the turn: the turn counter changes when the
     * turn starts, the scores when the squares start changing colour.
     *
     * @param start when the bars start growing and the scores change
     */
    void update(int turn, int[] score, List<Robot> robots, double start) {
        updateCooldowns(robots);
        turnText.setText(turn == 0 ? "READY" : "TURN " + turn + " / " + Rules.MAX_TURNS);
        if (turn > 0) {
            Timeline.commit(graphics, TURN_TEXT_TIME, turnText);
        }
        for (int i = 0; i < TEAMS; i++) {
            int w = (int) Math.round((double) width * score[i] / paintable);
            if (w != barWidths[i]) {
                barWidths[i] = w;
                Timeline.commit(graphics, start, bars[i]);
                bars[i].setWidth(w, Curve.EASE_IN_AND_OUT);
                if (i == 1) {
                    bars[i].setX(x + width - w, Curve.EASE_IN_AND_OUT);
                }
            }
            List<Entity<?>> changed = new ArrayList<>();
            String percent = Math.round(100.0 * score[i] / paintable) + "%";
            if (!percent.equals(shownPercents[i])) {
                shownPercents[i] = percent;
                percents[i].setText(percent);
                changed.add(percents[i]);
            }
            if (score[i] != shownScores[i]) {
                shownScores[i] = score[i];
                scores[i].setText(String.valueOf(score[i]));
                changed.add(scores[i]);
            }
            if (turn > 0 && !changed.isEmpty()) {
                Timeline.commit(graphics, start, changed.toArray(new Entity<?>[0]));
            }
        }
    }
}
