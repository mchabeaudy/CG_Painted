package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.Explosion;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Step 6 (bomb pick up) and step 8 (bomb spawn) of the turn. */
class BombTest {

    @Test
    void robotPicksUpABombThatPaintsEverySquareAround() {
        GameState state = state(
                ".........",
                "....#....",
                ".........",
                "...a*....",
                ".........",
                ".........",
                "........A");
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertArrayEquals(new String[]{
                ".........",
                "....#....",
                "...000...",
                "..00000..",
                "...000...",
                "....0....",
                "........1"}, rows(state));
        assertEquals(1, result.getExplosions().size());
        Explosion explosion = result.getExplosions().get(0);
        assertEquals(Point.of(4, 3), explosion.getCenter());
        assertEquals(0, explosion.getPlayer());
        assertEquals(12, explosion.getArea().size(), "13 squares in the radius, one of them is a wall");
        assertEquals(Point.of(4, 3), explosion.getArea().get(0));
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void squaresReachedByBothPlayersBombsKeepTheirColour() {
        GameState state = state(
                ".........",
                ".........",
                ".........",
                "..a*.*A..",
                ".........",
                ".........",
                ".........");
        command(state, 0, "MOVE RIGHT");
        command(state, 3, "MOVE LEFT");
        state.playTurn(1);
        assertArrayEquals(new String[]{
                ".........",
                "...0.1...",
                "..00.11..",
                ".000.111.",
                "..00.11..",
                "...0.1...",
                "........."}, rows(state));
    }

    @Test
    void aPairOfSymmetricBombsAppearsEveryEightTurns() {
        GameState state = state(true,
                "aP.PA",
                ".....");
        for (int turn = 1; turn < Rules.BOMB_INTERVAL; turn++) {
            assertTrue(state.playTurn(turn).getSpawnedBombs().isEmpty());
        }
        List<Bomb> spawned = state.playTurn(Rules.BOMB_INTERVAL).getSpawnedBombs();
        assertEquals(2, spawned.size());
        Point first = spawned.get(0).getPosition();
        Point second = spawned.get(1).getPosition();
        assertEquals(Point.of(4 - first.getX(), first.getY()), second, "mirror image");
        // the only squares without robot or portal, off the central column
        assertEquals(1, first.getY());
        assertTrue(first.getX() != 2);
        assertEquals(spawned, state.getBombs());
    }

    @Test
    void bombsDoNotAppearWhenThereIsNoRoomForAPair() {
        GameState state = state(true,
                "a.....A",
                ".......");
        state.addBomb(Point.of(1, 1));
        state.addBomb(Point.of(5, 1));
        state.addBomb(Point.of(2, 1));
        assertTrue(state.playTurn(Rules.BOMB_INTERVAL).getSpawnedBombs().isEmpty());
        assertEquals(3, state.getBombs().size());
    }

    @Test
    void bombsAppearUpToTheMaximum() {
        GameState state = state(true,
                "a.....A",
                ".......");
        state.addBomb(Point.of(1, 1));
        state.addBomb(Point.of(5, 1));
        assertEquals(2, state.playTurn(2 * Rules.BOMB_INTERVAL).getSpawnedBombs().size());
        assertEquals(Rules.MAX_BOMBS, state.getBombs().size());
        assertEquals(Rules.MAX_BOMBS, state.getBombs().stream().map(Bomb::getPosition).distinct().count());
    }

    @Test
    void bombSpawnsAreDeterministic() {
        List<Point> first = spawnedPositions();
        assertEquals(first, spawnedPositions());
    }

    private static List<Point> spawnedPositions() {
        GameState state = state(true,
                "a........A",
                "..........",
                "..........");
        return state.playTurn(Rules.BOMB_INTERVAL).getSpawnedBombs().stream()
                .map(Bomb::getPosition).collect(Collectors.toList());
    }

    @Test
    void noBombsWithoutBombSpawning() {
        GameState state = state("a...A");
        assertTrue(state.playTurn(Rules.BOMB_INTERVAL).getSpawnedBombs().isEmpty());
    }
}
