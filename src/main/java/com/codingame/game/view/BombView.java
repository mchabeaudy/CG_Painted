package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.model.Bomb;
import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Rules;
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Circle;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Polygon;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.Text;
import java.util.Map;

/**
 * A bomb of the pool: a ball tinted with its owner's colour, with an arrow on its edge for its
 * direction and its fuse written on it. It rests where it was launched, then really
 * rolls (its rotation follows the distance travelled) from the next turn on.
 */
final class BombView {

    /** Rotation of a rolling bomb (radius 0.35 square) per square travelled. */
    private static final double ROLL_ANGLE = 1 / 0.35;
    /** The new bomb falls onto its square from this height (in squares). */
    private static final double DROP_HEIGHT = 0.5;
    private static final double DROP_DURATION = 0.12;
    /** Rotation of the arrow, drawn pointing right, for each direction. */
    private static final Map<Direction, Double> ARROW_ANGLE = Map.of(
            Direction.RIGHT, 0.0,
            Direction.DOWN, Math.PI / 2,
            Direction.LEFT, Math.PI,
            Direction.UP, -Math.PI / 2);

    private final BoardContext ctx;
    private final GraphicEntityModule graphics;
    private final Grid grid;
    private final int tile;
    private final Group group;
    private final Sprite sprite;
    private final Sprite glow;
    private final Sprite halo;
    private final Text fuseText;
    /** The arrow rotates around the bomb centre, so that it always points the rolling direction. */
    private final Group arrowPivot;
    private final Polygon arrow;
    private double angle;
    /** Last colour and direction drawn: unchanged values are not set again (smaller replay). */
    private int tint = -1;
    private Direction pointing;
    private int fuse = Rules.NO_FUSE;
    private String shownTooltip = "";

    BombView(BoardContext ctx) {
        this.ctx = ctx;
        this.graphics = ctx.graphics();
        this.grid = ctx.grid();
        this.tile = ctx.tile();
        int size = tile * 7 / 10;
        // dark disc under the bomb: it stays readable on squares of its own colour
        Circle backdrop = graphics.createCircle().setRadius(tile * 38 / 100)
                .setFillColor(0x05070B).setFillAlpha(0.6).setLineWidth(0);
        glow = graphics.createSprite().setImage("glow.png")
                .setBaseWidth(tile * 5 / 4).setBaseHeight(tile * 5 / 4)
                .setAnchor(0.5).setAlpha(0.5).setBlendMode(BlendMode.ADD);
        halo = graphics.createSprite().setImage("ring.png")
                .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                .setAnchor(0.5);
        sprite = graphics.createSprite().setImage("bomb.png")
                .setBaseWidth(size).setBaseHeight(size)
                .setAnchor(0.5);
        arrow = graphics.createPolygon()
                .addPoint(tile / 2, 0)
                .addPoint(tile * 3 / 10, -tile * 13 / 100)
                .addPoint(tile * 3 / 10, tile * 13 / 100)
                .setLineColor(0xFFFFFF).setLineWidth(2);
        arrowPivot = graphics.createGroup(arrow);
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
        group = graphics.createGroup(backdrop, glow, halo, sprite, arrowPivot, fuseText).setAlpha(0).setZIndex(ZOrder.BOMB);
        ctx.add(group);
    }

    /** A new bomb drops onto the launcher's square, pointing its direction, and stays there. */
    void launch(BombLaunch launch, double time) {
        Point p = launch.getFrom();
        fuse = launch.getFuse();
        commit(graphics, time, group, halo, glow, fuseText, arrowPivot, arrow);
        group.setX(grid.centerX(p.getX()), Curve.IMMEDIATE)
                .setY(grid.centerY(p.getY()) - (int) (tile * DROP_HEIGHT), Curve.IMMEDIATE)
                .setScale(1.2, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
        tint(Palette.PLAYER[launch.getPlayer()]);
        point(launch.getDirection());
        showFuse();
        commit(graphics, time + INSTANT, group, halo, glow, fuseText, arrowPivot, arrow);
        group.setY(grid.centerY(p.getY()), Curve.ELASTIC).setScale(1, Curve.EASE_OUT);
        commit(graphics, time + DROP_DURATION, group);
    }

    /** Rolls one square between {@code start} and {@code end}: the ball turns by the angle matching the distance travelled. */
    void roll(BombMove move, double start, double end) {
        int sign = move.getTo().getX() + move.getTo().getY() > move.getFrom().getX() + move.getFrom().getY()
                ? 1 : -1;
        commit(graphics, start, group, sprite);
        if (move.isPortalJump()) {
            // rolls into the entry portal while shrinking, then pops out of the linked portal
            double mid = (start + end) / 2;
            Point in = move.getEntry();
            Point out = move.getTo();
            group.setX(grid.centerX(in.getX()), Curve.LINEAR).setY(grid.centerY(in.getY()), Curve.LINEAR)
                    .setScale(0.05, Curve.EASE_IN);
            angle += sign * ROLL_ANGLE / 2;
            sprite.setRotation(angle, Curve.LINEAR);
            commit(graphics, mid - INSTANT, group, sprite);
            group.setX(grid.centerX(out.getX()), Curve.IMMEDIATE).setY(grid.centerY(out.getY()), Curve.IMMEDIATE);
            commit(graphics, mid, group);
            group.setScale(1, Curve.ELASTIC);
            angle += sign * ROLL_ANGLE / 2;
            sprite.setRotation(angle, Curve.LINEAR);
            commit(graphics, end, group, sprite);
        } else {
            group.setX(grid.centerX(move.getTo().getX()), Curve.LINEAR).setY(grid.centerY(move.getTo().getY()), Curve.LINEAR);
            angle += sign * ROLL_ANGLE;
            sprite.setRotation(angle, Curve.LINEAR);
            commit(graphics, end, group, sprite);
        }
        if (fuse > 0) {
            commit(graphics, end - INSTANT, fuseText);
            fuse--;
            showFuse();
            commit(graphics, end, fuseText);
        }
    }

    void burst(double time) {
        commit(graphics, time, group);
        group.setScale(1.8, Curve.EASE_OUT).setAlpha(0, Curve.EASE_OUT);
        commit(graphics, Math.min(1, time + 0.1), group);
        ctx.tooltips().removeTooltipText(sprite);
    }

    /** The ball is black: its owner's colour is the halo, the glow and the arrow. */
    private void tint(int color) {
        if (color == tint) {
            return;
        }
        tint = color;
        halo.setTint(color, Curve.IMMEDIATE);
        glow.setTint(color, Curve.IMMEDIATE);
        arrow.setFillColor(color, Curve.IMMEDIATE);
    }

    private void point(Direction direction) {
        if (direction == pointing) {
            return;
        }
        pointing = direction;
        arrowPivot.setRotation(ARROW_ANGLE.get(direction), Curve.IMMEDIATE);
    }

    private void showFuse() {
        fuseText.setText(fuse >= 0 ? String.valueOf(fuse) : "").setAlpha(fuse >= 0 ? 1 : 0, Curve.IMMEDIATE);
    }

    /** End of turn: the state of the bomb as the players see it (colour, direction, fuse) and tooltip. */
    void refresh(Bomb bomb) {
        fuse = bomb.getFuse();
        showFuse();
        tint(Palette.PLAYER[bomb.getOwner()]);
        point(bomb.getDirection());
        String tooltip = "Bomb " + bomb.getId() + " (player " + bomb.getOwner() + ") at "
                + RobotView.square(bomb.getPosition()) + "\nrolling " + bomb.getDirection()
                + (bomb.getFuse() >= 0 ? ", fuse " + bomb.getFuse() : "");
        if (!tooltip.equals(shownTooltip)) {
            shownTooltip = tooltip;
            ctx.tooltips().setTooltipText(sprite, tooltip);
        }
    }
}
