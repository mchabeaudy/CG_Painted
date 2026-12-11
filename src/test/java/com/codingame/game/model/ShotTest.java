package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.ShotEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Step 4 (shots) and step 9 (cooldown and stun timers) of the turn. */
class ShotTest {

    private static ShotEvent shotOf(TurnResult result, int robotId) {
        return result.getShots().stream().filter(s -> s.getRobotId() == robotId).findFirst().orElseThrow();
    }

    @Test
    void shotPaintsUpToItsRange() {
        GameState state = state("a......A");
        command(state, 0, "SHOOT RIGHT");
        ShotEvent shot = shotOf(state.playTurn(1), 0);
        assertEquals(List.of(Point.of(1, 0), Point.of(2, 0), Point.of(3, 0), Point.of(4, 0)), shot.getPath());
        assertEquals(shot.getPath(), shot.getPainted());
        assertFalse(shot.hasHitRobot());
        assertArrayEquals(new String[]{"00000..1"}, rows(state));
    }

    @Test
    void shotStopsBeforeAWallOrTheEdge() {
        GameState state = state("a..#..A");
        command(state, 0, "SHOOT RIGHT");
        assertEquals(List.of(Point.of(1, 0), Point.of(2, 0)), shotOf(state.playTurn(1), 0).getPath());

        GameState edge = state("a..A");
        command(edge, 0, "SHOOT LEFT");
        ShotEvent shot = shotOf(edge.playTurn(1), 0);
        assertTrue(shot.getPath().isEmpty());
        assertEquals(Rules.SHOOT_COOLDOWN, edge.getRobot(0).getCooldown(), "an empty shot is still a shot");
    }

    @Test
    void shotStopsOnTheFirstRobotAndStunsAnEnemy() {
        GameState state = state("a.AB...");
        command(state, 0, "SHOOT RIGHT");
        ShotEvent shot = shotOf(state.playTurn(1), 0);
        assertEquals(List.of(Point.of(1, 0), Point.of(2, 0)), shot.getPath());
        assertEquals(3, shot.getHitRobotId());
        assertTrue(shot.isStun());
        assertEquals(Rules.STUN_DURATION, state.getRobot(3).getStun());
        assertEquals(0, state.getRobot(4).getStun());
    }

    @Test
    void shotOnAFriendlyRobotDoesNotStunIt() {
        GameState state = state("ab...A");
        command(state, 0, "SHOOT RIGHT");
        ShotEvent shot = shotOf(state.playTurn(1), 0);
        assertEquals(1, shot.getHitRobotId());
        assertFalse(shot.isStun());
        assertEquals(0, state.getRobot(1).getStun());
    }

    @Test
    void squaresPaintedByBothPlayersKeepTheirColour() {
        GameState state = state(
                "a.1.A",
                ".....");
        command(state, 0, "SHOOT RIGHT");
        command(state, 3, "SHOOT LEFT");
        TurnResult result = state.playTurn(1);
        assertArrayEquals(new String[]{"0.1.1", "....."}, rows(state));
        assertTrue(shotOf(result, 0).getPainted().contains(Point.of(4, 0)));
        assertEquals(Rules.STUN_DURATION, state.getRobot(0).getStun(), "both robots are hit");
        assertEquals(Rules.STUN_DURATION, state.getRobot(3).getStun());
    }

    @Test
    void shotsStartFromThePositionsAfterMovement() {
        GameState state = state("a....A");
        command(state, 0, "MOVE RIGHT");
        command(state, 3, "SHOOT LEFT");
        assertEquals(0, shotOf(state.playTurn(1), 3).getHitRobotId());
    }

    @Test
    void shootingNeedsAZeroCooldown() {
        GameState state = state("a......A");
        command(state, 0, "SHOOT RIGHT");
        state.playTurn(1);
        for (int turn = 2; turn <= 6; turn++) {
            assertEquals(Rules.SHOOT_COOLDOWN + 2 - turn, state.getRobot(0).getCooldown(), "turn " + turn);
            assertTrue(state.playTurn(turn).getShots().isEmpty(), "turn " + turn);
        }
        assertEquals(0, state.getRobot(0).getCooldown());
        assertEquals(1, state.playTurn(7).getShots().size());
        assertEquals(Rules.SHOOT_COOLDOWN, state.getRobot(0).getCooldown());
    }

    @Test
    void robotHitOnTurnTIgnoresItsCommandsOnTheNextTwoTurns() {
        GameState state = state("a...A.");
        command(state, 0, "SHOOT RIGHT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        command(state, 3, "MOVE RIGHT");
        for (int turn = 2; turn <= 3; turn++) {
            TurnResult result = state.playTurn(turn);
            assertEquals(List.of(3), result.getStunnedRobotIds(), "turn " + turn);
            assertEquals(Point.of(4, 0), state.getRobot(3).getPosition());
        }
        assertEquals(0, state.getRobot(3).getStun());
        state.playTurn(4);
        assertEquals(Point.of(5, 0), state.getRobot(3).getPosition());
    }

    @Test
    void stunnedRobotsCannotShoot() {
        GameState state = state("a...A");
        state.getRobot(0).setStun(1);
        command(state, 0, "SHOOT RIGHT");
        assertTrue(state.playTurn(1).getShots().isEmpty());
        assertEquals(0, state.getRobot(0).getCooldown());
    }

    @Test
    void hittingAStunnedRobotResetsItsStun() {
        GameState state = state("a...A");
        state.getRobot(3).setStun(1);
        command(state, 0, "SHOOT RIGHT");
        state.playTurn(1);
        assertEquals(Rules.STUN_DURATION, state.getRobot(3).getStun());
    }

    @Test
    void stunnedRobotsStillPaintTheirSquare() {
        GameState state = state("a...A");
        state.getRobot(3).setStun(2);
        TurnResult result = state.playTurn(1);
        assertTrue(result.getRobotPaint().contains(Point.of(4, 0)));
        assertEquals(1, state.getRobot(3).getStun());
    }
}
