package com.codingame.game.view;

import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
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
import java.util.List;

/**
 * Side panels, one per team (team score and a card for each of its two players) and the bar
 * under the board (territory of each team, turn counter, map name). Every property is only sent
 * when its value changes.
 */
final class Hud {

    static final int HEIGHT = 58;
    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08"};
    private static final String[] COLOR_NAMES = {"DEEP BLUE", "ORANGE", "SKY BLUE", "AMBER"};
    private static final int TEAMS = Rules.TEAM_COUNT;
    private static final int PLAYERS = Rules.PLAYER_COUNT;
    private static final int AVATAR_SIZE = 104;
    private static final int SCORE_FONT_SIZE = 54;

    private final GraphicEntityModule graphics;
    private final Layout layout;
    private final int paintable;

    private final List<List<Entity<?>>> playerEntities = new ArrayList<>();
    private final Text[] bugs = new Text[PLAYERS];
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
    void initPlayers(List<Player> players) {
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
            initCard(player);
        }
    }

    private void initCard(Player player) {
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

        // the robot of the player, facing the board, on a disc of its colour
        int free = card.width - 28 - avatar;
        int disc = Math.min(free - 6, 76);
        int robotX = left ? avatarX + avatar + 14 + free / 2 : avatarX - 14 - free / 2;
        int robotY = avatarY + avatar / 2;
        entities.add(graphics.createCircle()
                .setRadius(disc / 2)
                .setFillColor(Palette.PLAYER[i]).setAlpha(0.35)
                .setLineColor(Palette.PLAYER[i]).setLineWidth(4)
                .setX(robotX).setY(robotY));
        entities.add(graphics.createSprite()
                .setImage(ROBOT_SPRITES[team] + (left ? "-r.png" : "-l.png"))
                .setBaseWidth(disc - 6).setBaseHeight(disc - 6)
                .setAnchor(0.5)
                .setX(robotX).setY(robotY));

        int textX = card.centerX();
        entities.add(graphics.createText(player.getNicknameToken())
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(27)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(Palette.OUTLINE)
                .setStrokeThickness(5)
                .setAnchor(0.5)
                .setX(textX).setY(card.y + 14 + avatar + 28)
                .setMaxWidth(card.width - 20));
        entities.add(graphics.createText(COLOR_NAMES[i])
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(19)
                .setFillColor(Palette.PLAYER[i] == Palette.BLUE ? Palette.PLAYER_LIGHT[i] : Palette.PLAYER[i])
                .setStrokeColor(Palette.OUTLINE)
                .setStrokeThickness(4)
                .setAnchor(0.5)
                .setX(textX).setY(card.y + 14 + avatar + 58));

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

    /** The card of a crashed player is greyed out and stamped BUG. */
    void greyOut(int player) {
        if (crashed[player]) {
            return;
        }
        crashed[player] = true;
        playerEntities.get(player).forEach(entity -> entity.setAlpha(entity.getAlpha() * 0.4));
        Text bug = bugs[player];
        graphics.commitEntityState(0.1, bug);
        bug.setAlpha(1, Curve.IMMEDIATE).setScale(2.4, Curve.IMMEDIATE);
        graphics.commitEntityState(0.1 + Timeline.INSTANT, bug);
        bug.setScale(1, Curve.ELASTIC);
        graphics.commitEntityState(0.4, bug);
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

    /**
     * Shows the team scores of the end of the turn.
     *
     * @param start when the bars start growing
     * @param pop teams whose score text pops
     */
    void update(int turn, int[] score, double start, boolean[] pop) {
        turnText.setText(turn == 0 ? "READY" : "TURN " + turn + " / " + Rules.MAX_TURNS);
        for (int i = 0; i < TEAMS; i++) {
            int w = (int) Math.round((double) width * score[i] / paintable);
            if (w != barWidths[i]) {
                barWidths[i] = w;
                graphics.commitEntityState(start, bars[i]);
                bars[i].setWidth(w, Curve.EASE_IN_AND_OUT);
                if (i == 1) {
                    bars[i].setX(x + width - w, Curve.EASE_IN_AND_OUT);
                }
            }
            String percent = Math.round(100.0 * score[i] / paintable) + "%";
            if (!percent.equals(shownPercents[i])) {
                shownPercents[i] = percent;
                percents[i].setText(percent);
            }
            if (score[i] != shownScores[i]) {
                shownScores[i] = score[i];
                if (pop[i] && turn > 0) {
                    graphics.commitEntityState(start, scores[i]);
                    scores[i].setText(String.valueOf(score[i])).setScale(1.3, Curve.EASE_OUT);
                    graphics.commitEntityState(Math.min(1, start + 0.15), scores[i]);
                    scores[i].setScale(1, Curve.EASE_IN_AND_OUT);
                } else {
                    scores[i].setText(String.valueOf(score[i]));
                }
            }
        }
    }
}
