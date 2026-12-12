package com.codingame.game.map;

import com.codingame.game.model.Point;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Dev tool: prints ASCII maps of every style and optionally writes a PNG contact sheet.
 *
 * <pre>
 * mvn -q test-compile
 * java -cp target/classes:target/test-classes com.codingame.game.map.MapPreview [outDir] [seed]
 * </pre>
 *
 * Contact sheet: one row per style (plus a row of league 1 arenas), columns = league 2-3 and
 * league 3 sizes with both symmetries. Blue/orange discs = spawns of team 0/1 (with robot index),
 * purple rings = portals (same letter = linked pair).
 */
public final class MapPreview {

    static final MapSpec L1 = com.codingame.game.League.of(1).getMapSpec();
    static final MapSpec L2 = com.codingame.game.League.of(2).getMapSpec();
    static final MapSpec L4 = com.codingame.game.League.of(3).getMapSpec();

    private static final int CELL = 14;
    private static final int PAD = 12;
    private static final int CAPTION = 18;

    private MapPreview() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 0 && args[0].equals("--stats")) {
            stats(args.length > 1 ? Integer.parseInt(args[1]) : 1000);
            return;
        }
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 1;
        Random random = new Random(seed);
        List<List<GeneratedMap>> rows = new ArrayList<>();
        for (MapStyle style : MapStyle.values()) {
            List<GeneratedMap> row = new ArrayList<>();
            for (MapSpec spec : Arrays.asList(L2, L4)) {
                for (Symmetry symmetry : Symmetry.values()) {
                    row.add(generate(random, spec, style, symmetry));
                }
            }
            rows.add(row);
            System.out.println("=== " + style.getDisplayName());
            System.out.println(ascii(row.get(0)));
            System.out.println(ascii(row.get(3)));
        }
        List<GeneratedMap> arenas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            arenas.add(generate(random, L1, MapStyle.ARENA, Symmetry.values()[i % 2]));
        }
        rows.add(arenas);
        if (args.length > 0) {
            File dir = new File(args[0]);
            dir.mkdirs();
            File out = new File(dir, "contact-sheet-" + seed + ".png");
            ImageIO.write(sheet(rows), "png", out);
            System.out.println("wrote " + out.getAbsolutePath());
        }
    }

    /** Per style: share of drafts rejected, wall density range, generation time. */
    static void stats(int seeds) {
        for (MapSpec spec : Arrays.asList(L1, L2, L4)) {
            int before = MapGenerator.fallbackCount();
            int veryLong = 0;
            double longest = 0;
            double density = 0;
            for (int seed = 0; seed < seeds; seed++) {
                GeneratedMap map = MapGenerator.generate(new Random(seed * 0x9E3779B97F4A7C15L + 12345), spec);
                int run = Lanes.longestRun(map.getWalls());
                longest += run;
                veryLong += run >= 0.75 * Math.max(map.getWidth(), map.getHeight()) ? 1 : 0;
                int walls = 0;
                for (boolean[] row : map.getWalls()) {
                    for (boolean b : row) {
                        walls += b ? 1 : 0;
                    }
                }
                density += walls / (double) (map.getWidth() * map.getHeight());
            }
            System.out.printf("%dx%d..%dx%d: fallbacks %d/%d, avg longest run %.1f, very long lane %.0f%%, "
                    + "density %.1f%%%n", spec.minWidth, spec.minHeight, spec.maxWidth, spec.maxHeight,
                    MapGenerator.fallbackCount() - before, seeds, longest / seeds, 100.0 * veryLong / seeds,
                    100 * density / seeds);
        }
        for (MapStyle style : MapStyle.values()) {
            for (MapSpec spec : Arrays.asList(L1, L2, L4)) {
                if (spec == L1 && style != MapStyle.ARENA) {
                    continue;
                }
                int drafts = 0;
                int rejected = 0;
                double min = 1;
                double max = 0;
                double sum = 0;
                for (int seed = 0; seed < seeds; seed++) {
                    Random random = new Random(seed * 0x9E3779B97F4A7C15L + 7);
                    int width = spec.minWidth + 2 * random.nextInt((spec.maxWidth - spec.minWidth) / 2 + 1);
                    int height = spec.minHeight + random.nextInt(spec.maxHeight - spec.minHeight + 1);
                    Symmetry symmetry = random.nextBoolean() ? Symmetry.MIRROR_X : Symmetry.ROTATE_180;
                    MapGrid grid = new MapGrid(width, height, symmetry);
                    com.codingame.game.map.style.StyleBuilder.of(style).build(grid, random);
                    drafts++;
                    if (MapGenerator.finish(grid, random, spec, style, true) == null) {
                        rejected++;
                    }
                    double d = grid.wallDensity();
                    min = Math.min(min, d);
                    max = Math.max(max, d);
                    sum += d;
                }
                long t0 = System.nanoTime();
                for (int seed = 0; seed < seeds; seed++) {
                    int width = spec.minWidth + 2 * (seed % ((spec.maxWidth - spec.minWidth) / 2 + 1));
                    MapGenerator.generate(new Random(seed), spec, width, spec.maxHeight, style,
                            Symmetry.values()[seed % 2]);
                }
                double ms = (System.nanoTime() - t0) / 1e6 / seeds;
                System.out.printf("%-8s %dx%d  rejected %5.1f%%  density %4.1f-%4.1f avg %4.1f  %.2f ms/map%n",
                        style, spec.maxWidth, spec.maxHeight, 100.0 * rejected / drafts, 100 * min, 100 * max,
                        100 * sum / drafts, ms);
            }
        }
    }

    private static GeneratedMap generate(Random random, MapSpec spec, MapStyle style, Symmetry symmetry) {
        int width = spec.minWidth + 2 * random.nextInt((spec.maxWidth - spec.minWidth) / 2 + 1);
        int height = spec.minHeight + random.nextInt(spec.maxHeight - spec.minHeight + 1);
        return MapGenerator.generate(random, spec, width, height, style, symmetry);
    }

    /**
     * '#' wall, '.' free, spawns 'a'/'b' of player 0, 'A'/'B' of player 1, 'c'/'d' of player 2,
     * 'C'/'D' of player 3, digits = portals.
     */
    static String ascii(GeneratedMap map) {
        char[][] c = new char[map.getHeight()][map.getWidth()];
        for (int y = 0; y < map.getHeight(); y++) {
            for (int x = 0; x < map.getWidth(); x++) {
                c[y][x] = map.isWall(x, y) ? '#' : '.';
            }
        }
        for (int p = 0; p < 4; p++) {
            List<Point> spawns = map.getSpawns().get(p);
            for (int i = 0; i < spawns.size(); i++) {
                char base = (char) ((p % 2 == 0 ? 'a' : 'A') + (p / 2) * 2);
                c[spawns.get(i).getY()][spawns.get(i).getX()] = (char) (base + i);
            }
        }
        for (int i = 0; i < map.getPortalPairs().size(); i++) {
            for (Point p : map.getPortalPairs().get(i)) {
                c[p.getY()][p.getX()] = (char) ('1' + i);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(map.getStyle().getDisplayName()).append(' ').append(map.getSymmetry()).append(' ')
                .append(map.getWidth()).append('x').append(map.getHeight()).append('\n');
        for (char[] row : c) {
            sb.append(row).append('\n');
        }
        return sb.toString();
    }

    private static BufferedImage sheet(List<List<GeneratedMap>> rows) {
        int tileW = 27 * CELL + PAD;
        int tileH = 17 * CELL + PAD + CAPTION;
        int cols = rows.stream().mapToInt(List::size).max().orElse(1);
        BufferedImage img = new BufferedImage(cols * tileW + PAD, rows.size() * tileH + PAD,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(30, 30, 36));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).size(); c++) {
                draw(g, rows.get(r).get(c), PAD + c * tileW, PAD + r * tileH);
            }
        }
        g.dispose();
        return img;
    }

    private static void draw(Graphics2D g, GeneratedMap map, int ox, int oy) {
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        int walls = 0;
        for (boolean[] row : map.getWalls()) {
            for (boolean w : row) {
                walls += w ? 1 : 0;
            }
        }
        g.drawString(String.format("%s  %s  %dx%d  %d%%  portals %d", map.getStyle().getDisplayName(),
                map.getSymmetry() == Symmetry.MIRROR_X ? "mirror" : "rot180", map.getWidth(), map.getHeight(),
                Math.round(100.0 * walls / (map.getWidth() * map.getHeight())), map.getPortalPairs().size()),
                ox, oy + 12);
        int top = oy + CAPTION;
        for (int y = 0; y < map.getHeight(); y++) {
            for (int x = 0; x < map.getWidth(); x++) {
                g.setColor(map.isWall(x, y) ? new Color(70, 60, 80) : new Color(225, 222, 210));
                g.fillRect(ox + x * CELL, top + y * CELL, CELL, CELL);
                g.setColor(new Color(0, 0, 0, 25));
                g.drawRect(ox + x * CELL, top + y * CELL, CELL, CELL);
            }
        }
        // symmetry centre column
        g.setColor(new Color(255, 0, 0, 50));
        g.fillRect(ox + (map.getWidth() / 2) * CELL, top, CELL, map.getHeight() * CELL);
        Color[] colors = {new Color(40, 110, 230), new Color(240, 140, 30), new Color(60, 190, 230),
                new Color(250, 170, 50)};
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        for (int p = 0; p < 4; p++) {
            List<Point> spawns = map.getSpawns().get(p);
            for (int i = 0; i < spawns.size(); i++) {
                Point s = spawns.get(i);
                g.setColor(colors[p]);
                g.fillOval(ox + s.getX() * CELL + 1, top + s.getY() * CELL + 1, CELL - 2, CELL - 2);
                g.setColor(Color.WHITE);
                g.drawString(Integer.toString(i), ox + s.getX() * CELL + 4, top + s.getY() * CELL + 11);
            }
        }
        g.setStroke(new BasicStroke(2.5f));
        for (int i = 0; i < map.getPortalPairs().size(); i++) {
            for (Point p : map.getPortalPairs().get(i)) {
                g.setColor(new Color(160, 40, 200));
                g.drawOval(ox + p.getX() * CELL + 1, top + p.getY() * CELL + 1, CELL - 3, CELL - 3);
                g.drawString(Character.toString((char) ('A' + i)), ox + p.getX() * CELL + 4,
                        top + p.getY() * CELL + 11);
            }
        }
        g.setStroke(new BasicStroke(1f));
    }
}
