package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.Capture;
import com.codingame.game.model.event.SquareChange;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Step 7 of the turn: capture of enclosed areas. */
class CaptureTest {

    @Test
    void areaEnclosedByPaintIsCapturedWithTheOpponentPaintInside() {
        GameState state = state(
                ".........",
                ".00000...",
                ".0.1.0..A",
                ".00000...",
                "a........");
        TurnResult result = state.playTurn(1);
        assertArrayEquals(new String[]{
                ".........",
                ".00000...",
                ".00000..1",
                ".00000...",
                "0........"}, rows(state));
        assertEquals(1, result.getCaptures().size());
        Capture capture = result.getCaptures().get(0);
        assertEquals(0, capture.getPlayer());
        assertEquals(3, capture.getSize());
        assertEquals(3, result.capturedBy(0));
        assertEquals(0, result.capturedBy(1));
    }

    @Test
    void areaOfMaxCaptureSizeIsCaptured() {
        // 5 x 5 = 25 squares inside
        GameState state = state(
                "0000000...",
                "0.....0...",
                "0.....0...",
                "0.....0..A",
                "0.....0...",
                "0.....0...",
                "0000000...",
                "a.........");
        assertEquals(25, Rules.MAX_CAPTURE_SIZE);
        assertEquals(25, state.playTurn(1).capturedBy(0));
    }

    @Test
    void biggerAreasAreNotCaptured() {
        // 13 x 2 = 26 squares inside
        GameState state = state(
                "000000000000000..",
                "0.............0.A",
                "0.............0..",
                "000000000000000..",
                "a................");
        TurnResult result = state.playTurn(1);
        assertEquals(0, result.capturedBy(0));
        assertEquals(Cell.NEUTRAL, state.getBoard().get(Point.of(1, 1)));
    }

    @Test
    void wallsAndBoardEdgesAreBorders() {
        GameState state = state(
                "#..0.....",
                "#..0....A",
                "0000.....",
                "a........");
        state.playTurn(1);
        assertArrayEquals(new String[]{
                "#000.....",
                "#000....1",
                "0000.....",
                "0........"}, rows(state));
    }

    @Test
    void areaHoldingAnOpponentRobotIsNotCaptured() {
        // robot B keeps the outside from being captured too
        GameState state = state(
                ".......",
                ".000...",
                ".0A0..B",
                ".000...",
                "a......");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getCaptures().isEmpty());
        assertEquals(Cell.PLAYER1, state.getBoard().get(Point.of(2, 2)));
    }

    @Test
    void movingToCloseAnAreaCapturesIt() {
        GameState state = state(
                "....0....",
                "....0..A.",
                "0000.a...",
                ".........");
        command(state, 0, "MOVE LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(8, result.capturedBy(0));
        assertArrayEquals(new String[]{
                "00000....",
                "00000..1.",
                "00000....",
                "........."}, rows(state));
    }

    @Test
    void areaCapturedByBothPlayersKeepsItsColours() {
        GameState state = state("a01.01A");
        TurnResult result = state.playTurn(1);
        assertArrayEquals(new String[]{"000.111"}, rows(state));
        assertEquals(1, result.capturedBy(0));
        assertEquals(1, result.capturedBy(1));
    }

    @Test
    void capturedSquaresFlipInWavesFromThePaint() {
        GameState state = state(
                ".......",
                ".00000.",
                ".0...0.",
                ".0...0.",
                ".0...0.",
                ".00000.",
                "a.....A");
        Capture capture = state.playTurn(1).getCaptures().get(0);
        assertEquals(List.of(8, 1), capture.getWaves().stream().map(List::size).collect(Collectors.toList()));
        assertEquals(List.of(Point.of(3, 3)), capture.getWaves().get(1));
    }

    @Test
    void turnResultListsEverySquareThatChanged() {
        GameState state = state(
                ".......",
                ".000...",
                ".010..A",
                ".000...",
                "a......");
        List<SquareChange> changes = state.playTurn(1).getChanges();
        assertEquals(3, changes.size(), "the robots' squares and the captured one");
        SquareChange captured = changes.stream().filter(c -> c.getPoint().equals(Point.of(2, 2))).findFirst()
                .orElseThrow();
        assertEquals(Cell.PLAYER1, captured.getBefore());
        assertEquals(Cell.PLAYER0, captured.getAfter());
    }
}
