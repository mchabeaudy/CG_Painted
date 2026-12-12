package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.WakeUp;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Teams: wake-up (step 8) and crashes. */
class TeamTest {

    @Test
    void stunnedRobotNextToAnActiveAllyWakesUpFaster() {
        GameState state = state("ad...A");
        state.getRobot(0).setStun(2);
        TurnResult result = state.playTurn(1);
        assertEquals(0, state.getRobot(0).getStun(), "2 - 1 - 1 (wake-up)");
        assertEquals(1, result.getWakeUps().size());
        WakeUp wakeUp = result.getWakeUps().get(0);
        assertEquals(0, wakeUp.getRobotId());
        assertEquals(6, wakeUp.getHelperRobotId());

        GameState alone = state("a.d..A");
        alone.getRobot(0).setStun(2);
        assertTrue(alone.playTurn(1).getWakeUps().isEmpty());
        assertEquals(1, alone.getRobot(0).getStun());
    }

    @Test
    void wakeUpNeedsAnAllyThatIsNotStunnedAndNotAnEnemy() {
        GameState state = state("adA");
        state.getRobot(0).setStun(2);
        state.getRobot(6).setStun(2);
        state.playTurn(1);
        assertEquals(1, state.getRobot(0).getStun());
        assertEquals(1, state.getRobot(6).getStun());
    }

    @Test
    void robotHitThisTurnNextToAnAllyRecoversOneTurnEarlier() {
        GameState state = state(
                "a.A",
                "..D");
        command(state, 0, "BOMB RIGHT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        state.playTurn(2);
        assertEquals(Rules.STUN_DURATION - 1, state.getRobot(3).getStun());
    }

    @Test
    void crashRemovesTheRobotsButKeepsThePaint() {
        GameState state = state("aA.D11.");
        state.getBoard().set(Point.of(0, 0), Cell.PLAYER0);
        Crash crash = state.crash(1);
        assertEquals(1, crash.getPlayer());
        assertEquals(List.of(3), crash.getRobotIds());
        assertEquals(Point.of(1, 0), crash.getRobots().get(3));
        assertTrue(state.robotsOf(1).isEmpty());
        assertEquals(List.of(0, 9), state.getRobots().stream().map(Robot::getId).toList());
        assertEquals(2, state.teamScore(1), "the paint still counts for the team");

        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(crash.getPlayer()), result.getCrashes().stream().map(Crash::getPlayer).toList());
        assertEquals(Point.of(1, 0), state.getRobot(0).getPosition(), "removed robots are no longer obstacles");
        assertTrue(state.playTurn(2).getCrashes().isEmpty(), "a crash is reported once");
        assertEquals("0...11.", row(state));
    }
}
