package com.codingame.game.view;

import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Robot;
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
import java.util.stream.Collectors;

/**
 * Side panels, one per team (team score and a {@link PlayerCard} for each of its two players) and the bar
 * under the board (territory of each team, turn counter, map name). Every property is only sent
 * when its value changes.
 */
final class Hud {

    static final int HEIGHT = 58;
    private static final int TEAMS = Rules.TEAM_COUNT;
    private static final int SCORE_FONT_SIZE = 62;
    /** The turn counter changes this long after the start of the frame (a text changes at the commit that sets it). */
    private static final double TURN_TEXT_TIME = Timeline.INSTANT;

    private final GraphicEntityModule graphics;
    private final Layout layout;
    private final int paintable;

    /** By player index. */
    private final List<PlayerCard> cards = new ArrayList<>();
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

    /** One panel per team: the team score on its painted plate (part of the background), then a card per player. */
    void initPlayers(List<Player> players, List<Robot> robots, boolean allActions) {
        for (int team = 0; team < TEAMS; team++) {
            Layout.Rect plate = layout.scorePlate(team);
            scores[team] = graphics.createBitmapText()
                    .setText("0")
                    .setFont("americanCaptain")
                    .setFontSize(SCORE_FONT_SIZE)
                    .setTextAlign(TextAlign.CENTER)
                    .setAnchor(0.5)
                    .setX(plate.centerX()).setY(plate.centerY())
                    .setMaxWidth(plate.width - 20);
            graphics.createText("SQUARES")
                    .setFontFamily(Palette.FONT).setFontWeight(FontWeight.BOLD).setFontSize(17)
                    .setFillColor(0xFFFFFF).setStrokeColor(Palette.OUTLINE).setStrokeThickness(3)
                    .setAnchor(0.5)
                    .setX(plate.centerX()).setY(plate.y + plate.height - 20);
        }
        for (Player player : players) {
            int i = player.getIndex();
            cards.add(new PlayerCard(graphics, layout.card(Rules.team(i), i / TEAMS), player,
                    robots.stream().filter(robot -> robot.getOwner() == i).collect(Collectors.toList()), allActions));
        }
    }

    /** The card of a crashed player is greyed out and stamped BUG. */
    void greyOut(int player) {
        cards.get(player).greyOut();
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
     * Shows the turn and the team scores of the end of the turn: the turn counter changes when the
     * turn starts, the scores when the squares start changing colour.
     *
     * @param start when the bars start growing and the scores change
     */
    void update(int turn, int[] score, double start) {
        cards.forEach(PlayerCard::update);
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
