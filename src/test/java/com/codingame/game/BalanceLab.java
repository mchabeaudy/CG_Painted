package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionParser;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.Board;
import com.codingame.game.model.Cell;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Dev tool: plays thousands of in-memory 2 vs 2 games between simple bots to measure how the rules
 * play out (margins, comebacks, map coverage, when the game is decided).
 *
 * <pre>
 * Usage: BalanceLab [games per league]
 * </pre>
 */
public final class BalanceLab {

    /** A bot skill profile. */
    static final class Profile {

        final String name;
        final double noise;
        final double enemyBonus;
        final boolean bombs;

        Profile(String name, double noise, double enemyBonus, boolean bombs) {
            this.name = name;
            this.noise = noise;
            this.enemyBonus = enemyBonus;
            this.bombs = bombs;
        }
    }

    static final Profile WEAK = new Profile("weak", 0.30, 0.0, false);
    static final Profile GREEDY = new Profile("greedy", 0.05, 1.0, false);
    static final Profile BOMBER = new Profile("bomber", 0.05, 1.0, true);

    /** Statistics of one game. */
    static final class GameStats {

        int[] finalScores = new int[2];
        int paintable;
        int leadChanges;
        int decidedTurn;
        int explosions;
        int neutralAtEnd;
    }

    private BalanceLab() {
    }

    public static void main(String[] args) {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 200;
        for (int level = 1; level <= League.LEAGUE_COUNT; level++) {
            League league = League.of(level);
            Profile strong = league.hasBombs() ? BOMBER : GREEDY;
            report(league, "mirror " + strong.name, games, strong, strong);
            report(league, strong.name + " vs weak", games, strong, WEAK);
        }
    }

    static void report(League league, String label, int games, Profile p0, Profile p1) {
        double margin = 0;
        double leadChanges = 0;
        double decided = 0;
        double explosions = 0;
        double neutral = 0;
        int wins0 = 0;
        int draws = 0;
        for (int g = 0; g < games; g++) {
            long seed = new Random(g * 7919L + league.getLevel()).nextLong();
            GameStats s = play(league, seed, p0, p1);
            margin += Math.abs(s.finalScores[0] - s.finalScores[1]) / (double) s.paintable;
            leadChanges += s.leadChanges;
            decided += s.decidedTurn;
            explosions += s.explosions;
            neutral += s.neutralAtEnd / (double) s.paintable;
            wins0 += s.finalScores[0] > s.finalScores[1] ? 1 : 0;
            draws += s.finalScores[0] == s.finalScores[1] ? 1 : 0;
        }
        System.out.printf("L%d %-18s team 0 wins %3.0f%% draws %2.0f%% | margin %4.1f%% | lead changes %4.1f"
                        + " | decided at turn %4.1f | explosions/game %4.1f | neutral left %4.1f%%%n",
                league.getLevel(), label, 100.0 * wins0 / games, 100.0 * draws / games, 100 * margin / games,
                leadChanges / games, decided / games, explosions / games, 100 * neutral / games);
    }

    /** Team 0 plays profile p0, team 1 plays p1. */
    static GameStats play(League league, long seed, Profile p0, Profile p1) {
        Random random = new Random(seed);
        GeneratedMap map = MapGenerator.generate(random, league.getMapSpec());
        GameState state = GameSetup.createState(map, league.getRobotsPerPlayer());
        Random botRandom = new Random(seed ^ 0x5DEECE66DL);
        Profile[] profiles = {p0, p1};

        GameStats stats = new GameStats();
        stats.paintable = state.getBoard().paintableCount();
        int leader = 0;
        for (int turn = 1; turn <= Rules.MAX_TURNS; turn++) {
            for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
                decide(state, player, profiles[Rules.team(player)], league, botRandom);
            }
            TurnResult result = state.playTurn(turn);
            stats.explosions += result.getExplosions().size();
            int diff = state.teamScore(0) - state.teamScore(1);
            int newLeader = Integer.signum(diff);
            if (newLeader != 0 && newLeader != leader) {
                if (leader != 0) {
                    stats.leadChanges++;
                }
                leader = newLeader;
                stats.decidedTurn = turn;
            }
        }
        stats.finalScores[0] = state.teamScore(0);
        stats.finalScores[1] = state.teamScore(1);
        stats.neutralAtEnd = stats.paintable - stats.finalScores[0] - stats.finalScores[1];
        return stats;
    }

    /** Greedy bot: bomb an enemy in line, paint its square, otherwise walk to the best square nearby. */
    static void decide(GameState state, int player, Profile profile, League league, Random random) {
        Board board = state.getBoard();
        Set<Point> claimed = new HashSet<>();
        for (Robot robot : state.robotsOf(player)) {
            String command = null;
            if (random.nextDouble() < profile.noise) {
                command = "MOVE " + Direction.values()[random.nextInt(4)];
            } else if (profile.bombs && league.hasBombs() && robot.getCooldown() == 0) {
                command = bombCommand(state, robot).orElse(null);
            }
            if (command == null && !board.get(robot.getPosition()).isOwnedByTeam(robot.getTeam())) {
                command = "PAINT";
            }
            if (command == null) {
                command = walkCommand(state, board, robot, profile, claimed);
            }
            try {
                robot.setAction(ActionParser.parse(command, league.getLevel()));
            } catch (Exception e) {
                throw new IllegalStateException(command, e);
            }
        }
    }

    private static Optional<String> bombCommand(GameState state, Robot robot) {
        for (Direction d : Direction.values()) {
            Point p = robot.getPosition();
            for (int i = 1; i <= 6; i++) {
                p = p.add(d);
                if (!state.getBoard().isWalkable(p)) {
                    break;
                }
                Robot hit = state.robotAt(p).orElse(null);
                if (hit != null) {
                    if (i >= 2 && hit.getTeam() != robot.getTeam() && !hit.isStunned()) {
                        return Optional.of("BOMB " + d);
                    }
                    break;
                }
            }
        }
        return Optional.empty();
    }

    private static String walkCommand(GameState state, Board board, Robot robot, Profile profile, Set<Point> claimed) {
        int w = board.getWidth();
        int h = board.getHeight();
        int[][] dist = new int[h][w];
        Direction[][] first = new Direction[h][w];
        for (int[] row : dist) {
            java.util.Arrays.fill(row, -1);
        }
        Point start = robot.getPosition();
        dist[start.getY()][start.getX()] = 0;
        ArrayDeque<Point> queue = new ArrayDeque<>();
        queue.add(start);
        Point best = null;
        double bestValue = 0;
        List<Direction> dirs = new ArrayList<>(List.of(Direction.values()));
        Collections.shuffle(dirs, new Random(robot.getId() * 31L + start.hashCode()));
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            for (Direction d : dirs) {
                Point n = p.add(d);
                if (!board.isWalkable(n) || dist[n.getY()][n.getX()] >= 0) {
                    continue;
                }
                if (state.robotAt(n).isPresent() && dist[p.getY()][p.getX()] == 0) {
                    continue;
                }
                dist[n.getY()][n.getX()] = dist[p.getY()][p.getX()] + 1;
                first[n.getY()][n.getX()] = p.equals(start) ? d : first[p.getY()][p.getX()];
                queue.add(n);
                Cell cell = board.get(n);
                double value = 0;
                if (!cell.isOwnedByTeam(robot.getTeam())) {
                    value = cell == Cell.NEUTRAL ? 1 : 1 + profile.enemyBonus;
                }
                if (value > 0 && !claimed.contains(n)) {
                    value /= dist[n.getY()][n.getX()] + 0.5;
                    if (value > bestValue) {
                        bestValue = value;
                        best = n;
                    }
                }
            }
        }
        if (best == null) {
            return "WAIT";
        }
        claimed.add(best);
        return "MOVE " + first[best.getY()][best.getX()];
    }
}
