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
 * Side panels, one per team (avatar of its first player, both nicknames, robot, team score) and
 * the bar under the board (territory of each team, turn counter, map name). Every property is
 * only sent when its value changes.
 */
final class Hud {

    static final int HEIGHT = 58;
    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08"};
    private static final int TEAMS = Rules.TEAM_COUNT;

    private final GraphicEntityModule graphics;
    private final Layout layout;
    private final int paintable;

    private final List<List<Entity<?>>> playerEntities = new ArrayList<>();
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

    void initPlayers(List<Player> players) {
        for (Player player : players) {
            int i = player.getIndex();
            int team = Rules.team(i);
            Layout.PlayerSlot slot = layout.players.get(team);
            boolean left = team == 0;
            List<Entity<?>> entities = new ArrayList<>();
            int nameSize = Math.min(38, slot.name.height * 3 / 5);
            if (i >= TEAMS) {
                // the second player of the team: its nickname under the first one
                entities.add(graphics.createText(player.getNicknameToken())
                        .setFontFamily(Palette.FONT)
                        .setFontWeight(FontWeight.BOLD)
                        .setFontSize(nameSize * 4 / 5)
                        .setFillColor(Palette.PLAYER_LIGHT[i])
                        .setStrokeColor(Palette.OUTLINE)
                        .setStrokeThickness(5)
                        .setAnchor(0.5)
                        .setX(slot.name.centerX()).setY(slot.name.centerY() + slot.name.height)
                        .setMaxWidth(slot.name.width - 20));
                playerEntities.add(entities);
                continue;
            }

            entities.add(graphics.createRectangle()
                    .setX(slot.avatar.x).setY(slot.avatar.y)
                    .setWidth(slot.avatar.width).setHeight(slot.avatar.height)
                    .setFillColor(Palette.PLAYER_DARK[i]).setLineColor(Palette.PLAYER[i]).setLineWidth(5));
            entities.add(graphics.createSprite()
                    .setImage(player.getAvatarToken())
                    .setX(slot.avatar.x + 3).setY(slot.avatar.y + 3)
                    .setBaseWidth(slot.avatar.width - 6).setBaseHeight(slot.avatar.height - 6));

            entities.add(graphics.createText(player.getNicknameToken())
                    .setFontFamily(Palette.FONT)
                    .setFontWeight(FontWeight.BOLD)
                    .setFontSize(nameSize)
                    .setFillColor(Palette.PLAYER_LIGHT[i])
                    .setStrokeColor(Palette.OUTLINE)
                    .setStrokeThickness(5)
                    .setAnchor(0.5)
                    .setX(slot.name.centerX()).setY(slot.name.centerY())
                    .setMaxWidth(slot.name.width - 20));

            // the robot of the team, facing the board, between the avatar and the board
            int gapStart = left ? slot.avatar.x + slot.avatar.width + 8 : slot.name.x;
            int gapEnd = left ? slot.name.x + slot.name.width : slot.avatar.x - 8;
            int icon = Math.min(gapEnd - gapStart - 4, slot.avatar.height / 2);
            entities.add(graphics.createSprite()
                    .setImage(ROBOT_SPRITES[team] + (left ? "-r.png" : "-l.png"))
                    .setBaseWidth(icon).setBaseHeight(icon)
                    .setAnchor(0.5)
                    .setX((gapStart + gapEnd) / 2).setY(slot.avatar.centerY()));
            playerEntities.add(entities);
        }
        scores[0] = scoreText(layout.player0Score, Palette.BLUE);
        scores[1] = scoreText(layout.player1Score, Palette.ORANGE);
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

    void greyOut(int player) {
        playerEntities.get(player).forEach(entity -> entity.setAlpha(0.3));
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
