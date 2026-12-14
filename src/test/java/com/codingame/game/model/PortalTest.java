package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.PortalJump;
import org.junit.jupiter.api.Test;

/** Step 3 of the turn: portals. */
class PortalTest {

    @Test
    void robotEnteringAPortalIsTransportedToTheLinkedOne() {
        GameState state = state(
                "aP...P.A",
                "........");
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(5, 0), state.getRobot(0).getPosition());
        assertEquals(1, result.getPortalJumps().size());
        PortalJump jump = result.getPortalJumps().get(0);
        assertEquals(0, jump.getRobotId());
        assertEquals(Point.of(1, 0), jump.getEntrance());
        assertEquals(Point.of(5, 0), jump.getExit());
        assertEquals(Cell.PLAYER0, state.getBoard().get(Point.of(5, 0)), "a painter paints its exit square");
        assertEquals(Cell.NEUTRAL, state.getBoard().get(Point.of(1, 0)), "not the entrance");
    }

    @Test
    void robotStaysOnTheEntranceWhenARobotStandsOnTheExit() {
        GameState state = state("aP...P.A");
        state.getRobot(3).setPosition(Point.of(5, 0));
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(1, 0), state.getRobot(0).getPosition());
        assertTrue(result.getPortalJumps().isEmpty());
    }

    @Test
    void robotsEnteringBothEndsAtOnceStayOnTheEntrances() {
        GameState state = state("aP...PA");
        command(state, 0, "MOVE RIGHT");
        command(state, 3, "MOVE LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(1, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(5, 0), state.getRobot(3).getPosition());
        assertTrue(result.getPortalJumps().isEmpty());
    }

    @Test
    void robotStandingOnAPortalIsNotTransportedAgain() {
        GameState state = state("aP...P.A");
        command(state, 0, "MOVE RIGHT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(Point.of(5, 0), state.getRobot(0).getPosition());
        assertTrue(result.getPortalJumps().isEmpty());
        command(state, 0, "MOVE RIGHT");
        state.playTurn(3);
        assertEquals(Point.of(6, 0), state.getRobot(0).getPosition());
    }

    @Test
    void portalInputLineGivesTheLinkedPortal() {
        assertEquals("1 2 7 2", new Portal(Point.of(1, 2), Point.of(7, 2)).toInputLine());
    }

    @Test
    void portalsWorkInBothDirections() {
        GameState state = state("P...Pa");
        command(state, 0, "MOVE LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), state.getRobot(0).getPosition());
        assertEquals(1, result.getPortalJumps().size());
    }

    @Test
    void dashEndingOnAPortalDoesNotTeleport() {
        GameState dash = state("a.P..P");
        command(dash, 0, "DASH RIGHT");
        assertTrue(dash.playTurn(1).getPortalJumps().isEmpty());
        assertEquals(Point.of(2, 0), dash.getRobot(0).getPosition());
    }
}
