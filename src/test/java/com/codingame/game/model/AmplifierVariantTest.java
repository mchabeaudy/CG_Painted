package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.Explosion;
import org.junit.jupiter.api.Test;

/** Lab-only amplifier variant ({@link RuleOptions}); the default rules are covered by BombTest. */
class AmplifierVariantTest {

    private static final RuleOptions V1 = new RuleOptions(true, false, RuleOptions.ChargedShape.PLUS, false, 7);
    private static final RuleOptions V2 = new RuleOptions(true, true, RuleOptions.ChargedShape.PLUS, false, 7);

    private static GameState launched(RuleOptions options, String... rows) {
        GameState state = state(rows);
        state.setOptions(options);
        command(state, 0, "BOMB RIGHT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        return state;
    }

    @Test
    void bombPassesThroughAnAllyChargedAndExplodesWithTheBigShapeOnTheEnemy() {
        GameState state = launched(V1,
                ".......",
                "a.d..A.",
                ".......");
        assertTrue(state.playTurn(2).getExplosions().isEmpty(), "no explosion on the ally");
        Bomb bomb = state.getBombs().get(0);
        assertEquals(1, bomb.getCharge());
        assertEquals(0, state.getRobot(6).getStun());
        state.playTurn(3); // x=4
        Explosion e = state.playTurn(4).getExplosions().get(0); // enters A at x=5
        assertEquals(Point.of(5, 1), e.getImpact());
        assertEquals(7, e.getCone().size());
        assertEquals(1, e.getStunnedRobotIds().size());
    }

    @Test
    void v1IgnoresTheBombCommandOfTheAllyButV2RedirectsIt() {
        GameState v1 = launched(V1, "a.d....", ".......", ".......");
        command(v1, 6, "BOMB DOWN");
        assertTrue(v1.playTurn(2).getRelays().isEmpty());
        assertEquals(2, v1.getBombs().size(), "the ally launched its own bomb");

        GameState v2 = launched(V2, "a.d....", ".......", ".......");
        command(v2, 6, "BOMB DOWN");
        assertEquals(1, v2.playTurn(2).getRelays().size());
        assertEquals(1, v2.getBombs().get(0).getCharge());
    }

    @Test
    void squareShapeAndDefaultUnchanged() {
        Board board = state(".....", ".....", ".....").getBoard();
        assertEquals(9, BombPhase.cone(board, Point.of(2, 1), Direction.RIGHT, 1, RuleOptions.ChargedShape.SQUARE)
                .size());
        GameState normal = launched(RuleOptions.DEFAULT, "a.d....");
        assertEquals(1, normal.playTurn(2).getExplosions().size(), "default rules: the ally is hit");
    }
}
