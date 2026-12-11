package com.codingame.game.map.style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Splits a length into alternating corridor / wall segments, palindromic (so it is preserved by
 * both symmetries), with corridors on both ends. Used by the maze (corridors 1-2 wide) and the
 * lanes (lanes 2-3 wide).
 */
final class Partition {

    /** One segment: [start, start + length). */
    static final class Segment {
        final int start;
        final int length;
        final boolean corridor;

        Segment(int start, int length, boolean corridor) {
            this.start = start;
            this.length = length;
            this.corridor = corridor;
        }

        int end() {
            return start + length - 1;
        }

        int middle() {
            return start + (length - 1) / 2;
        }
    }

    private Partition() {
    }

    /**
     * @param n          total length
     * @param minCorridor smallest corridor width (at least 1)
     * @param maxCorridor largest corridor width
     * @param wideBias   probability to pick the widest corridor allowed instead of a random one
     * @return segments in order, covering [0, n)
     */
    static List<Segment> palindrome(int n, Random random, int minCorridor, int maxCorridor, double wideBias) {
        for (int attempt = 0; attempt < 200; attempt++) {
            List<int[]> half = tryHalf(n, random, minCorridor, maxCorridor, wideBias);
            if (half != null) {
                return assemble(half, n);
            }
        }
        // fallback, never seen in practice: single corridor
        List<Segment> all = new ArrayList<>();
        all.add(new Segment(0, n, true));
        return all;
    }

    /** Center segment then outward segments as {length, corridor ? 1 : 0}; null if no fit. */
    private static List<int[]> tryHalf(int n, Random random, int minC, int maxC, double wideBias) {
        List<int[]> centerOptions = new ArrayList<>();
        if (n % 2 == 1) {
            centerOptions.add(new int[] {1, 0});
        }
        for (int c = minC; c <= maxC; c++) {
            if (c % 2 == n % 2) {
                centerOptions.add(new int[] {c, 1});
            }
        }
        if (centerOptions.isEmpty()) {
            return null;
        }
        List<int[]> out = new ArrayList<>();
        int[] center = centerOptions.get(random.nextInt(centerOptions.size()));
        out.add(center);
        int remaining = (n - center[0]) / 2;
        boolean corridor = center[1] == 0;
        while (remaining > 0) {
            int len;
            if (corridor && remaining <= maxC + 1) {
                len = remaining; // the corridor along the edge may be a bit narrower or wider
            } else if (corridor) {
                len = random.nextDouble() < wideBias ? maxC : minC + random.nextInt(maxC - minC + 1);
            } else {
                len = 1;
            }
            if (len > remaining) {
                return null;
            }
            out.add(new int[] {len, corridor ? 1 : 0});
            remaining -= len;
            corridor = !corridor;
        }
        // the segment touching the edge must be a corridor (and the center counts if alone)
        return out.get(out.size() - 1)[1] == 1 ? out : null;
    }

    private static List<Segment> assemble(List<int[]> half, int n) {
        List<int[]> order = new ArrayList<>(half.subList(1, half.size()));
        Collections.reverse(order);
        List<int[]> full = new ArrayList<>(order);
        full.add(half.get(0));
        for (int i = 1; i < half.size(); i++) {
            full.add(half.get(i));
        }
        List<Segment> segments = new ArrayList<>();
        int pos = 0;
        for (int[] s : full) {
            segments.add(new Segment(pos, s[0], s[1] == 1));
            pos += s[0];
        }
        if (pos != n) {
            throw new IllegalStateException("bad partition");
        }
        return segments;
    }

    static List<Segment> corridors(List<Segment> segments) {
        List<Segment> out = new ArrayList<>();
        for (Segment s : segments) {
            if (s.corridor) {
                out.add(s);
            }
        }
        return out;
    }
}
