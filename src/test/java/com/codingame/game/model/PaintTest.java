package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.PaintEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Step 4 of the turn: PAINT, duo paint and simultaneous painting. */
class PaintTest {

    @Test
    void paintColoursTheRobotSquareAndReplacesEnemyPaint() {
        GameState state = state("a1..A");
        command(state, 0, "MOVE RIGHT");
        state.playTurn(1);
        assertEquals(".1...", row(state));
        command(state, 0, "PAINT");
        TurnResult result = state.playTurn(2);
        assertEquals(".0...", row(state));
        assertEquals(Point.of(1, 0), state.getRobot(0).getPosition());
        assertEquals(1, result.getPaints().size());
        PaintEvent paint = result.getPaints().get(0);
        assertEquals(0, paint.getRobotId());
        assertFalse(paint.isDuo());
        assertTrue(paint.isPainted());
    }

    @Test
    void paintOverAllyPaintTakesTheOwnColourAndKeepsTheTeamScore() {
        GameState state = state("a");
        state.getBoard().set(Point.of(0, 0), Cell.PLAYER2);
        assertEquals(1, state.teamScore(0));
        command(state, 0, "PAINT");
        state.playTurn(1);
        assertEquals("0", row(state));
        assertEquals(1, state.teamScore(0));
    }

    @Test
    void stunnedRobotsDoNotPaint() {
        GameState state = state("a..");
        state.getRobot(0).setStun(1);
        command(state, 0, "PAINT");
        assertTrue(state.playTurn(1).getPaints().isEmpty());
        assertEquals("...", row(state));
    }

    @Test
    void alliesPaintingSideBySidePaintALineOfFour() {
        GameState state = state("..ad..");
        command(state, 0, "PAINT");
        command(state, 6, "PAINT");
        TurnResult result = state.playTurn(1);
        assertEquals(".0022.", row(state));
        List<PaintEvent> duo = result.getPaints().stream().filter(PaintEvent::isDuo).toList();
        assertEquals(2, duo.size());
        assertEquals(Point.of(1, 0), duo.get(0).getPoint());
        assertEquals(6, duo.get(0).getPartnerRobotId());
        assertEquals(Point.of(4, 0), duo.get(1).getPoint());
        assertEquals(0, duo.get(1).getPartnerRobotId());
    }

    @Test
    void duoPaintWorksVerticallyAndSkipsWalls() {
        GameState state = state(
                "#",
                "D",
                "B",
                ".");
        command(state, 9, "PAINT");
        command(state, 4, "PAINT");
        state.playTurn(1);
        assertEquals("#", Boards.rows(state)[0]);
        assertEquals("3", Boards.rows(state)[1]);
        assertEquals("1", Boards.rows(state)[2]);
        assertEquals("1", Boards.rows(state)[3]);
    }

    @Test
    void noDuoForTwoRobotsOfTheSamePlayerOrForEnemies() {
        GameState state = state(".ab..A.");
        command(state, 0, "PAINT");
        command(state, 1, "PAINT");
        state.playTurn(1);
        assertEquals(".00....", row(state));

        GameState enemies = state(".aA..");
        command(enemies, 0, "PAINT");
        command(enemies, 3, "PAINT");
        enemies.playTurn(1);
        assertEquals(".01..", row(enemies));
    }

    @Test
    void noDuoWhenTheAllyDoesNotPaintOrIsStunned() {
        GameState state = state("..ad..");
        command(state, 0, "PAINT");
        state.playTurn(1);
        assertEquals("..0...", row(state));

        GameState stunned = state("..ad..");
        stunned.getRobot(6).setStun(1);
        command(stunned, 0, "PAINT");
        command(stunned, 6, "PAINT");
        stunned.playTurn(1);
        assertEquals("..0...", row(stunned));
    }

    @Test
    void robotWithSeveralPartnersAppliesEachPair() {
        GameState state = state(
                ".....",
                "..f..",
                ".dae.",
                ".....");
        for (int id : new int[] {0, 6, 7, 8}) {
            command(state, id, "PAINT");
        }
        state.playTurn(1);
        // a with d: (3,2) for a, (0,2) for d; a with e: (1,2) for a, (4,2) for e; a with f: (2,3) for a,
        // (2,0) for f. The squares of d and e are claimed by both allies: the lowest player wins.
        assertEquals(List.of("..2..", "..2..", "20002", "..0.."), List.of(Boards.rows(state)));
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
