package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.SwapEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Step 5 of the turn: an attacker exchanges its square with the painter robot of its team it names. */
class SwapTest {

    @Test
    void attackerAndPainterExchangeTheirSquaresAndThePainterPaintsItsNewSquare() {
        GameState state = state("a.....d");
        command(state, 6, "SWAP 0");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(6, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(0, 0), state.getRobot(6).getPosition());
        assertEquals(1, result.getSwaps().size());
        SwapEvent swap = result.getSwaps().get(0);
        assertEquals(6, swap.getAttackerRobotId());
        assertEquals(0, swap.getPainterRobotId());
        assertEquals(Point.of(6, 0), swap.getAttackerFrom());
        assertEquals(Point.of(0, 0), swap.getPainterFrom());
        assertEquals("......0", row(state));
        assertEquals(Rules.SWAP_COOLDOWN, state.getRobot(6).getSwapCooldown());
    }

    @Test
    void swapIsResolvedAfterMovesAndDashes() {
        GameState state = state("a.......d.");
        command(state, 0, "MOVE RIGHT");
        command(state, 6, "SWAP 0");
        state.playTurn(1);
        assertEquals(Point.of(8, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(1, 0), state.getRobot(6).getPosition());
    }

    @Test
    void cooldownTiming() {
        GameState state = state("a.d");
        command(state, 6, "SWAP 0");
        state.playTurn(1);
        for (int turn = 2; turn <= Rules.SWAP_COOLDOWN + 1; turn++) {
            assertTrue(state.playTurn(turn).getSwaps().isEmpty(), "on cooldown at turn " + turn);
        }
        assertEquals(1, state.playTurn(Rules.SWAP_COOLDOWN + 2).getSwaps().size());
    }

    @Test
    void stunnedPainterCanBeSwappedButDoesNotPaint() {
        GameState state = state("a...d");
        state.getRobot(0).setStun(2);
        command(state, 6, "SWAP 0");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), state.getRobot(0).getPosition());
        assertTrue(result.getPaints().isEmpty());
    }

    @Test
    void stunnedAttackerDoesNotSwapAndKeepsItsCooldown() {
        GameState state = state("a...d");
        state.getRobot(6).setStun(1);
        command(state, 6, "SWAP 0");
        assertTrue(state.playTurn(1).getSwaps().isEmpty());
        assertEquals(0, state.getRobot(6).getSwapCooldown());
    }

    @Test
    void attackerLandingOnAnEnemyBombSetsItOff() {
        GameState state = state("a...d");
        addBomb(state, 1, Point.of(0, 0), Direction.UP);
        command(state, 6, "SWAP 0");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(6), result.getExplosions().get(0).getStunnedRobotIds());
        assertEquals(0, result.getExplosions().get(0).getSubStep());
    }

    @Test
    void twoAttackersSwapWithThePaintersTheyName() {
        // 2 robots per player: painter robots 0 ('a') and 1 ('b'), attacker robots 6 ('d') and 7 ('e')
        GameState state = state("a..d.e...b");
        command(state, 6, "SWAP 1");
        command(state, 7, "SWAP 0");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getSwaps().get(0).getPainterRobotId());
        assertEquals(0, result.getSwaps().get(1).getPainterRobotId());
        assertEquals(Point.of(5, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(3, 0), state.getRobot(1).getPosition());
        assertEquals(Point.of(9, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(0, 0), state.getRobot(7).getPosition());
    }

    @Test
    void idThatIsNotAnAllyPainterMovesNobodyButUsesTheCooldown() {
        // enemy painter, itself, its other attacker, enemy attacker, unknown ids
        for (int id : new int[] {3, 6, 7, 9, 42, -1, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            GameState state = state("a.A.d.e.D");
            command(state, 6, "SWAP " + id);
            TurnResult result = state.playTurn(1);
            assertTrue(result.getSwaps().isEmpty(), "SWAP " + id);
            assertEquals(Point.of(4, 0), state.getRobot(6).getPosition(), "SWAP " + id);
            assertEquals(Rules.SWAP_COOLDOWN, state.getRobot(6).getSwapCooldown(), "the swap was used: SWAP " + id);
        }
    }
}
