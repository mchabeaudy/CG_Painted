package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.BombRelay;
import com.codingame.game.model.event.Explosion;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Step 5 of the turn: rolling bombs, launches, explosions, stuns and relays. */
class BombTest {

    private static Bomb onlyBomb(GameState state) {
        assertEquals(1, state.getBombs().size(), "bombs");
        return state.getBombs().get(0);
    }

    private static Explosion onlyExplosion(TurnResult result) {
        assertEquals(1, result.getExplosions().size(), "explosions");
        return result.getExplosions().get(0);
    }

    /** Robot 0 launches a bomb on turn 1; every robot then waits. */
    private static GameState launched(String command, String... rows) {
        GameState state = state(rows);
        command(state, 0, command);
        state.playTurn(1);
        command(state, 0, "WAIT");
        return state;
    }

    // ------------------------------------------------------------------ launch and rolling

    @Test
    void newBombStaysOnItsLaunchSquareAndRollsTwoSquaresPerTurnFromTheNextTurn() {
        GameState state = state("a.......");
        command(state, 0, "BOMB RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getLaunches().size());
        assertEquals(0, result.getLaunches().get(0).getRobotId());
        assertTrue(result.getBombMoves().isEmpty(), "a new bomb does not move on its launch turn");
        Bomb bomb = onlyBomb(state);
        assertEquals(Point.of(0, 0), bomb.getPosition());
        assertEquals(0, bomb.getOwner());
        assertEquals(Direction.RIGHT, bomb.getDirection());
        assertEquals(Point.of(0, 0), state.getRobot(0).getPosition(), "BOMB takes the whole turn");
        assertEquals(Rules.BOMB_COOLDOWN, state.getRobot(0).getCooldown());

        command(state, 0, "WAIT");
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
        GameState state = state("a.......");
        command(state, 0, "BOMB RIGHT");
        state.playTurn(1);
        int ready = Rules.BOMB_COOLDOWN + 2;
        for (int turn = 2; turn < ready; turn++) {
            assertEquals(ready - turn, state.getRobot(0).getCooldown());
            command(state, 0, "BOMB LEFT");
            assertTrue(state.playTurn(turn).getLaunches().isEmpty(), "on cooldown at turn " + turn);
        }
        assertEquals(0, state.getRobot(0).getCooldown());
        command(state, 0, "BOMB DOWN");
        assertEquals(1, state.playTurn(ready).getLaunches().size());
    }

    @Test
    void stunnedRobotsDoNotLaunch() {
        GameState state = state("a....");
        state.getRobot(0).setStun(1);
        command(state, 0, "BOMB RIGHT");
        assertTrue(state.playTurn(1).getLaunches().isEmpty());
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void bombsRollOverPortals() {
        GameState state = launched("BOMB RIGHT", "aP...P..");
        state.playTurn(2);
        assertEquals(Point.of(2, 0), onlyBomb(state).getPosition());
    }

    @Test
    void bombOfACrashedPlayerKeepsRolling() {
        GameState state = launched("BOMB RIGHT", "a.....");
        state.crash(0);
        state.playTurn(2);
        assertEquals(Point.of(2, 0), onlyBomb(state).getPosition());
    }

    // ------------------------------------------------------------------ explosions

    @Test
    void bombExplodesOnItsSquareBeforeAWallWithATShapedConePointingBack() {
        GameState state = launched("BOMB RIGHT",
                ".......",
                "a...#..",
                ".......");
        state.playTurn(2);
        Explosion explosion = onlyExplosion(state.playTurn(3));
        assertEquals(Point.of(3, 1), explosion.getImpact());
        assertEquals(Explosion.Cause.WALL, explosion.getCause());
        assertEquals(2, explosion.getSubStep());
        assertEquals(0, explosion.getPlayer());
        assertEquals(4, explosion.getPainted().size());
        assertArrayEquals(new String[]{
                "..0....",
                "..00#..",
                "..0...."}, rows(state));
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void theEdgeOfTheMapActsLikeAWallAndTheConeSkipsWallsAndEdges() {
        GameState state = launched("BOMB RIGHT",
                "..#",
                ".a.");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(2, 1), explosion.getImpact());
        assertEquals(2, explosion.getSubStep());
        assertEquals(List.of(Point.of(2, 1), Point.of(1, 1), Point.of(1, 0)), explosion.getCone());
        assertTrue(explosion.getStunnedRobotIds().isEmpty());
        assertArrayEquals(new String[]{".0#", ".00"}, rows(state));
    }

    @Test
    void bombEnteringAnEnemyRobotExplodesThereAndStunsIt() {
        GameState state = launched("BOMB RIGHT", "a.A...");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(2, 0), explosion.getImpact());
        assertEquals(Explosion.Cause.ROBOT, explosion.getCause());
        assertEquals(List.of(3), explosion.getStunnedRobotIds());
        assertEquals(".00...", row(state));
        Robot hit = state.getRobot(3);
        assertEquals(Rules.STUN_DURATION, hit.getStun());
        // stunned on the next STUN_DURATION turns
        int free = 3 + Rules.STUN_DURATION;
        for (int turn = 3; turn < free; turn++) {
            command(state, 3, "MOVE RIGHT");
            TurnResult result = state.playTurn(turn);
            assertEquals(List.of(3), result.getStunnedRobotIds());
            assertEquals(Point.of(2, 0), hit.getPosition());
        }
        assertEquals(0, hit.getStun());
        state.playTurn(free);
        assertEquals(Point.of(3, 0), hit.getPosition());
    }

    @Test
    void bombEnteringAnAllyThatDoesNotRelayExplodesAndStunsIt() {
        GameState state = launched("BOMB RIGHT", "a..d");
        state.playTurn(2);
        Explosion explosion = onlyExplosion(state.playTurn(3));
        assertEquals(List.of(6), explosion.getStunnedRobotIds());
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
    }

    @Test
    void bombLaunchedAgainstAWallExplodesOnItsSquareNextTurnAndStunsTheLauncherIfStillThere() {
        GameState state = state("a#.");
        command(state, 0, "BOMB RIGHT");
        assertTrue(state.playTurn(1).getExplosions().isEmpty());
        command(state, 0, "WAIT");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Point.of(0, 0), explosion.getImpact());
        assertEquals(1, explosion.getSubStep());
        assertEquals(List.of(0), explosion.getStunnedRobotIds());
        assertEquals("0#.", row(state));

        GameState escaping = state(
                "a#.",
                "...");
        command(escaping, 0, "BOMB RIGHT");
        escaping.playTurn(1);
        command(escaping, 0, "MOVE DOWN");
        Explosion missed = onlyExplosion(escaping.playTurn(2));
        assertEquals(Point.of(0, 0), missed.getImpact());
        assertTrue(missed.getStunnedRobotIds().isEmpty(), "the launcher stepped away in time");
    }

    @Test
    void bombsMeetingOnASquareBothExplodeThereAndOpposingPaintConflicts() {
        GameState state = state("a...A");
        command(state, 0, "BOMB RIGHT");
        command(state, 3, "BOMB LEFT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        command(state, 3, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(2, result.getExplosions().size());
        for (Explosion explosion : result.getExplosions()) {
            assertEquals(Point.of(2, 0), explosion.getImpact());
            assertEquals(Explosion.Cause.BOMB, explosion.getCause());
            assertEquals(2, explosion.getSubStep());
        }
        assertEquals(".0.1.", row(state), "the meeting square keeps its colour");
        assertTrue(state.getBombs().isEmpty());
    }

    @Test
    void crossingBombsExplodeEachOnItsOwnSquare() {
        GameState state = state("a..A");
        command(state, 0, "BOMB RIGHT");
        command(state, 3, "BOMB LEFT");
        state.playTurn(1);
        command(state, 0, "WAIT");
        command(state, 3, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(2, result.getExplosions().size());
        assertEquals(Point.of(1, 0), result.getExplosions().get(0).getImpact());
        assertEquals(Point.of(2, 0), result.getExplosions().get(1).getImpact());
        assertEquals("0011", row(state));
        assertEquals(0, state.getRobot(0).getStun(), "the launchers are not on the impact squares");
        assertEquals(0, state.getRobot(3).getStun());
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
    void explosionAndEnemyPaintOnTheSameSquareConflict() {
        GameState state = launched("BOMB RIGHT", "a.A.");
        command(state, 3, "PAINT");
        state.playTurn(2);
        assertEquals(".0..", row(state), "the impact square keeps its colour, the rest is painted");
    }

    // ------------------------------------------------------------------ robots walking onto bombs

    @Test
    void enemyWalkingOntoABombSetsItOffBeforeItRolls() {
        GameState state = state("a.....");
        addBomb(state, 1, Point.of(1, 0), Direction.RIGHT);
        command(state, 0, "MOVE RIGHT");
        Explosion explosion = onlyExplosion(state.playTurn(1));
        assertEquals(0, explosion.getSubStep());
        assertEquals(Explosion.Cause.ROBOT, explosion.getCause());
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertEquals(List.of(0), explosion.getStunnedRobotIds());
        assertEquals("11....", row(state));
    }

    @Test
    void enemyTakingTheSquareOfARestingBombAsItsLauncherLeavesSetsItOff() {
        GameState state = launched("BOMB LEFT",
                "..aA.",
                ".....");
        command(state, 0, "MOVE DOWN");
        command(state, 3, "MOVE LEFT");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(0, explosion.getSubStep());
        assertEquals(Point.of(2, 0), explosion.getImpact());
        assertEquals(List.of(3), explosion.getStunnedRobotIds());
        assertArrayEquals(new String[]{"..00.", "...0."}, rows(state));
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

    // ------------------------------------------------------------------ fuse

    @Test
    void bombInputLineIsRelativeToTheReader() {
        Bomb bomb = new Bomb(7, 1, Point.of(3, 4), Direction.LEFT, Rules.NO_FUSE);
        assertEquals("7 2 3 4 L -1", bomb.toInputLine(0));
        assertEquals("7 0 3 4 L -1", bomb.toInputLine(1));
        assertEquals("7 3 3 4 L -1", bomb.toInputLine(2));
        assertEquals("7 1 3 4 L -1", bomb.toInputLine(3));
    }

    @Test
    void fuseOfOneExplodesAfterTheFirstSubStep() {
        GameState state = launched("BOMB RIGHT 1", "a......");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Explosion.Cause.FUSE, explosion.getCause());
        assertEquals(1, explosion.getSubStep());
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertEquals("00.....", row(state));
        assertEquals(0, state.getRobot(0).getStun(), "the launcher is behind the impact square");
    }

    @Test
    void fuseCountsSquaresAcrossTurnsAndIsSentToThePlayers() {
        GameState state = launched("BOMB RIGHT 3", "a......");
        assertEquals("0 0 0 0 R 3", onlyBomb(state).toInputLine(0), "players see the new bomb before it rolls");
        state.playTurn(2);
        assertEquals("0 0 2 0 R 1", onlyBomb(state).toInputLine(0));
        Explosion explosion = onlyExplosion(state.playTurn(3));
        assertEquals(Point.of(3, 0), explosion.getImpact());
        assertEquals(1, explosion.getSubStep());
    }

    @Test
    void bombWithoutFuseIsSentWithMinusOne() {
        GameState state = launched("BOMB RIGHT", "a......");
        assertEquals("0 0 0 0 R -1", onlyBomb(state).toInputLine(0));
    }

    @Test
    void obstaclesMetBeforeTheFuseEndStillMakeItExplode() {
        GameState state = launched("BOMB RIGHT 5", "a.#");
        Explosion explosion = onlyExplosion(state.playTurn(2));
        assertEquals(Explosion.Cause.WALL, explosion.getCause());
        assertEquals(Point.of(1, 0), explosion.getImpact());
    }

    // ------------------------------------------------------------------ relay

    @Test
    void allyOrderingBombStopsTheBombOnItsSquareAndRelaysItNextTurn() {
        GameState state = launched("BOMB RIGHT",
                "a..d.",
                ".....",
                ".....");
        state.playTurn(2);
        command(state, 6, "BOMB DOWN");
        TurnResult result = state.playTurn(3);
        assertTrue(result.getExplosions().isEmpty());
        assertTrue(result.getLaunches().isEmpty(), "the relayer does not launch its own bomb");
        assertEquals(1, result.getRelays().size());
        BombRelay relay = result.getRelays().get(0);
        assertEquals(6, relay.getRobotId());
        assertEquals(0, relay.getPreviousOwner());
        assertEquals(2, relay.getNewOwner());
        assertEquals(1, relay.getSubStep());
        assertEquals(Point.of(3, 0), relay.getAt());
        assertEquals(1, result.getBombMoves().size(), "the bomb stops on the relayer's square");
        Bomb bomb = onlyBomb(state);
        assertEquals(Point.of(3, 0), bomb.getPosition());
        assertEquals(2, bomb.getOwner());
        assertEquals(Direction.DOWN, bomb.getDirection());
        Robot relayer = state.getRobot(6);
        assertEquals(0, relayer.getStun());
        assertEquals(0, relayer.getCooldown(), "a relay does not use the cooldown");

        command(state, 6, "WAIT");
        state.playTurn(4);
        assertEquals(Point.of(3, 2), onlyBomb(state).getPosition(), "the relayer standing still is not hit");
        Explosion explosion = onlyExplosion(state.playTurn(5));
        assertEquals(2, explosion.getPlayer());
        assertArrayEquals(new String[]{
                ".....",
                "..222",
                "...2."}, rows(state));
    }

    @Test
    void relayWorksWhileOnCooldownAndWithOwnRobots() {
        GameState state = launched("BOMB RIGHT", "a.b..");
        state.getRobot(1).setCooldown(3);
        command(state, 1, "BOMB RIGHT");
        TurnResult result = state.playTurn(2);
        assertEquals(1, result.getRelays().size());
        assertEquals(Point.of(2, 0), onlyBomb(state).getPosition());
        assertEquals(2, state.getRobot(1).getCooldown(), "the cooldown keeps decreasing");
    }

    @Test
    void relayRemovesTheFuseUnlessTheRelayerGivesANewOne() {
        GameState state = launched("BOMB RIGHT 9",
                "a.d..",
                ".....",
                ".....");
        command(state, 6, "BOMB DOWN");
        state.playTurn(2);
        assertEquals(Rules.NO_FUSE, onlyBomb(state).getFuse());

        GameState fused = launched("BOMB RIGHT 9",
                "a.d..",
                ".....",
                ".....");
        command(fused, 6, "BOMB DOWN 1");
        TurnResult result = fused.playTurn(2);
        assertEquals(1, result.getRelays().get(0).getFuse());
        assertEquals(1, onlyBomb(fused).getFuse());
        command(fused, 6, "WAIT");
        Explosion explosion = onlyExplosion(fused.playTurn(3));
        assertEquals(Point.of(2, 1), explosion.getImpact());
        assertEquals(Explosion.Cause.FUSE, explosion.getCause());
        assertEquals(2, explosion.getPlayer());
        assertEquals(0, explosion.getStunnedRobotIds().size());
    }

    @Test
    void relayStopsABombWhoseFuseEndsOnTheRelayer() {
        GameState state = launched("BOMB RIGHT 2", "a.d..");
        command(state, 6, "BOMB LEFT");
        TurnResult result = state.playTurn(2);
        assertTrue(result.getExplosions().isEmpty());
        assertEquals(1, result.getRelays().size());
        assertEquals(Direction.LEFT, onlyBomb(state).getDirection());
    }

    @Test
    void bombCommandNotUsedByARelayLaunches() {
        GameState state = launched("BOMB RIGHT",
                "a....",
                "...d.");
        command(state, 6, "BOMB LEFT");
        TurnResult result = state.playTurn(2);
        assertTrue(result.getRelays().isEmpty());
        assertEquals(1, result.getLaunches().size());
        assertEquals(6, result.getLaunches().get(0).getRobotId());
        assertEquals(Rules.BOMB_COOLDOWN, state.getRobot(6).getCooldown());
        assertEquals(2, state.getBombs().size());
    }

    @Test
    void enemyOrderingBombDoesNotRelay() {
        GameState state = launched("BOMB RIGHT", "a.A..");
        state.getRobot(3).setCooldown(3);
        command(state, 3, "BOMB RIGHT");
        TurnResult result = state.playTurn(2);
        assertTrue(result.getRelays().isEmpty());
        assertEquals(List.of(3), onlyExplosion(result).getStunnedRobotIds());
    }

    @Test
    void stunnedAllyDoesNotRelay() {
        GameState state = launched("BOMB RIGHT", "a.d..");
        state.getRobot(6).setStun(1);
        command(state, 6, "BOMB RIGHT");
        TurnResult result = state.playTurn(2);
        assertTrue(result.getRelays().isEmpty());
        assertTrue(result.getLaunches().isEmpty());
        assertEquals(List.of(6), onlyExplosion(result).getStunnedRobotIds());
    }

    @Test
    void robotHitEarlierInTheTurnCannotRelay() {
        GameState state = state("...d....");
        addBomb(state, 0, Point.of(1, 0), Direction.RIGHT);
        addBomb(state, 1, Point.of(4, 0), Direction.LEFT);
        command(state, 6, "BOMB DOWN");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getRelays().isEmpty(), "R was hit in sub-step 1, so it relays nothing in sub-step 2");
        assertTrue(result.getLaunches().isEmpty());
        assertTrue(state.getBombs().isEmpty());
        assertEquals(2, result.getExplosions().size());
        assertEquals(1, result.getExplosions().get(0).getSubStep());
        assertEquals(2, result.getExplosions().get(1).getSubStep());
        result.getExplosions().forEach(e -> {
            assertEquals(Point.of(3, 0), e.getImpact());
            assertEquals(Explosion.Cause.ROBOT, e.getCause());
            assertEquals(List.of(6), e.getStunnedRobotIds());
        });
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
    }

    @Test
    void bombEnteringABombRestingOnItsRelayerMakesBothExplode() {
        GameState state = state(
                "..d...",
                "......");
        addBomb(state, 0, Point.of(1, 0), Direction.RIGHT);
        addBomb(state, 1, Point.of(4, 0), Direction.LEFT);
        command(state, 6, "BOMB DOWN");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getRelays().size(), "relayed during sub-step 1");
        assertEquals(2, result.getExplosions().size());
        for (Explosion explosion : result.getExplosions()) {
            assertEquals(Point.of(2, 0), explosion.getImpact());
            assertEquals(Explosion.Cause.BOMB, explosion.getCause());
            assertEquals(2, explosion.getSubStep());
            assertEquals(List.of(6), explosion.getStunnedRobotIds());
        }
        assertTrue(result.getLaunches().isEmpty(), "the BOMB command was used by the relay");
        assertTrue(state.getBombs().isEmpty());
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
        assertEquals(0, state.getRobot(6).getCooldown());
    }

    @Test
    void twoBombsReachingARelayerTogetherCollideAndTheRelayerLaunchesNothing() {
        GameState state = state(
                ".d.",
                "...");
        addBomb(state, 0, Point.of(0, 0), Direction.RIGHT);
        addBomb(state, 2, Point.of(2, 0), Direction.LEFT);
        command(state, 6, "BOMB DOWN");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getRelays().isEmpty());
        assertEquals(2, result.getExplosions().size());
        for (Explosion explosion : result.getExplosions()) {
            assertEquals(Point.of(1, 0), explosion.getImpact());
            assertEquals(Explosion.Cause.BOMB, explosion.getCause());
            assertEquals(1, explosion.getSubStep());
            assertEquals(List.of(6), explosion.getStunnedRobotIds());
        }
        assertTrue(result.getLaunches().isEmpty(), "a robot hit this turn launches nothing");
        assertTrue(state.getBombs().isEmpty());
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
    }
}
