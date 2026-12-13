package com.codingame.game.model;

import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.action.ActionParser;
import org.junit.jupiter.api.Test;

/** Lab-only roles variant (RuleOptions.Roles): painters 0 and 1 ('a', 'A'), attackers 2 and 3 ('d', 'D'). */
class RolesVariantTest {

    private static RuleOptions roles(boolean stunnedPaints, boolean cancel) {
        return new RuleOptions(false, true, RuleOptions.ChargedShape.PLUS, false, 7,
                new RuleOptions.Roles(true, stunnedPaints, false, true, true, true, 4, 8, 10, 5, 3, 1, cancel));
    }

    private static GameState game(RuleOptions options, String... rows) {
        GameState state = state(rows);
        state.setOptions(options);
        return state;
    }

    private static void cmd(GameState state, int id, String text) {
        try {
            state.getRobot(id).setAction(ActionParser.parse(text, 99));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    @Test
    void painterPaintsItsSquareAfterMovingAndCannotBombOrPaint() {
        GameState s = game(roles(false, false), "a....", ".....", "....d");
        cmd(s, 0, "MOVE RIGHT");
        cmd(s, 6, "PAINT");
        s.playTurn(1);
        assertEquals('0', rows(s)[0].charAt(1), "painter paints where it stands after the move");
        assertEquals('.', rows(s)[2].charAt(4), "attackers cannot PAINT in A2");
        cmd(s, 0, "BOMB RIGHT");
        s.playTurn(2);
        assertTrue(s.getBombs().isEmpty(), "a painter never launches a bomb");
        assertEquals('0', rows(s)[0].charAt(1));
    }

    @Test
    void stunnedPainterPaintsOnlyInPb() {
        for (boolean pb : new boolean[] {false, true}) {
            GameState s = game(roles(pb, false), "a....", ".....", "....d");
            s.getRobot(0).setStun(2);
            s.playTurn(1);
            assertEquals(pb ? '0' : '.', rows(s)[0].charAt(0));
        }
    }

    @Test
    void dashMovesAndTacklesAnEnemyForOneTurn() {
        GameState s = game(roles(false, true), "......", "d..A..", "......");
        cmd(s, 6, "DASH RIGHT");
        s.playTurn(1);
        assertEquals(Point.of(2, 1), s.getRobot(6).getPosition(), "stops before the robot");
        assertEquals(1, s.getRobot(3).getStun(), "tackle stun is 1");
        assertEquals(4, s.getRobot(6).getDashCooldown());
        assertEquals('.', rows(s)[1].charAt(3), "a tackled painter does not paint this turn");
    }

    @Test
    void barrierBlocksForFiveTurnsThenGivesTheSquareBack() {
        GameState s = game(roles(false, false), "d.....", "......");
        s.paintSpawns();
        cmd(s, 6, "BARRIER RIGHT");
        s.playTurn(1);
        assertFalse(s.getBoard().isWalkable(Point.of(1, 0)));
        cmd(s, 6, "WAIT");
        for (int t = 2; t <= 5; t++) {
            s.playTurn(t);
            assertFalse(s.getBoard().isWalkable(Point.of(1, 0)), "turn " + t);
        }
        s.playTurn(6);
        assertTrue(s.getBoard().isWalkable(Point.of(1, 0)));
    }

    @Test
    void swapExchangesWithTheTeamPainter() {
        GameState s = game(roles(false, false), "a.....d");
        cmd(s, 6, "SWAP");
        s.playTurn(1);
        assertEquals(Point.of(6, 0), s.getRobot(0).getPosition());
        assertEquals(Point.of(0, 0), s.getRobot(6).getPosition());
        assertEquals(10, s.getRobot(6).getSwapCooldown());
    }

    @Test
    void defaultOptionsIgnoreTheKit() {
        GameState s = state("a....", ".....", "....d");
        cmd(s, 0, "MOVE RIGHT");
        s.playTurn(1);
        assertArrayEquals(new String[] {".....", ".....", "....."}, rows(s));
    }
}
