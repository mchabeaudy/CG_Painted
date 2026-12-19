package com.codingame.game.view;

import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Sprite;

/** Portal sprite and a swirl spinning the other way. */
final class PortalView {

    private static final String[] PORTAL_SPRITES = {"tp-01.png", "tp-02.png"};
    /** Number of portal sprites: the two portals of a pair share theirs. */
    static final int SPRITE_COUNT = PORTAL_SPRITES.length;

    private final BoardContext ctx;
    private final GraphicEntityModule graphics;
    private final Grid grid;
    private final int tile;
    private final Sprite base;
    private final Sprite swirl;
    private final int color;
    private double rotation;

        PortalView(BoardContext ctx, Portal portal, int pair) {
        this.ctx = ctx;
        this.graphics = ctx.graphics();
        this.grid = ctx.grid();
        this.tile = ctx.tile();
        Point p = portal.getPosition();
        color = Palette.PORTAL_GLOW[pair];
        base = graphics.createSprite()
                .setImage(PORTAL_SPRITES[pair])
                .setBaseWidth(tile).setBaseHeight(tile)
                .setAnchor(0.5)
                .setX(grid.centerX(p.getX())).setY(grid.centerY(p.getY()))
                .setZIndex(ZOrder.PORTAL);
        swirl = graphics.createSprite()
                .setImage("swirl.png")
                .setBaseWidth(tile * 7 / 10).setBaseHeight(tile * 7 / 10)
                .setAnchor(0.5)
                .setTint(color)
                .setAlpha(0.85)
                .setX(grid.centerX(p.getX())).setY(grid.centerY(p.getY()))
                .setZIndex(ZOrder.PORTAL);
        ctx.add(base, swirl);
        ctx.tooltips().setTooltipText(base, "Portal " + RobotView.square(p) + "\nleads to " + RobotView.square(portal.getExit()));
    }

    void idle() {
        // angles stay within a turn (a quarter turn per frame: the viewer takes the short way round), shorter replay
        rotation = (rotation + Math.PI / 2) % (6 * Math.PI);
        base.setRotation((rotation / 3) % (2 * Math.PI), Curve.LINEAR);
        swirl.setRotation(-rotation % (2 * Math.PI), Curve.LINEAR);
    }
}
