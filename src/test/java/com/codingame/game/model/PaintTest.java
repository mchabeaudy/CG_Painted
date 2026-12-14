package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.PaintEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Steps 7 and 8 of the turn: painters paint their square at the end of every turn, all paint at once. */
class PaintTest {

    @Test
    void paintersPaintTheirSquareAfterMovingAndReplaceEnemyPaint() {
        GameState state = state("a1..A");
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(".0..1", row(state), "the square left is not painted, the new one is");
        assertEquals(List.of(0, 3), result.getPaints().stream().map(PaintEvent::getRobotId).toList());
        PaintEvent paint = result.getPaints().get(0);
        assertEquals(Point.of(1, 0), paint.getPoint());
        assertEquals(0, paint.getPlayer());
        assertTrue(paint.isPainted());

        command(state, 0, "WAIT");
        result = state.playTurn(2);
        assertEquals(".0..1", row(state));
        assertTrue(result.getPaints().stream().noneMatch(PaintEvent::isPainted), "already their colour");
    }

    @Test
    void attackersNeverPaint() {
        GameState state = state("d..D");
        command(state, 6, "MOVE RIGHT");
        assertTrue(state.playTurn(1).getPaints().isEmpty());
        assertEquals("....", row(state));
    }

    @Test
    void paintOverAllyPaintTakesTheOwnColourAndKeepsTheTeamScore() {
        GameState state = state("a");
        state.getBoard().set(Point.of(0, 0), Cell.PLAYER2);
        assertEquals(1, state.teamScore(0));
        state.playTurn(1);
        assertEquals("0", row(state));
        assertEquals(1, state.teamScore(0));
    }

    @Test
    void painterStunnedAtTheStartOfTheTurnDoesNotPaint() {
        GameState state = state("a..");
        state.getRobot(0).setStun(1);
        assertTrue(state.playTurn(1).getPaints().isEmpty());
        assertEquals("...", row(state));
        state.playTurn(2);
        assertEquals("0..", row(state), "it paints again once the stun is over");
    }

    @Test
    void painterHitByAnExplosionDoesNotPaintThatTurn() {
        GameState state = state("a....");
        addBomb(state, 3, Point.of(2, 0), Direction.LEFT);
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(0), result.getExplosions().get(0).getStunnedRobotIds());
        assertTrue(result.getPaints().isEmpty());
        assertEquals("33...", row(state), "the cone takes the painter's square");
    }

    @Test
    void allyConflictsGoToTheLowestPlayerAndEnemyConflictsKeepTheColour() {
        Board board = new Board(new boolean[1][2]);
        board.set(Point.of(1, 0), Cell.PLAYER3);
        PaintBatch batch = new PaintBatch();
        batch.claim(Point.of(0, 0), 2);
        batch.claim(Point.of(0, 0), 0);
        batch.claim(Point.of(1, 0), 0);
        batch.claim(Point.of(1, 0), 1);
        batch.claim(Point.of(1, 0), 2);
        batch.applyTo(board);
        assertEquals(Cell.PLAYER0, board.get(Point.of(0, 0)));
        assertEquals(Cell.PLAYER3, board.get(Point.of(1, 0)));
    }

    @Test
    void teamScoreCountsBothPlayers() {
        GameState state = state("0123.0#");
        assertEquals(3, state.teamScore(0));
        assertEquals(2, state.teamScore(1));
        assertEquals(2, state.score(0));
    }
}
