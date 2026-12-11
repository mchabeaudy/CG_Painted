package com.codingame.game.map;

import static com.codingame.game.model.Cell.NEUTRAL;
import static com.codingame.game.model.Cell.WALL;

import com.codingame.game.map.block.Block;
import com.codingame.game.map.block.blocks.Block01;
import com.codingame.game.map.block.blocks.Block10;
import com.codingame.game.map.block.blocks.Block11;
import com.codingame.game.map.block.blocks.Block12;
import com.codingame.game.map.block.blocks.Block20;
import com.codingame.game.map.block.blocks.Block21;
import com.codingame.game.map.block.blocks.Block22;
import com.codingame.game.map.block.blocks.Corner;
import com.codingame.game.map.block.blocks.StartBlock;
import com.codingame.game.model.Box;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Teleport;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Random map generator.
 *
 * <p>The board is assembled from hand made wall blocks. The left half is mirrored on the right
 * half so both teams always get the exact same map. Squares that no robot can ever reach are
 * turned into walls so that the score only counts squares that can actually be painted.
 */
public class GameMap {

    private final int width;
    private final int height;
    private final Cell[][] cells;
    private final List<Teleport> teleports = new ArrayList<>();
    private final List<Box> boxes = new ArrayList<>();
    private int attempts;

    /**
     * @param walls           generate random walls
     * @param specialElements teleports (75% of the maps) and boxes (75% of those) may be generated
     * @param spawns          robots starting squares, used to remove unreachable areas
     */
    public GameMap(Random random, int width, int height, boolean walls, boolean specialElements,
            Collection<Point> spawns) {
        this.width = width;
        this.height = height;
        this.cells = new Cell[height][width];
        clear();
        if (walls) {
            // Random blocks sometimes close a whole area of the board (teleports included). Such maps
            // are drawn again: the random generator keeps going so the result is still deterministic.
            for (attempts = 1; ; attempts++) {
                int attempt = attempts;
                buildWalls(random, specialElements);
                boolean[][] reachable = reachableSquares(spawns);
                if (isAcceptable(reachable)) {
                    fillUnreachableSquares(reachable);
                    break;
                }
                if (attempt == MAX_ATTEMPTS) {
                    // never observed in practice: keep the map but drop elements that cannot be used
                    teleports.removeIf(t -> !isReachable(reachable, t.getPosition()));
                    boxes.removeIf(b -> !isReachable(reachable, b.getPosition()));
                    fillUnreachableSquares(reachable);
                    break;
                }
                clear();
            }
        }
    }

    /** Small pockets are turned into walls, bigger closed areas cause a new map to be drawn. */
    static final int MAX_UNREACHABLE_SQUARES = 6;
    private static final int MAX_ATTEMPTS = 100;

    private void clear() {
        for (Cell[] row : cells) {
            Arrays.fill(row, NEUTRAL);
        }
        teleports.clear();
        boxes.clear();
    }

    private boolean isAcceptable(boolean[][] reachable) {
        int unreachable = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!reachable[y][x] && cells[y][x] != WALL) {
                    unreachable++;
                }
            }
        }
        boolean elementsReachable = teleports.stream().allMatch(t -> isReachable(reachable, t.getPosition()))
                && boxes.stream().allMatch(b -> isReachable(reachable, b.getPosition()));
        return elementsReachable && unreachable <= MAX_UNREACHABLE_SQUARES;
    }

    private static boolean isReachable(boolean[][] reachable, Point p) {
        return reachable[p.getY()][p.getX()];
    }

    private void buildWalls(Random random, boolean specialElements) {
        boolean addElements = specialElements && random.nextInt(4) < 3;
        if (addElements) {
            boolean crossTp = random.nextBoolean();
            Teleport tp1a = new Teleport(Point.of(1, 1), 1);
            Teleport tp2a = new Teleport(Point.of(1, height - 2), 2);
            Teleport tp1b = new Teleport(crossTp ? Point.of(width - 2, height - 2) : Point.of(width - 2, 1), 1);
            Teleport tp2b = new Teleport(crossTp ? Point.of(width - 2, 1) : Point.of(width - 2, height - 2), 2);
            Teleport.link(tp1a, tp1b);
            Teleport.link(tp2a, tp2b);
            teleports.add(tp1a);
            teleports.add(tp2a);
            teleports.add(tp1b);
            teleports.add(tp2b);
            if (random.nextInt(4) < 3) {
                boxes.add(new Box(1, Point.of(2, 2)));
                boxes.add(new Box(2, Point.of(2, height - 3)));
                boxes.add(new Box(3, Point.of(width - 3, height - 3)));
                boxes.add(new Box(4, Point.of(width - 3, 2)));
            }
        }

        // up left quarter
        Block block00 = Corner.of(addElements, random, 0, 0);
        Block block01 = Block01.of(addElements, random, 0, 4);
        Block block02 = StartBlock.of(random, 0, 7);
        Block block10 = Block10.of(random, 4, 0);
        Block block11 = Block11.of(random, 4, 3);
        Block block12 = Block12.of(random, 5, 7);
        Block block20 = Block20.of(random, 8, 0);
        Block block21 = Block21.of(random, 8, 4);
        Block block22 = Block22.of(random, 8, 8);

        // down left quarter: the corner is mirrored (teleports and boxes are symmetrical), the rest
        // is drawn again so the top and bottom of the map differ
        Block block03 = Block01.of(addElements, random, 0, 4).horizontalFlip(height);
        Block block04 = block00.horizontalFlip(height);
        Block block13 = Block11.of(random, 4, 3).horizontalFlip(height);
        Block block14 = Block10.of(random, 4, 0).horizontalFlip(height);
        Block block23 = Block21.of(random, 8, 4).horizontalFlip(height);
        Block block24 = Block20.of(random, 8, 0).horizontalFlip(height);

        List<Block> leftBlocks = Arrays.asList(block00, block01, block02, block10, block11, block12, block20,
                block21, block22, block03, block04, block13, block14, block23, block24);

        // the right half is the mirror image of the left half
        List<Block> blocks = new ArrayList<>(leftBlocks);
        leftBlocks.forEach(b -> blocks.add(b.verticalFlip(width)));

        blocks.forEach(b -> b.getWalls()
                .forEach(p -> cells[b.getY() + p.getY()][b.getX() + p.getX()] = WALL));
    }

    /**
     * Squares reachable from the spawns. Teleports count as connections, boxes are ignored as they
     * can be moved.
     */
    private boolean[][] reachableSquares(Collection<Point> spawns) {
        boolean[][] reachable = new boolean[height][width];
        Deque<Point> queue = new ArrayDeque<>();
        for (Point spawn : spawns) {
            reachable[spawn.getY()][spawn.getX()] = true;
            queue.add(spawn);
        }
        while (!queue.isEmpty()) {
            Point current = queue.poll();
            List<Point> neighbours = new ArrayList<>();
            for (Direction d : Direction.values()) {
                neighbours.add(current.add(d));
            }
            teleports.stream()
                    .filter(t -> t.getPosition().equals(current))
                    .forEach(t -> neighbours.add(t.getPaired().getPosition()));
            for (Point next : neighbours) {
                if (next.getX() < 0 || next.getY() < 0 || next.getX() >= width || next.getY() >= height) {
                    continue;
                }
                if (reachable[next.getY()][next.getX()] || cells[next.getY()][next.getX()] == WALL) {
                    continue;
                }
                reachable[next.getY()][next.getX()] = true;
                queue.add(next);
            }
        }
        return reachable;
    }

    private void fillUnreachableSquares(boolean[][] reachable) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!reachable[y][x]) {
                    cells[y][x] = WALL;
                }
            }
        }
    }

    /** Number of maps drawn before an acceptable one was found. */
    public int getAttempts() {
        return attempts;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public Cell[][] getCells() {
        return cells;
    }

    public List<Teleport> getTeleports() {
        return teleports;
    }

    public List<Box> getBoxes() {
        return boxes;
    }
}
