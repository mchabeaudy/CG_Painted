package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.Crash;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Roles of the seats, crashes, and team rules that span several steps. */
class TeamTest {

    @Test
    void playersZeroAndOneArePaintersTwoAndThreeAttackers() {
        assertEquals(Role.PAINTER, Role.of(0));
        assertEquals(Role.PAINTER, Role.of(1));
        assertEquals(Role.ATTACKER, Role.of(2));
        assertEquals(Role.ATTACKER, Role.of(3));
        GameState state = state("adAD");
        assertTrue(state.getRobot(0).isPainter());
        assertTrue(state.getRobot(3).isPainter());
        assertEquals(Role.ATTACKER, state.getRobot(6).getRole());
        assertEquals(Role.ATTACKER, state.getRobot(9).getRole());
    }

    @Test
    void stunIsNotShortenedByAnAdjacentTeammate() {
        GameState state = state("ad...A");
        state.getRobot(0).setStun(2);
        state.playTurn(1);
        assertEquals(1, state.getRobot(0).getStun());
    }

    @Test
    void crashRemovesTheRobotsButKeepsThePaint() {
        GameState state = state("dA.D11.");
        state.getBoard().set(Point.of(0, 0), Cell.PLAYER0);
        Crash crash = state.crash(1);
        assertEquals(1, crash.getPlayer());
        assertEquals(List.of(3), crash.getRobotIds());
        assertEquals(Point.of(1, 0), crash.getRobots().get(3));
        assertTrue(state.robotsOf(1).isEmpty());
        assertEquals(List.of(6, 9), state.getRobots().stream().map(Robot::getId).toList());
        assertEquals(2, state.teamScore(1), "the paint still counts for the team");

        command(state, 6, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(crash.getPlayer()), result.getCrashes().stream().map(Crash::getPlayer).toList());
        assertEquals(Point.of(1, 0), state.getRobot(6).getPosition(), "removed robots are no longer obstacles");
        assertTrue(state.playTurn(2).getCrashes().isEmpty(), "a crash is reported once");
        assertEquals("0...11.", row(state));
    }

    @Test
    void swapWithACrashedPainterDoesNothing() {
        GameState state = state("a..d");
        state.crash(0);
        command(state, 6, "SWAP 0");
        assertTrue(state.playTurn(1).getSwaps().isEmpty());
        assertEquals(Point.of(3, 0), state.getRobot(6).getPosition());
    }
}
