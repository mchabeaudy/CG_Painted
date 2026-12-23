package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.Explosion;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Step 6 of the turn: rolling bombs, launches, explosions and stuns (bombs are launched by attackers 'd', 'D'). */
class BombTest {

    private static Bomb onlyBomb(GameState state) {
        assertEquals(1, state.getBombs().size(), "bombs");
        return state.getBombs().get(0);
    }

    private static Explosion onlyExplosion(TurnResult result) {
        assertEquals(1, result.getExplosions().size(), "explosions");
        return result.getExplosions().get(0);
    }

    /** Robot 6 (attacker 'd' of player 2) launches a bomb on turn 1; every robot then waits. */
    private static GameState launched(String command, String... rows) {
        GameState state = state(rows);
        command(state, 6, command);
        state.playTurn(1);
        command(state, 6, "WAIT");
        return state;
    }

    // ------------------------------------------------------------------ launch and rolling

    @Test
    void newBombStaysOnItsLaunchSquareAndRollsTwoSquaresPerTurnFromTheNextTurn() {
        GameState state = state("d.......");
        command(state, 6, "BOMB RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getLaunches().size());
        assertEquals(6, result.getLaunches().get(0).getRobotId());
        assertTrue(result.getBombMoves().isEmpty(), "a new bomb does not move on its launch turn");
        Bomb bomb = onlyBomb(state);
        assertEquals(Point.of(0, 0), bomb.getPosition());
        assertEquals(2, bomb.getOwner());
        assertEquals(Direction.RIGHT, bomb.getDirection());
        assertEquals(Point.of(0, 0), state.getRobot(6).getPosition(), "BOMB takes the whole turn");
        assertEquals(Rules.BOMB_COOLDOWN, state.getRobot(6).getBombCooldown());

        command(state, 6, "WAIT");
        result = state.playTurn(2);
        assertTrue(result.getExplosions().isEmpty(), "a bomb resting on its launcher does not explode");
        assertEquals(List.of(Point.of(1, 0), Point.of(2, 0)),
                result.getBombMoves().stream().map(BombMove::getTo).toList());
        assertEquals(List.of(1, 2), result.getBombMoves().stream().map(BombMove::getSubStep).toList());
        assertEquals(Point.of(2, 0), onlyBomb(state).getPosition());
        state.playTurn(3);
        assertEquals(Point.of(4, 0), onlyBomb(state).getPosition());
        assertEquals("........", row(state), "a rolling bomb does not paint");
    }

    @Test
    void cooldownTiming() {
        GameState state = state("d.......");
        command(state, 6, "BOMB RIGHT");
        state.playTurn(1);
        int ready = Rules.BOMB_COOLDOWN + 2;
        for (int turn = 2; turn < ready; turn++) {
            assertEquals(ready - turn, state.getRobot(6).getBombCooldown());
            command(state, 6, "BOMB LEFT");
            assertTrue(state.playTurn(turn).getLaunches().isEmpty(), "on cooldown at turn " + turn);
        }
        assertEquals(0, state.getRobot(6).getBombCooldown());
        command(state, 6, "BOMB DOWN");
        assertEquals(1, state.playTurn(ready).getLaunches().size());
    }

    @Test
    void stunnedRobotsDoNotLaunch() {
        GameState state = state("d....");
        state.getRobot(6).setStun(1);
        command(state, 6, "BOMB RIGHT");
        assertTrue(state.playTurn(1).getLaunches().isEmpty());
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void bombEnteringAPortalExitsFromTheLinkedPortalWithTheSameDirectionAndOneSquareOfFuse() {
        GameState state = launched("BOMB RIGHT 5", "dP...P..");
        TurnResult result = state.playTurn(2);
        Bomb bomb = onlyBomb(state);
        assertEquals(Point.of(6, 0), bomb.getPosition(), "jumped to 5 in sub-step 1, rolled to 6 in sub-step 2");
        assertEquals(Direction.RIGHT, bomb.getDirection());
        assertEquals(3, bomb.getFuse(), "the jump counts as a single square");
        BombMove jump = result.getBombMoves(1).get(0);
        assertEquals(Point.of(1, 0), jump.getEntry());
        assertEquals(Point.of(5, 0), jump.getTo());
        assertNull(result.getBombMoves(2).get(0).getEntry());
    }

    @Test
    void bombLaunchedOnAPortalDoesNotJumpAtLaunchAndAnExitBombDoesNotJumpBack() {
        GameState state = state("dP.....P");
        state.getRobot(6).setPosition(Point.of(1, 0));
        command(state, 6, "BOMB RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(1, 0), onlyBomb(state).getPosition());
        command(state, 6, "WAIT");
        state.playTurn(2);
        assertEquals(Point.of(3, 0), onlyBomb(state).getPosition(), "rolls away from the portal it was launched on");
    }

    @Test
    void bombExplodesOnThePortalExitWhenARobotStandsThere() {
        GameState state = state("dP..DP..");
        state.getRobot(9).setPosition(Point.of(5, 0));
        addBomb(state, 2, Point.of(0, 0), Direction.RIGHT);
        TurnResult result = state.playTurn(1);
        Explosion explosion = onlyExplosion(result);
        assertEquals(Point.of(5, 0), explosion.getImpact());
        assertEquals(Explosion.Cause.ROBOT, explosion.getCause());
        assertEquals(1, explosion.getSubStep());
        assertEquals(List.of(9), explosion.getStunnedRobotIds());
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void bombEnteringAPortalWhoseExitHoldsAnotherBombCollidesThere() {
        GameState state = state("dP...P..", "########");
        addBomb(state, 2, Point.of(0, 0), Direction.RIGHT);
        addBomb(state, 3, Point.of(5, 0), Direction.DOWN);
        TurnResult result = state.playTurn(1);
        assertEquals(2, result.getExplosions().size());
        Explosion explosion = result.getExplosions().stream()
                .filter(e -> e.getCause() == Explosion.Cause.BOMB).findFirst().orElseThrow();
        assertEquals(Point.of(5, 0), explosion.getImpact());
    }

    @Test
    void bombEnteringAPortalWhoseExitBombRollsAwayDoesNotCollide() {
        GameState state = state("dP...P....");
        addBomb(state, 2, Point.of(0, 0), Direction.RIGHT);
        addBomb(state, 3, Point.of(5, 0), Direction.RIGHT);
        TurnResult result = state.playTurn(1);
        assertTrue(result.getExplosions().isEmpty());
        assertEquals(List.of(6, 7), state.getBombs().stream().map(b -> b.getPosition().getX()).sorted().toList());
    }

    @Test
    void bombOfACrashedPlayerKeepsRolling() {
        GameState state = launched("BOMB RIGHT", "d.....");
        state.crash(2);
        state.playTurn(2);
        assertEquals(Point.of(2, 0), onlyBomb(state).getPosition());
    }

    // ------------------------------------------------------------------ explosions

    @Test
    void bombExplodesOnItsSquareBeforeAWallWithATShapedConePointingBack() {
        GameState state = launched("BOMB RIGHT",
                ".......",
                "d...#..",
                ".......");
        state.playTurn(2);
        Explosion explosion = onlyExplosion(state.playTurn(3));
        assertEquals(Point.of(3, 1), explosion.getImpact());
        assertEquals(Explosion.Cause.WALL, explosion.getCause());
        assertEquals(2, explosion.getSubStep());
        assertEquals(2, explosion.getPlayer());
        assertEquals(4, explosion.getPainted().size());
        assertArrayEquals(new String[]{
                "..2....",
                "..22#..",
                "..2...."}, rows(state));
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void theEdgeOfTheMapActsLikeAWallAndTheConeSkipsWallsAndEdges() {
        GameState state = launched("BOMB RIGHT",
                "..#",
                ".d.");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(2, 1), explosion.getImpact());
        assertEquals(2, explosion.getSubStep());
        assertEquals(List.of(Point.of(2, 1), Point.of(1, 1), Point.of(1, 0)), explosion.getCone());
        assertTrue(explosion.getStunnedRobotIds().isEmpty());
        assertArrayEquals(new String[]{".2#", ".22"}, rows(state));
    }

    @Test
    void bombEnteringAnEnemyRobotExplodesThereAndStunsIt() {
        GameState state = launched("BOMB RIGHT", "d.D...");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(2, 0), explosion.getImpact());
        assertEquals(Explosion.Cause.ROBOT, explosion.getCause());
        assertEquals(List.of(9), explosion.getStunnedRobotIds());
        assertEquals(".22...", row(state));
        Robot hit = state.getRobot(9);
        assertEquals(Rules.STUN_DURATION, hit.getStun());
        // stunned on the next STUN_DURATION turns
        int free = 3 + Rules.STUN_DURATION;
        for (int turn = 3; turn < free; turn++) {
            command(state, 9, "MOVE RIGHT");
            TurnResult result = state.playTurn(turn);
            assertEquals(List.of(9), result.getStunnedRobotIds());
            assertEquals(Point.of(2, 0), hit.getPosition());
        }
        assertEquals(0, hit.getStun());
        state.playTurn(free);
        assertEquals(Point.of(3, 0), hit.getPosition());
    }

    @Test
    void bombLaunchedAgainstAWallExplodesOnItsSquareNextTurnAndStunsTheLauncherIfStillThere() {
        GameState state = state("d#.");
        command(state, 6, "BOMB RIGHT");
        assertTrue(state.playTurn(1).getExplosions().isEmpty());
        command(state, 6, "WAIT");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(0, 0), explosion.getImpact());
        assertEquals(1, explosion.getSubStep());
        assertEquals(List.of(6), explosion.getStunnedRobotIds());
        assertEquals("2#.", row(state));

        GameState escaping = state(
                "d#.",
                "...");
        command(escaping, 6, "BOMB RIGHT");
        escaping.playTurn(1);
        command(escaping, 6, "MOVE DOWN");
        Explosion missed = onlyExplosion(escaping.playTurn(2));
        assertEquals(Point.of(0, 0), missed.getImpact());
        assertTrue(missed.getStunnedRobotIds().isEmpty(), "the launcher stepped away in time");
    }

    @Test
    void bombsMeetingOnASquareBothExplodeThereAndOpposingPaintConflicts() {
        GameState state = state("d...D");
        command(state, 6, "BOMB RIGHT");
        command(state, 9, "BOMB LEFT");
        state.playTurn(1);
        command(state, 6, "WAIT");
        command(state, 9, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(2, result.getExplosions().size());
        for (Explosion explosion : result.getExplosions()) {
            assertEquals(Point.of(2, 0), explosion.getImpact());
            assertEquals(Explosion.Cause.BOMB, explosion.getCause());
            assertEquals(2, explosion.getSubStep());
        }
        assertEquals(".2.3.", row(state), "the meeting square keeps its colour");
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void crossingBombsExplodeEachOnItsOwnSquare() {
        GameState state = state("d..D");
        command(state, 6, "BOMB RIGHT");
        command(state, 9, "BOMB LEFT");
        state.playTurn(1);
        command(state, 6, "WAIT");
        command(state, 9, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(2, result.getExplosions().size());
        assertEquals(Point.of(1, 0), result.getExplosions().get(0).getImpact());
        assertEquals(Point.of(2, 0), result.getExplosions().get(1).getImpact());
        assertEquals("2233", row(state));
        assertEquals(0, state.getRobot(6).getStun(), "the launchers are not on the impact squares");
        assertEquals(0, state.getRobot(9).getStun());
    }

    @Test
    void bombEnteringTheSquareOfABombExplodingAgainstAWallAlsoExplodes() {
        GameState state = state(".......#");
        addBomb(state, 2, Point.of(6, 0), Direction.RIGHT);
        addBomb(state, 0, Point.of(5, 0), Direction.RIGHT);
        TurnResult result = state.playTurn(1);
        assertEquals(2, result.getExplosions().size());
        result.getExplosions().forEach(e -> assertEquals(Point.of(6, 0), e.getImpact()));
        assertEquals(".....00#", row(state), "allied claims: the lowest player index wins");
    }

    @Test
    void enemyWalkingOntoABombSetsItOffBeforeItRolls() {
        GameState state = state("d.....");
        addBomb(state, 3, Point.of(1, 0), Direction.RIGHT);
        command(state, 6, "MOVE RIGHT");
        Explosion explosion = onlyExplosion(state.playTurn(1));
        assertEquals(0, explosion.getSubStep());
        assertEquals(Explosion.Cause.ROBOT, explosion.getCause());
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertEquals(List.of(6), explosion.getStunnedRobotIds());
        assertEquals("33....", row(state));
    }

    @Test
    void enemyTakingTheSquareOfARestingBombAsItsLauncherLeavesSetsItOff() {
        GameState state = launched("BOMB LEFT",
                "..dD.",
                ".....");
        command(state, 6, "MOVE DOWN");
        command(state, 9, "MOVE LEFT");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(0, explosion.getSubStep());
        assertEquals(Point.of(2, 0), explosion.getImpact());
        assertEquals(List.of(9), explosion.getStunnedRobotIds());
        assertArrayEquals(new String[]{"..22.", "...2."}, rows(state));
    }

    @Test
    void teammateWalkingOntoABombDoesNotSetItOff() {
        GameState state = state("a.....");
        addBomb(state, 2, Point.of(1, 0), Direction.RIGHT);
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getExplosions().isEmpty());
        assertEquals(Point.of(3, 0), onlyBomb(state).getPosition(), "it rolls away from the teammate");
    }

    @Test
    void bombInputLineIsRelativeToTheReader() {
        Bomb bomb = new Bomb(7, 1, Point.of(3, 4), Direction.LEFT, Rules.NO_FUSE);
        assertEquals("7 2 3 4 L -1", bomb.toInputLine(0));
        assertEquals("7 0 3 4 L -1", bomb.toInputLine(1));
        assertEquals("7 3 3 4 L -1", bomb.toInputLine(2));
        assertEquals("7 1 3 4 L -1", bomb.toInputLine(3));
    }

    // ------------------------------------------------------------------ fuse

    @Test
    void fuseOfOneExplodesAfterTheFirstSubStep() {
        GameState state = launched("BOMB RIGHT 1", "d......");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Explosion.Cause.FUSE, explosion.getCause());
        assertEquals(1, explosion.getSubStep());
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertEquals("22.....", row(state));
        assertEquals(0, state.getRobot(6).getStun(), "the launcher is behind the impact square");
    }

    @Test
    void fuseCountsSquaresAcrossTurnsAndIsSentToThePlayers() {
        GameState state = launched("BOMB RIGHT 3", "d......");
        assertEquals("0 0 0 0 R 3", onlyBomb(state).toInputLine(2), "players see the new bomb before it rolls");
        state.playTurn(2);
        assertEquals("0 0 2 0 R 1", onlyBomb(state).toInputLine(2));
        Explosion explosion = onlyExplosion(state.playTurn(3));
        assertEquals(Point.of(3, 0), explosion.getImpact());
        assertEquals(1, explosion.getSubStep());
    }

    @Test
    void bombWithoutFuseIsSentWithMinusOne() {
        GameState state = launched("BOMB RIGHT", "d......");
        assertEquals("0 0 0 0 R -1", onlyBomb(state).toInputLine(2));
    }

    @Test
    void obstaclesMetBeforeTheFuseEndStillMakeItExplode() {
        GameState state = launched("BOMB RIGHT 5", "d.#");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Explosion.Cause.WALL, explosion.getCause());
        assertEquals(Point.of(1, 0), explosion.getImpact());
    }

    @Test
    void bombEnteringATeammateExplodesAndStunsIt() {
        GameState state = launched("BOMB RIGHT", "d..a");
        state.playTurn(2);
        TurnResult result = state.playTurn(3);
        Explosion explosion = onlyExplosion(result);
        assertEquals(List.of(0), explosion.getStunnedRobotIds(), "bombs hit every robot, teammates included");
        assertEquals(Rules.STUN_DURATION, state.getRobot(0).getStun());
        assertTrue(result.getPaints().isEmpty(), "a painter hit this turn does not paint");
    }

    @Test
    void explosionAndEnemyPainterOnTheSameSquareConflict() {
        GameState state = state(
                "#....D",
                "...a..");
        command(state, 9, "BOMB LEFT");
        state.playTurn(1);
        command(state, 9, "WAIT");
        state.playTurn(2);
        state.playTurn(3);
        command(state, 0, "MOVE LEFT");
        Explosion explosion = onlyExplosion(state.playTurn(4));
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertTrue(explosion.getCone().contains(Point.of(2, 1)));
        assertArrayEquals(new String[]{"#33...", "...0.."}, rows(state),
                "the square claimed by the painter and the cone keeps its colour");
    }

    @Test
    void aPainterGivenABombCommandLaunchesNothing() {
        GameState state = state("a....");
        state.getRobot(0).setAction(Boards.parse("BOMB RIGHT", Role.ATTACKER)); // the parser refuses it for a painter
        assertTrue(state.playTurn(1).getLaunches().isEmpty());
    }

    // ------------------------------------------------------------------ interactions with the other steps

    @Test
    void dashingOverABombDoesNothingButAnEnemyDasherStoppingOnItSetsItOff() {
        GameState over = state(
                "......",
                "D.....",
                "......");
        addBomb(over, 2, Point.of(2, 1), Direction.UP);
        command(over, 9, "DASH RIGHT");
        TurnResult result = over.playTurn(1);
        assertEquals(Point.of(4, 1), over.getRobot(9).getPosition());
        assertTrue(result.getExplosions().stream().allMatch(e -> e.getStunnedRobotIds().isEmpty()));
        assertEquals(0, over.getRobot(9).getStun());

        GameState onIt = state(
                "......",
                "D..#..",
                "......");
        addBomb(onIt, 2, Point.of(2, 1), Direction.UP);
        command(onIt, 9, "DASH RIGHT");
        Explosion explosion = onlyExplosion(onIt.playTurn(1));
        assertEquals(0, explosion.getSubStep(), "trap: before the bombs roll");
        assertEquals(Point.of(2, 1), explosion.getImpact());
        assertEquals(List.of(9), explosion.getStunnedRobotIds());
        assertEquals(Rules.STUN_DURATION, onIt.getRobot(9).getStun());
    }

    @Test
    void attackerHitByABombJustAfterSwappingHasStillSwapped() {
        GameState state = state("d...a.D");
        addBomb(state, 3, Point.of(6, 0), Direction.LEFT);
        command(state, 6, "SWAP 0");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getSwaps().size(), "swaps are resolved before the bombs");
        assertEquals(Point.of(4, 0), state.getRobot(6).getPosition());
        Explosion explosion = onlyExplosion(result);
        assertEquals(Point.of(4, 0), explosion.getImpact());
        assertEquals(List.of(6), explosion.getStunnedRobotIds());
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
        assertEquals(Rules.SWAP_COOLDOWN, state.getRobot(6).getSwapCooldown());
        assertEquals('0', row(state).charAt(0), "the painter paints its new square");
    }

    @Test
    void stunsDoNotAddUpABombHitSetsTheStunToThree() {
        GameState again = state(
                ".....",
                "..A..",
                ".....");
        again.getRobot(3).setStun(2);
        addBomb(again, 2, Point.of(4, 1), Direction.LEFT);
        again.playTurn(1);
        assertEquals(Rules.STUN_DURATION, again.getRobot(3).getStun(), "hit while stunned: reset to 3, not 1 + 3");

        GameState twice = state(
                ".....",
                "..A..",
                ".....");
        addBomb(twice, 2, Point.of(4, 1), Direction.LEFT);
        addBomb(twice, 2, Point.of(0, 1), Direction.RIGHT);
        TurnResult result = twice.playTurn(1);
        assertEquals(2, result.getExplosions().size());
        result.getExplosions().forEach(e -> assertEquals(List.of(3), e.getStunnedRobotIds()));
        assertEquals(Rules.STUN_DURATION, twice.getRobot(3).getStun(), "two bombs: still 3");
    }

    @Test
    void painterStandingOnAConeSquareContestsAnEnemyConeAndGetsAnAllyOne() {
        GameState enemy = state(
                "..a...",
                "#.....",
                "......");
        addBomb(enemy, 3, Point.of(2, 1), Direction.LEFT);
        Explosion explosion = onlyExplosion(enemy.playTurn(1));
        assertEquals(Point.of(1, 1), explosion.getImpact());
        assertTrue(explosion.getCone().contains(Point.of(2, 0)));
        assertArrayEquals(new String[]{"......", "#33...", "..3..."}, rows(enemy),
                "the square of the painter is claimed by both teams: it keeps its colour");

        GameState ally = state(
                "..a...",
                "#.....",
                "......");
        addBomb(ally, 2, Point.of(2, 1), Direction.LEFT);
        ally.playTurn(1);
        assertArrayEquals(new String[]{"..0...", "#22...", "..2..."}, rows(ally));
    }
}
