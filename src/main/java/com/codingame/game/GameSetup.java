package com.codingame.game;

import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.Symmetry;
import com.codingame.game.model.Board;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the initial game state from a generated map, and the input lines of the protocol
 * (docs/DESIGN.md section 5). Shared by the referee and the in-memory test tools.
 */
public final class GameSetup {

    private GameSetup() {
    }

    /** Initial state, spawn squares painted. Player p owns the robots p*k .. p*k+k-1. */
    public static GameState createState(GeneratedMap map, int robotsPerPlayer) {
        List<Robot> robots = new ArrayList<>();
        for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
            Direction facing = Rules.team(player) == 0 ? Direction.RIGHT : Direction.LEFT;
            List<Point> spawns = map.getSpawns().get(player);
            for (int i = 0; i < robotsPerPlayer; i++) {
                robots.add(new Robot(player * robotsPerPlayer + i, player, spawns.get(i), facing));
            }
        }
        List<Portal> portals = new ArrayList<>();
        for (Point[] pair : map.getPortalPairs()) {
            portals.add(new Portal(pair[0], pair[1]));
            portals.add(new Portal(pair[1], pair[0]));
        }
        GameState state = new GameState(new Board(map.getWalls()), robots, portals,
                map.getSymmetry() == Symmetry.ROTATE_180);
        state.paintSpawns();
        return state;
    }

    /** Initialization input of a player. */
    public static List<String> initialInput(GameState state, int player, int robotsPerPlayer) {
        List<String> lines = new ArrayList<>();
        lines.add(Integer.toString(player));
        lines.add(Integer.toString(Role.of(player).code()));
        lines.add(state.getBoard().getWidth() + " " + state.getBoard().getHeight());
        lines.add(Integer.toString(robotsPerPlayer));
        lines.add(Integer.toString(state.getPortals().size()));
        state.getPortals().forEach(portal -> lines.add(portal.toInputLine()));
        return lines;
    }

    /** Input of a player for one turn, relative to the reader. */
    public static List<String> turnInput(GameState state, int player, int turn) {
        List<String> lines = new ArrayList<>();
        int team = Rules.team(player);
        lines.add(Integer.toString(turn));
        lines.add(state.teamScore(team) + " " + state.teamScore(Rules.opposingTeam(team)));
        for (int y = 0; y < state.getBoard().getHeight(); y++) {
            lines.add(state.getBoard().rowFor(player, y));
        }
        lines.add(Integer.toString(state.getRobots().size()));
        state.getRobots().forEach(r -> lines.add(r.toInputLine(player)));
        lines.add(Integer.toString(state.getBombs().size()));
        state.getBombs().forEach(b -> lines.add(b.toInputLine(player)));
        return lines;
    }
}
