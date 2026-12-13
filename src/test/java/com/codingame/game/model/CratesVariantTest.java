package com.codingame.game.model;

import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.action.ActionParser;
import org.junit.jupiter.api.Test;

/** Lab-only crates variant (RuleOptions.Roles.Crates): painters 'a' 'A', attackers 'd' 'D'. */
class CratesVariantTest {

    private static GameState game(int hp, String... rows) {
        GameState state = state(rows);
        state.setOptions(new RuleOptions(false, true, RuleOptions.ChargedShape.PLUS, false, 7,
                new RuleOptions.Roles(true, false, false, true, false, true, 3, 6, 6, 8, 4, 1, true,
                        new RuleOptions.Roles.Crates(true, hp, true))));
        return state;
    }

    private static void cmd(GameState state, int id, String text) {
        try {
            state.getRobot(id).setAction(ActionParser.parse(text, 99));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static int hp(GameState s, int x, int y) {
        return s.crates().stream().filter(c -> c[0] == x && c[1] == y).mapToInt(c -> c[2]).findFirst().orElse(0);
    }

    @Test
    void attackerPushesAndFollowsPainterCannotPush() {
        GameState s = game(3, "d...a", ".....", "....D");
        s.placeCrate(Point.of(1, 0), 3);
        s.placeCrate(Point.of(3, 0), 3);
        cmd(s, 6, "MOVE RIGHT"); // pushes the crate at (1,0) to (2,0), then walks into (1,0)
        cmd(s, 0, "MOVE LEFT");  // painter against the crate at (3,0): blocked
        s.playTurn(1);
        assertEquals(3, hp(s, 2, 0));
        assertEquals(3, hp(s, 3, 0));
        assertEquals(Point.of(1, 0), s.getRobot(6).getPosition());
        assertEquals(Point.of(4, 0), s.getRobot(0).getPosition());
        assertEquals('#', rows(s)[0].charAt(2));
    }

    @Test
    void pushBlockedByCrateWallOrRobotAndConflicts() {
        GameState s = game(3, "d.#.a", ".....", "....D");
        s.placeCrate(Point.of(1, 0), 3);
        cmd(s, 6, "MOVE RIGHT"); // behind is a wall
        s.playTurn(1);
        assertEquals(1, s.crates().size());
        assertEquals(Point.of(0, 0), s.getRobot(6).getPosition());

        GameState t = game(3, "..d..", ".....", "..D..");
        t.placeCrate(Point.of(2, 1), 3);
        cmd(t, 6, "MOVE DOWN");
        cmd(t, 9, "MOVE UP"); // same crate pushed from both sides: nobody moves
        t.playTurn(1);
        assertEquals(3, hp(t, 2, 1));
        assertEquals(Point.of(2, 0), t.getRobot(6).getPosition());
    }

    @Test
    void hitBombAndDashDamageAndDestroyFreesTheSquare() {
        GameState s = game(2, "d.....", "......", "a....D");
        s.placeCrate(Point.of(1, 0), 2);
        cmd(s, 6, "HIT RIGHT");
        s.playTurn(1);
        assertEquals(1, hp(s, 1, 0));
        cmd(s, 6, "BOMB RIGHT"); // the bomb explodes against the crate
        s.playTurn(2);
        cmd(s, 6, "WAIT");
        s.playTurn(3);
        assertEquals(0, s.crates().size());
        assertTrue(s.getBoard().isWalkable(Point.of(1, 0)));
        assertEquals(1, s.roleReport().crateDamage.size());

        GameState t = game(3, "d.....", "......", "a....D");
        t.placeCrate(Point.of(2, 0), 3);
        cmd(t, 6, "DASH RIGHT");
        t.playTurn(1);
        assertEquals(2, hp(t, 2, 0));
        assertEquals(Point.of(1, 0), t.getRobot(6).getPosition());
    }

    @Test
    void paintersCannotHit() {
        GameState s = game(3, "a....", ".....", "....D");
        s.placeCrate(Point.of(1, 0), 3);
        cmd(s, 0, "HIT RIGHT");
        s.playTurn(1);
        assertEquals(3, hp(s, 1, 0));
    }
}
