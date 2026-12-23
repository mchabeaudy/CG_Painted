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

    /** The paint sheets are 4 x 4 squares, their reflections run from one square to the next. */
    private static final int SHEET_SIZE = 4;
    /** Images of light wear laid over the walls, and the walls out of ten that have one. */
    private static final int WEAR_COUNT = 8;
    private static final int WORN_WALLS = 7;
    /** Scale of the blob a square pops from when it takes a new colour. */
    private static final double BLOB_SCALE = 0.25;
    private static final int MIN_SHADOW_OFFSET = 3;

    private final BoardContext board;
    private final Board model;
    private Sprite[][] paint;
    /** By player: the squares of the paint sheet. */
    private final String[][] paintImages = new String[Palette.PLAYER.length][];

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
                walls.add(graphics.createSprite().setImage("wall-" + joinedSides(p) + ".png")
                        .setBaseWidth(tile).setBaseHeight(tile).setX(x).setY(y));
                int wear = scatter(p);
                if (wear % 10 < WORN_WALLS) {
                    walls.add(graphics.createSprite().setImage("wear-" + wear / 10 % WEAR_COUNT + ".png")
                            .setBaseWidth(tile).setBaseHeight(tile).setX(x).setY(y));
                }
            }
        }
        walls.forEach(ground::add);
        board.add(ground);
    }

    /** The sides on which the wall goes on: up 1, right 2, down 4, left 8. */
    private int joinedSides(Point p) {
        return (isWall(p.getX(), p.getY() - 1) ? 1 : 0)
                + (isWall(p.getX() + 1, p.getY()) ? 2 : 0)
                + (isWall(p.getX(), p.getY() + 1) ? 4 : 0)
                + (isWall(p.getX() - 1, p.getY()) ? 8 : 0);
    }

    private boolean isWall(int x, int y) {
        Point p = Point.of(x, y);
        return model.inBounds(p) && model.get(p) == Cell.WALL;
    }

    /** A number that looks random but only depends on the square, so that a replay never changes. */
    private static int scatter(Point p) {
        int hash = p.getX() * 73856093 ^ p.getY() * 19349663;
        hash = (hash ^ hash >>> 13) * 0x5BD1E995;
        return (hash ^ hash >>> 15) & 0xFFFF;
    }

    private void createPaint() {
        for (int player = 0; player < paintImages.length; player++) {
            paintImages[player] = board.graphics().createSpriteSheetSplitter()
                    .setSourceImage("paint-" + player + ".png").setName("p" + player + "-")
                    .setWidth(Grid.ART_SIZE).setHeight(Grid.ART_SIZE)
                    .setOrigRow(0).setOrigCol(0)
                    .setImageCount(SHEET_SIZE * SHEET_SIZE).setImagesPerRow(SHEET_SIZE)
                    .split();
        }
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
        return board.graphics().createSprite().setImage(paintImage(p, Math.max(owner, 0)))
                .setBaseWidth(grid.tile()).setBaseHeight(grid.tile())
                .setAnchor(0.5)
                .setX(grid.centerX(p.getX())).setY(grid.centerY(p.getY()))
                .setAlpha(owner >= 0 ? 1 : 0);
    }

    /** The colour is in the image, not in a tint: a tint cannot give highlights lighter than itself. */
    private String paintImage(Point p, int owner) {
        return paintImages[owner][p.getY() % SHEET_SIZE * SHEET_SIZE + p.getX() % SHEET_SIZE];
    }

    /** The square takes its new colour at {@code time}: it pops from a small blob, or fades out. */
    void paint(Point p, Cell cell, double time) {
        Sprite sprite = paint[p.getY()][p.getX()];
        int owner = cell.getOwner();
        if (owner < 0) {
            board.commit(time, sprite);
            sprite.setAlpha(0, Curve.EASE_OUT);
            board.commit(Math.min(1, time + Timeline.POP), sprite);
            return;
        }
        sprite.setImage(paintImage(p, owner))
                .setAlpha(1, Curve.NONE)
                .setScale(BLOB_SCALE, Curve.NONE);
        board.commit(Math.max(time, Timeline.INSTANT), sprite);
        sprite.setScale(1, Curve.EASE_OUT);
        board.commit(Math.min(1, time + Timeline.POP), sprite);
    }
}
