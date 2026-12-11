package com.codingame.game.view;

import com.codingame.game.model.Board;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Point;
import com.codingame.gameengine.module.entities.BufferedGroup;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Sprite;
import java.util.ArrayList;
import java.util.List;

/** The static floor with its walls, and the paint layer: one sprite per paintable square. */
final class Floor {

    private static final double PAINT_ALPHA = 0.94;
    /** Scale of the blob a square pops from when it takes a new colour. */
    private static final double BLOB_SCALE = 0.25;
    /** Captured squares pop elastically, a bit longer. */
    private static final double ELASTIC_POP = Timeline.POP * 1.4;
    private static final int MIN_SHADOW_OFFSET = 3;

    private final BoardContext board;
    private final Board model;
    private Sprite[][] paint;

    Floor(BoardContext board, Board model) {
        this.board = board;
        this.model = model;
    }

    void create() {
        createGround();
        createPaint();
    }

    /** Static floor (one tiling sprite) and walls with their shadows, rendered once in a buffered group. */
    private void createGround() {
        GraphicEntityModule graphics = board.graphics();
        Grid grid = board.grid();
        int tile = grid.tile();
        BufferedGroup ground = graphics.createBufferedGroup().setZIndex(ZOrder.GROUND);
        ground.add(graphics.createTilingSprite().setImage("ground.png")
                .setBaseWidth(grid.width()).setBaseHeight(grid.height())
                .setTileScale((double) tile / Grid.ART_SIZE));
        int shadowOffset = Math.max(MIN_SHADOW_OFFSET, tile / 8);
        // shadows are added as they are created, walls after all of them so they cover the shadows
        List<Entity<?>> walls = new ArrayList<>();
        for (Point p : model.points()) {
            if (model.get(p) == Cell.WALL) {
                int x = p.getX() * tile;
                int y = p.getY() * tile;
                ground.add(graphics.createSprite().setImage("shadow.png")
                        .setBaseWidth(tile + shadowOffset).setBaseHeight(tile + shadowOffset)
                        .setX(x).setY(y + shadowOffset / 2));
                walls.add(graphics.createSprite().setImage("wall.png")
                        .setBaseWidth(tile).setBaseHeight(tile).setX(x).setY(y));
            }
        }
        walls.forEach(ground::add);
        board.add(ground);
    }

    private void createPaint() {
        paint = new Sprite[model.getHeight()][model.getWidth()];
        Group layer = board.graphics().createGroup().setZIndex(ZOrder.PAINT);
        board.add(layer);
        for (Point p : model.points()) {
            Cell cell = model.get(p);
            if (cell.isPaintable()) {
                Sprite sprite = createPaintSprite(p, cell.getOwner());
                paint[p.getY()][p.getX()] = sprite;
                layer.add(sprite);
            }
        }
    }

    private Sprite createPaintSprite(Point p, int owner) {
        Grid grid = board.grid();
        Sprite sprite = board.graphics().createSprite().setImage("paint.png")
                .setBaseWidth(grid.tile()).setBaseHeight(grid.tile())
                .setAnchor(0.5)
                .setX(grid.centerX(p.getX())).setY(grid.centerY(p.getY()));
        if (owner >= 0) {
            sprite.setTint(Palette.PLAYER[owner]).setAlpha(PAINT_ALPHA);
        } else {
            sprite.setAlpha(0);
        }
        return sprite;
    }

    /** The square takes its new colour at {@code time}: it pops from a small blob, or fades out. */
    void paint(Point p, Cell cell, double time, boolean elastic) {
        Sprite sprite = paint[p.getY()][p.getX()];
        int owner = cell.getOwner();
        board.commit(time, sprite);
        if (owner < 0) {
            sprite.setAlpha(0, Curve.EASE_OUT);
            board.commit(Math.min(1, time + Timeline.POP), sprite);
            return;
        }
        sprite.setTint(Palette.PLAYER[owner], Curve.IMMEDIATE)
                .setAlpha(PAINT_ALPHA, Curve.IMMEDIATE)
                .setScale(BLOB_SCALE, Curve.IMMEDIATE);
        board.commit(time + Timeline.INSTANT, sprite);
        sprite.setScale(1, elastic ? Curve.ELASTIC : Curve.EASE_OUT);
        board.commit(Math.min(1, time + (elastic ? ELASTIC_POP : Timeline.POP)), sprite);
    }
}
