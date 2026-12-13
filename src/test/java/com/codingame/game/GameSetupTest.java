package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Initial state and protocol lines for the 4 players. */
class GameSetupTest {

    private static GameState state(int level, long seed) {
        League league = League.of(level);
        GeneratedMap map = MapGenerator.generate(new Random(seed), league.getMapSpec());
        return GameSetup.createState(map, league.getRobotsPerPlayer());
    }

    @Test
    void everyPlayerGetsItsRobotsWithConsecutiveIds() {
        GameState state = state(3, 5);
        assertEquals(8, state.getRobots().size());
        for (Robot robot : state.getRobots()) {
            assertEquals(robot.getId() / 2, robot.getOwner());
        }
        assertEquals(4, state.teamScore(0), "spawns are painted");
        assertEquals(4, state.teamScore(1));
        assertEquals(2, state.score(3));
    }

    @Test
    void initialInput() {
        GameState state = state(2, 7);
        List<String> lines = GameSetup.initialInput(state, 3, 1);
        assertEquals("3", lines.get(0));
        assertEquals("1", lines.get(1), "player 3 is an attacker");
        assertEquals(state.getBoard().getWidth() + " " + state.getBoard().getHeight(), lines.get(2));
        assertEquals("1", lines.get(3));
        assertEquals(state.getPortals().size(), Integer.parseInt(lines.get(4)));
        assertEquals(5 + state.getPortals().size(), lines.size());
        assertEquals("0", GameSetup.initialInput(state, 1, 1).get(1), "player 1 is a painter");
    }

    @Test
    void turnInputIsRelativeToEachReader() {
        GameState state = state(3, 11);
        state.addBomb(1, state.getRobot(2).getPosition(), Direction.UP, Rules.NO_FUSE);
        int height = state.getBoard().getHeight();
        for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
            List<String> lines = GameSetup.turnInput(state, player, 4);
            assertEquals("4", lines.get(0));
            assertEquals("4 4", lines.get(1), "team scores");
            String spawnRow = lines.get(2 + state.getRobot(player * 2).getPosition().getY());
            assertEquals('0', spawnRow.charAt(state.getRobot(player * 2).getPosition().getX()), "own spawn");
            assertEquals("8", lines.get(2 + height));
            for (int i = 0; i < 8; i++) {
                String[] robot = lines.get(3 + height + i).split(" ");
                assertEquals(8, robot.length, "id owner x y stun bombCooldown dashCooldown swapCooldown");
                assertEquals(String.valueOf(Rules.relativeOwner(player, i / 2)), robot[1]);
            }
            assertEquals("1", lines.get(11 + height));
            String bomb = lines.get(12 + height);
            assertTrue(bomb.endsWith(" U -1"), bomb);
            assertEquals(String.valueOf(Rules.relativeOwner(player, 1)), bomb.split(" ")[1]);
            assertEquals(13 + height, lines.size());
        }
    }
}
