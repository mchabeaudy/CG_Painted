package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.DashEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Step 4 of the turn: attackers slide up to DASH_RANGE squares and tackle the enemy robot they stop
 * against; painters (league 2+) slide up to PAINTER_DASH_RANGE squares and paint their trail.
 */
class DashTest {

    private static DashEvent onlyDash(TurnResult result) {
        assertEquals(1, result.getDashes().size(), "dashes");
        return result.getDashes().get(0);
    }

    @Test
    void dashCoversUpToFourSquaresAndUsesTheCooldown() {
        GameState state = state("d.......");
        command(state, 6, "DASH RIGHT");
        DashEvent dash = onlyDash(state.playTurn(1));
        assertEquals(Point.of(Rules.DASH_RANGE, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(0, 0), dash.getFrom());
        assertEquals(Point.of(4, 0), dash.getTo());
        assertEquals(4, dash.getLength());
        assertEquals(Direction.RIGHT, dash.getDirection());
        assertFalse(dash.isTackle());
        assertEquals("........", row(state), "an attacker does not paint");
        assertEquals(Rules.DASH_COOLDOWN, state.getRobot(6).getDashCooldown());
    }

    @Test
    void cooldownTiming() {
        GameState state = state("d.........#");
        command(state, 6, "DASH RIGHT");
        state.playTurn(1);
        command(state, 6, "DASH LEFT");
        for (int turn = 2; turn <= Rules.DASH_COOLDOWN + 1; turn++) {
            assertEquals(Rules.DASH_COOLDOWN + 2 - turn, state.getRobot(6).getDashCooldown());
            assertTrue(state.playTurn(turn).getDashes().isEmpty(), "on cooldown at turn " + turn);
        }
        assertEquals(0, state.getRobot(6).getDashCooldown());
        assertEquals(1, state.playTurn(Rules.DASH_COOLDOWN + 2).getDashes().size());
    }

    @Test
    void dashStopsBeforeWallsAndTheEdgeAndAlwaysUsesTheCooldown() {
        GameState state = state("..d#..");
        command(state, 6, "DASH LEFT");
        state.playTurn(1);
        assertEquals(Point.of(0, 0), state.getRobot(6).getPosition());

        GameState blocked = state("..d#..");
        command(blocked, 6, "DASH RIGHT");
        DashEvent dash = onlyDash(blocked.playTurn(1));
        assertEquals(0, dash.getLength());
        assertEquals(Point.of(2, 0), blocked.getRobot(6).getPosition());
        assertEquals(Rules.DASH_COOLDOWN, blocked.getRobot(6).getDashCooldown());
    }

    @Test
    void dashIgnoresPortalsAndBombs() {
        GameState state = state("dP.P..");
        addBomb(state, 2, Point.of(2, 0), Direction.UP);
        command(state, 6, "DASH RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(4, 0), state.getRobot(6).getPosition());
    }

    @Test
    void tackledEnemyPainterIsStunnedOneTurnAndDoesNotPaint() {
        GameState state = state(
                "......",
                "d..A..",
                "......");
        command(state, 6, "DASH RIGHT");
        command(state, 3, "MOVE UP");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 1), state.getRobot(6).getPosition(), "the painter moved away first");
        assertEquals(DashEvent.NO_ROBOT, result.getDashes().get(0).getTackledRobotId());

        GameState tackle = state(
                "......",
                "d..A..",
                "......");
        command(tackle, 6, "DASH RIGHT");
        result = tackle.playTurn(1);
        DashEvent dash = onlyDash(result);
        assertEquals(Point.of(2, 1), dash.getTo(), "stops before the robot");
        assertEquals(3, dash.getTackledRobotId());
        assertEquals(List.of(3), result.getTackledRobotIds());
        assertEquals(Rules.TACKLE_STUN, tackle.getRobot(3).getStun());
        assertTrue(result.getPaints().isEmpty(), "a tackled painter does not paint this turn");
        assertEquals("......", rows(tackle)[1]);

        command(tackle, 3, "MOVE UP");
        result = tackle.playTurn(2);
        assertEquals(List.of(3), result.getStunnedRobotIds());
        assertEquals(Point.of(3, 1), tackle.getRobot(3).getPosition());
        assertTrue(result.getPaints().isEmpty());
        tackle.playTurn(3);
        assertEquals(Point.of(3, 0), tackle.getRobot(3).getPosition(), "free again after one turn");
        assertEquals('1', rows(tackle)[0].charAt(3));
    }

    @Test
    void tackledAttackerLaunchesAndSwapsNothingThisTurn() {
        GameState state = state("a.d.D.A");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "BOMB LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(9), result.getTackledRobotIds());
        assertTrue(result.getLaunches().isEmpty());
        assertEquals(Rules.TACKLE_STUN, state.getRobot(9).getStun());
        assertEquals(0, state.getRobot(9).getBombCooldown());

        GameState swap = state("a.d.D.A");
        command(swap, 6, "DASH RIGHT");
        command(swap, 9, "SWAP 3");
        result = swap.playTurn(1);
        assertTrue(result.getSwaps().isEmpty());
        assertEquals(0, swap.getRobot(9).getSwapCooldown());
    }

    @Test
    void dashStopsWithoutEffectAgainstATeammate() {
        GameState state = state("d..a.");
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), state.getRobot(6).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
        assertEquals(0, state.getRobot(0).getStun());
    }

    @Test
    void dashersEnteringTheSameSquareBothStop() {
        GameState state = state("d...D");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(1, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(3, 0), state.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty(), "nobody stood on the contested square");
    }

    @Test
    void dashersFacingEachOtherTackleEachOther() {
        GameState state = state("d.....D");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(4, 0), state.getRobot(9).getPosition());
        assertEquals(List.of(6, 9), result.getDashes().stream().map(DashEvent::getRobotId).toList());
        assertTrue(result.getTackledRobotIds().isEmpty(), "contested middle square: both stop, 2 apart");

        GameState close = state("d....D");
        command(close, 6, "DASH RIGHT");
        command(close, 9, "DASH LEFT");
        result = close.playTurn(1);
        assertEquals(List.of(9, 6), result.getTackledRobotIds());
        assertEquals(Rules.TACKLE_STUN, close.getRobot(6).getStun());
        assertEquals(Rules.TACKLE_STUN, close.getRobot(9).getStun());
    }

    @Test
    void tackledRobotHitByABombKeepsTheLongerStun() {
        GameState state = state("d.A..");
        addBomb(state, 2, Point.of(4, 0), Direction.LEFT);
        command(state, 6, "DASH RIGHT");
        state.playTurn(1);
        assertEquals(Rules.STUN_DURATION, state.getRobot(3).getStun());
    }

    @Test
    void painterDashCoversTwoSquaresPaintsTheTrailAndNeverTackles() {
        GameState state = state("a.....");
        command(state, 0, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(Rules.PAINTER_DASH_RANGE, 0), state.getRobot(0).getPosition());
        assertEquals(".00...", row(state), "the squares it slid through and the arrival square are painted");
        assertEquals(Rules.PAINTER_DASH_COOLDOWN, state.getRobot(0).getDashCooldown());
        assertEquals(Point.of(2, 0), onlyDash(result).getTo());

        GameState tackle = state("a.A...");
        command(tackle, 0, "DASH RIGHT");
        result = tackle.playTurn(1);
        assertEquals(Point.of(1, 0), tackle.getRobot(0).getPosition(), "stops before the robot");
        assertTrue(result.getTackledRobotIds().isEmpty(), "a painter dash does not tackle");
        assertEquals(0, tackle.getRobot(3).getStun());
    }

    @Test
    void painterDashStopsBeforeWallsAndKnockedOutPainterPaintsNothing() {
        GameState wall = state("a.#...");
        command(wall, 0, "DASH RIGHT");
        wall.playTurn(1);
        assertEquals(Point.of(1, 0), wall.getRobot(0).getPosition());
        assertEquals(".0#...", row(wall));

        GameState tackled = state("a..D");
        command(tackled, 0, "DASH RIGHT");
        command(tackled, 9, "DASH LEFT");
        TurnResult result = tackled.playTurn(1);
        assertEquals(List.of(0), result.getTackledRobotIds(), "the attacker's tackle wins: the painter slid one square, then was tackled");
        assertEquals("....", row(tackled), "a knocked out painter paints no trail either");
    }

    /** The painter 0 dashes right. */
    private static GameState painterDashesRight(String... map) {
        GameState state = state(map);
        command(state, 0, "DASH RIGHT");
        return state;
    }

    @Test
    void painterJumpsOverAWallAndDoesNotPaintIt() {
        GameState state = painterDashesRight("a#...");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), state.getRobot(0).getPosition(), "just behind the wall, no further");
        assertEquals(".#0..", row(state));
        assertEquals(Rules.PAINTER_DASH_COOLDOWN, state.getRobot(0).getDashCooldown());
        assertEquals(Point.of(2, 0), onlyDash(result).getTo());
    }

    @Test
    void painterDoesNotJumpOntoAWallARobotOrOutsideTheMap() {
        for (String map : List.of("a##..", "a#A..", "a#d..", "a#")) {
            GameState state = painterDashesRight(map);
            TurnResult result = state.playTurn(1);
            assertEquals(Point.of(0, 0), state.getRobot(0).getPosition(), map);
            assertTrue(result.getTackledRobotIds().isEmpty(), map);
            assertEquals(Rules.PAINTER_DASH_COOLDOWN, state.getRobot(0).getDashCooldown(), "the dash is used: " + map);
        }
    }

    @Test
    void attackerNeverCrossesAWall() {
        GameState state = state("d#A..");
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), state.getRobot(6).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
    }

    @Test
    void painterJumpEscapesAnAttackerTwoSquaresAwayButNotAnAdjacentOne() {
        GameState escape = painterDashesRight("D.a#..");
        command(escape, 9, "DASH RIGHT");
        assertTrue(escape.playTurn(1).getTackledRobotIds().isEmpty());
        assertEquals(Point.of(4, 0), escape.getRobot(0).getPosition());
        assertEquals(Point.of(2, 0), escape.getRobot(9).getPosition(), "the attacker stops before the wall");

        GameState side = painterDashesRight(
                "D....",
                "a#...");
        command(side, 9, "DASH DOWN");
        assertEquals(List.of(0), side.playTurn(1).getTackledRobotIds());
        assertEquals(Point.of(0, 1), side.getRobot(0).getPosition(), "tackled in the first sub-step: no jump");
    }

    @Test
    void contestedLandingSquareStopsBothRobots() {
        GameState state = painterDashesRight("a#.D.");
        command(state, 9, "DASH LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(3, 0), state.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
    }

    @Test
    void painterJumpsBehindARobotDashingAwayInTheSameDirection() {
        GameState state = painterDashesRight("a#d....");
        command(state, 6, "DASH RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(2, 0), state.getRobot(0).getPosition());
        assertEquals(Point.of(6, 0), state.getRobot(6).getPosition());
    }

    @Test
    void stunnedPainterCannotDash() {
        GameState state = state("a....");
        state.getRobot(0).setStun(1);
        command(state, 0, "DASH RIGHT");
        assertTrue(state.playTurn(1).getDashes().isEmpty());
        assertEquals(Point.of(0, 0), state.getRobot(0).getPosition());
    }

    @Test
    void dasherFollowsARobotDashingAwayInTheSameDirection() {
        // dash in file: the occupant of the next square leaves it during the sub-step, in the same direction
        GameState state = state("dD.....");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(5, 0), state.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
    }

    @Test
    void wholeFileOfDashersAdvancesTogether() {
        GameState state = state("adD.......");
        command(state, 0, "DASH RIGHT");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), state.getRobot(0).getPosition(), "the painter's range is 2");
        assertEquals(Point.of(5, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(6, 0), state.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
        assertEquals(".00.......", row(state), "the painter paints its trail");
    }

    @Test
    void fileStopsBehindALeaderBlockedByAWallAndTheChaserTacklesIt() {
        GameState state = state("edD#..");
        command(state, 7, "DASH RIGHT");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(0, 0), state.getRobot(7).getPosition());
        assertEquals(Point.of(1, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(2, 0), state.getRobot(9).getPosition());
        assertEquals(List.of(9), result.getTackledRobotIds(), "the leader stays: the attacker behind it tackles it");
    }

    @Test
    void followerStopsWhenItsLeaderIsContested() {
        GameState file = state("ad.D..");
        command(file, 0, "DASH RIGHT");
        command(file, 6, "DASH RIGHT");
        command(file, 9, "DASH LEFT");
        TurnResult result = file.playTurn(1);
        assertEquals(Point.of(1, 0), file.getRobot(6).getPosition(), "contested square: the leader stops");
        assertEquals(Point.of(0, 0), file.getRobot(0).getPosition(), "so its follower does not move");
        assertEquals(Point.of(3, 0), file.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
    }

    @Test
    void followerStopsWhenItsLeaderIsTackledFromTheSide() {
        GameState state = state(
                ".D...",
                "ad...",
                ".....");
        command(state, 0, "DASH RIGHT");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH DOWN");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(6), result.getTackledRobotIds());
        assertEquals(Point.of(1, 1), state.getRobot(6).getPosition(), "tackled: it does not move");
        assertEquals(Point.of(0, 1), state.getRobot(0).getPosition(), "its follower cannot enter its square");
        assertEquals(Point.of(1, 0), state.getRobot(9).getPosition());
    }

    @Test
    void tackledDasherStopsAtOnceAndTacklesNobodyAfterwards() {
        GameState state = state(
                "......",
                "dD....",
                "......",
                ".a....",
                "......");
        // D faces down and would slide 1 square then tackle the painter; d tackles it first
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH DOWN");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(9), result.getTackledRobotIds());
        assertEquals(Point.of(1, 1), state.getRobot(9).getPosition());
        assertEquals(Point.of(0, 1), state.getRobot(6).getPosition());
        assertEquals(0, state.getRobot(0).getStun());
    }

    @Test
    void headOnDashersOutOfRangeStopAdjacentWithoutTackling() {
        // 8 empty squares: each slides its 4 squares and they end side by side, no fifth sub-step
        GameState state = state("d........D");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH LEFT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), state.getRobot(6).getPosition());
        assertEquals(Point.of(5, 0), state.getRobot(9).getPosition());
        assertTrue(result.getTackledRobotIds().isEmpty());
    }

    @Test
    void tackleDoesNotShortenALongerStun() {
        GameState state = state("d.A..");
        state.getRobot(3).setStun(3);
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(3), result.getTackledRobotIds());
        assertEquals(2, state.getRobot(3).getStun(), "3 - 1 for this turn, then max(2, TACKLE_STUN)");
    }
}
