package com.codingame.game.view;

import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Sprite;

/** A steel ring around two vortices that spin in opposite directions; its heart flares when it is used. */
final class PortalView {

    /** Number of portal colours: the two portals of a pair share theirs. */
    static final int COLOR_COUNT = Palette.PORTAL.length;
    /** The vortex has three arms: it looks the same after a third of a turn. */
    private static final double THIRD = 2 * Math.PI / 3;
    private static final double GLOW_ALPHA = 0.45;
    private static final double FLARE_DURATION = 0.25;

    private final BoardContext ctx;
    private final Sprite back;
    private final Sprite front;
    private final Sprite glow;
    private int spins;

    PortalView(BoardContext ctx, Portal portal, int pair) {
        this.ctx = ctx;
        int tile = ctx.tile();
        int color = Palette.PORTAL[pair];
        Point p = portal.getPosition();
        Sprite ring = sprite("portal-" + pair + ".png", tile * 104 / 100, p);
        back = sprite("vortex.png", tile * 78 / 100, p).setTint(color).setAlpha(0.45);
        glow = sprite("glow.png", tile * 90 / 100, p).setTint(color).setAlpha(GLOW_ALPHA).setBlendMode(BlendMode.ADD);
        front = sprite("vortex.png", tile * 62 / 100, p).setTint(Palette.PORTAL_LIGHT[pair]);
        ctx.add(ring, back, glow, front);
        ctx.tooltips().setTooltipText(ring, "Portal " + RobotView.square(p) + "\nleads to " + RobotView.square(portal.getExit()));
    }

    private Sprite sprite(String image, int size, Point p) {
        GraphicEntityModule graphics = ctx.graphics();
        Grid grid = ctx.grid();
        return graphics.createSprite().setImage(image)
                .setBaseWidth(size).setBaseHeight(size)
                .setAnchor(0.5)
                .setX(grid.centerX(p.getX())).setY(grid.centerY(p.getY()))
                .setZIndex(ZOrder.PORTAL);
    }

    /** One turn: each vortex spins by a third of a turn (the viewer takes the short way round). */
    void idle() {
        spins = (spins + 1) % 3;
        front.setRotation(spins * THIRD, Curve.LINEAR);
        back.setRotation((3 - spins) % 3 * THIRD, Curve.LINEAR);
    }

    /** A robot or a bomb goes in or out at {@code time}. */
    void flare(double time) {
        double start = Math.min(time, 1 - FLARE_DURATION);
        Timeline.commit(ctx.graphics(), start, glow);
        glow.setAlpha(1, Curve.EASE_OUT).setScale(1.9, Curve.EASE_OUT);
        Timeline.commit(ctx.graphics(), start + FLARE_DURATION * 0.4, glow);
        glow.setAlpha(GLOW_ALPHA, Curve.EASE_IN).setScale(1, Curve.EASE_IN);
        Timeline.commit(ctx.graphics(), start + FLARE_DURATION, glow);
    }
}
