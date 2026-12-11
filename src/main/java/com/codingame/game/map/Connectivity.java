package com.codingame.game.map;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Flood fills on a {@link MapGrid}: connected components, walking distances, and the repair that
 * makes every free square reachable from every other one.
 */
public final class Connectivity {

    /** Closed areas up to this size are walled up instead of being linked by a tunnel. */
    static final int MAX_FILLED_POCKET = 2;

    /** Upper bound on repair rounds (one area is merged or removed per round). */
    private static final int MAX_REPAIR_ROUNDS = 200;

    private Connectivity() {
    }

    /**
     * Labels the free squares by connected component (4-neighbourhood).
     *
     * @return labels[y][x] = component index (0..), -1 for walls; sizes in {@code sizesOut[0]}
     */
    public static int[][] components(MapGrid grid, int[][] sizesOut) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int[][] labels = filledGrid(w, h, -1);
        int[] sizes = new int[w * h];
        int count = 0;
        int[] queue = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (labels[y][x] < 0 && grid.isFree(x, y)) {
                    sizes[count] = labelComponent(grid, labels, queue, x, y, count);
                    count++;
                }
            }
        }
        if (sizesOut != null) {
            sizesOut[0] = Arrays.copyOf(sizes, count);
        }
        return labels;
    }

    /** Flood fill from (x, y) writing {@code label}; returns the number of squares labelled. */
    private static int labelComponent(MapGrid grid, int[][] labels, int[] queue, int x, int y, int label) {
        int w = grid.getWidth();
        int head = 0;
        int tail = 0;
        queue[tail++] = y * w + x;
        labels[y][x] = label;
        while (head < tail) {
            int cur = queue[head++];
            int cx = cur % w;
            int cy = cur / w;
            for (int[] d : MapGrid.DIRS) {
                int nx = cx + d[0];
                int ny = cy + d[1];
                if (grid.isFree(nx, ny) && labels[ny][nx] < 0) {
                    labels[ny][nx] = label;
                    queue[tail++] = ny * w + nx;
                }
            }
        }
        return tail;
    }

    public static int componentCount(MapGrid grid) {
        int[][] sizes = new int[1][];
        components(grid, sizes);
        return sizes[0].length;
    }

    /**
     * Walking distances (4-neighbourhood, through free squares) from a set of sources.
     *
     * @param sources flat indexes y * width + x
     * @return dist[y][x], -1 when unreachable or wall
     */
    public static int[][] distances(MapGrid grid, int... sources) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int[][] dist = filledGrid(w, h, -1);
        int[] queue = new int[w * h];
        int head = 0;
        int tail = 0;
        for (int s : sources) {
            if (grid.isFree(s % w, s / w) && dist[s / w][s % w] < 0) {
                dist[s / w][s % w] = 0;
                queue[tail++] = s;
            }
        }
        while (head < tail) {
            int cur = queue[head++];
            int cx = cur % w;
            int cy = cur / w;
            for (int[] d : MapGrid.DIRS) {
                int nx = cx + d[0];
                int ny = cy + d[1];
                if (grid.isFree(nx, ny) && dist[ny][nx] < 0) {
                    dist[ny][nx] = dist[cy][cx] + 1;
                    queue[tail++] = ny * w + nx;
                }
            }
        }
        return dist;
    }

    /**
     * Makes the free squares a single connected area. The biggest area is kept; every other area
     * is either walled up (tiny pockets) or linked to the rest by the cheapest tunnel (fewest walls
     * removed). Changes are symmetric.
     */
    public static void connect(MapGrid grid) {
        for (int guard = 0; guard < MAX_REPAIR_ROUNDS; guard++) {
            int[][] sizesHolder = new int[1][];
            int[][] labels = components(grid, sizesHolder);
            int[] sizes = sizesHolder[0];
            if (sizes.length <= 1) {
                return;
            }
            int main = indexOfLargest(sizes);
            int other = indexOfSmallestExcept(sizes, main);
            if (sizes[other] <= MAX_FILLED_POCKET) {
                fillComponent(grid, labels, other);
            } else {
                tunnel(grid, labels, other, main);
            }
        }
        throw new IllegalStateException("could not connect the map");
    }

    private static int indexOfLargest(int[] sizes) {
        int best = 0;
        for (int i = 1; i < sizes.length; i++) {
            if (sizes[i] > sizes[best]) {
                best = i;
            }
        }
        return best;
    }

    private static int indexOfSmallestExcept(int[] sizes, int excluded) {
        int best = -1;
        for (int i = 0; i < sizes.length; i++) {
            if (i != excluded && (best < 0 || sizes[i] < sizes[best])) {
                best = i;
            }
        }
        return best;
    }

    private static void fillComponent(MapGrid grid, int[][] labels, int component) {
        for (int y = 0; y < grid.getHeight(); y++) {
            for (int x = 0; x < grid.getWidth(); x++) {
                if (labels[y][x] == component) {
                    grid.set(x, y, true);
                }
            }
        }
    }

    /** Carves the cheapest path (fewest walls crossed) from component {@code from} to {@code to}. */
    private static void tunnel(MapGrid grid, int[][] labels, int from, int to) {
        int w = grid.getWidth();
        int[] prev = new int[w * grid.getHeight()];
        int target = cheapestPath(grid, labels, from, to, prev);
        for (int cur = target; cur >= 0; cur = prev[cur]) {
            if (grid.isWall(cur % w, cur / w)) {
                grid.set(cur % w, cur / w, false);
            }
        }
    }

    /**
     * 0-1 BFS from the area {@code from}: crossing a wall costs 1.
     *
     * @param prev filled with the predecessor of every reached square (-1 for sources)
     * @return flat index of the first square reached in {@code to}, or -1
     */
    private static int cheapestPath(MapGrid grid, int[][] labels, int from, int to, int[] prev) {
        int w = grid.getWidth();
        int h = grid.getHeight();
        int[] dist = new int[w * h];
        Arrays.fill(dist, Integer.MAX_VALUE);
        ArrayDeque<Integer> deque = new ArrayDeque<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (labels[y][x] == from) {
                    dist[y * w + x] = 0;
                    prev[y * w + x] = -1;
                    deque.add(y * w + x);
                }
            }
        }
        while (!deque.isEmpty()) {
            int cur = deque.pollFirst();
            int cx = cur % w;
            int cy = cur / w;
            if (labels[cy][cx] == to) {
                return cur;
            }
            for (int[] d : MapGrid.DIRS) {
                int nx = cx + d[0];
                int ny = cy + d[1];
                if (!grid.inside(nx, ny)) {
                    continue;
                }
                int next = ny * w + nx;
                int cost = grid.isWall(nx, ny) ? 1 : 0;
                if (dist[cur] + cost < dist[next]) {
                    dist[next] = dist[cur] + cost;
                    prev[next] = cur;
                    if (cost == 0) {
                        deque.addFirst(next);
                    } else {
                        deque.addLast(next);
                    }
                }
            }
        }
        return -1;
    }

    private static int[][] filledGrid(int w, int h, int value) {
        int[][] cells = new int[h][w];
        for (int[] row : cells) {
            Arrays.fill(row, value);
        }
        return cells;
    }
}
