package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.GameSetup;
import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Corner cases of the turn pipeline, each written from a sentence of the statement
 * (config/level3/statement_en.html) or of docs/DESIGN.md section 3. Robots: 'a' = 0 (painter, team
 * 0), 'A' = 3 (painter, team 1), 'd' = 6 (attacker, team 0), 'D' = 9 (attacker, team 1), see
 * {@link Boards}.
 */
class EdgeCaseTest {

    private static Point pos(GameState state, int robotId) {
        return state.getRobot(robotId).getPosition();
    }

    private static void place(GameState state, int robotId, int x, int y) {
        state.getRobot(robotId).setPosition(Point.of(x, y));
    }

    private static MoveEvent move(TurnResult result, int robotId) {
        return result.getMoves().stream().filter(m -> m.getRobotId() == robotId).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ movement

    @Test
    void fourRobotsRotatingAroundASquareAllMove() {
        // "the target holds a robot that stays. Following a robot that leaves works."
        GameState state = state("ab", "BA");
        command(state, 0, "MOVE RIGHT");
        command(state, 1, "MOVE DOWN");
        command(state, 3, "MOVE LEFT");
        command(state, 4, "MOVE UP");
        state.playTurn(1);
        assertEquals(Point.of(1, 0), pos(state, 0));
        assertEquals(Point.of(1, 1), pos(state, 1));
        assertEquals(Point.of(0, 1), pos(state, 3));
        assertEquals(Point.of(0, 0), pos(state, 4));
    }

    @Test
    void robotCannotFollowAnAttackerThatDashesAwayLaterInTheTurn() {
        // movements come before dashes: during the movement the dasher stays
        GameState state = state("ad....");
        command(state, 0, "MOVE RIGHT");
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertTrue(move(result, 0).isBlocked());
        assertEquals(Point.of(0, 0), pos(state, 0));
        assertEquals(Point.of(5, 0), pos(state, 6));
    }

    @Test
    void robotCannotEnterTheSquareOfAnAttackerThatSwapsAwayLaterInTheTurn() {
        GameState state = state("Ad..a");
        command(state, 3, "MOVE RIGHT");
        command(state, 6, "SWAP");
        state.playTurn(1);
        assertEquals(Point.of(0, 0), pos(state, 3));
        assertEquals(Point.of(4, 0), pos(state, 6));
        assertEquals(Point.of(1, 0), pos(state, 0));
    }

    @Test
    void moveToFarAwayOrNegativeCoordinatesDoesNothing() {
        GameState state = state("a...", "....");
        for (String target : List.of("999999999 999999999", "-999999999 0", "-1 -1", "4 0", "0 2")) {
            command(state, 0, "MOVE " + target);
            state.playTurn(1);
            assertEquals(Point.of(0, 0), pos(state, 0), target);
        }
    }

    @Test
    void moveToTheSquareOfAStandingRobotStopsInFrontOfIt() {
        // "robots are ignored" by the path, but "the target holds a robot that stays" blocks the step
        GameState state = state("a.A");
        command(state, 0, "MOVE 2 0");
        state.playTurn(1);
        assertEquals(Point.of(1, 0), pos(state, 0));
        TurnResult result = state.playTurn(2);
        assertTrue(move(result, 0).isBlocked());
        assertEquals(Point.of(1, 0), pos(state, 0));
    }

    @Test
    void moveToCoordinatesBreaksTiesWithTheNeighbourOrderOfTheStatement() {
        // "LEFT, RIGHT, UP, DOWN for team 0, mirrored for team 1 (RIGHT, LEFT, UP, DOWN on a reflectional
        // map, RIGHT, LEFT, DOWN, UP on a rotational map)"
        for (boolean halfTurn : new boolean[] {false, true}) {
            GameState state = state(halfTurn,
                    ".....",
                    "a#.#A",
                    ".....");
            command(state, 0, "MOVE 4 1");
            command(state, 3, "MOVE 0 1");
            state.playTurn(1);
            assertEquals(Point.of(0, 0), pos(state, 0), "team 0 goes UP around the wall");
            assertEquals(halfTurn ? Point.of(4, 2) : Point.of(4, 0), pos(state, 3),
                    "team 1 takes the mirror image of team 0's path");
        }
    }

    // ------------------------------------------------------------------ portals

    @Test
    void robotJumpsWhenTheRobotOnTheExitWalksAwayTheSameTurn() {
        GameState state = state(".aP.PB.");
        place(state, 4, 4, 0);
        command(state, 0, "MOVE RIGHT");
        command(state, 4, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(5, 0), pos(state, 4));
        assertEquals(Point.of(4, 0), pos(state, 0));
        assertEquals(1, result.getPortalJumps().size());
    }

    @Test
    void robotStaysOnTheEntranceWhenTheRobotOnTheExitOnlyDashesAway() {
        // portals (step 3) come before dashes (step 4)
        GameState state = state(".aP.PD....");
        place(state, 9, 4, 0);
        command(state, 0, "MOVE RIGHT");
        command(state, 9, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), pos(state, 0));
        assertEquals(Point.of(8, 0), pos(state, 9));
        assertTrue(result.getPortalJumps().isEmpty());
    }

    @Test
    void robotTeleportedOntoAnEnemyBombSetsItOff() {
        // "a robot of the other team that ends its move, teleport, dash or swap on a bomb sets it off"
        GameState state = state(".aP.P..");
        addBomb(state, 3, Point.of(4, 0), Direction.UP);
        command(state, 0, "MOVE RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), pos(state, 0));
        Explosion explosion = result.getExplosions().get(0);
        assertEquals(1, result.getExplosions().size());
        assertEquals(0, explosion.getSubStep());
        assertEquals(Point.of(4, 0), explosion.getImpact());
        assertEquals(List.of(0), explosion.getStunnedRobotIds());
        assertEquals(Rules.STUN_DURATION, state.getRobot(0).getStun());
        assertEquals("....3..", row(state), "the hit painter paints nothing, the cone is the enemy's");
    }

    @Test
    void teleportedPainterPaintsTheExitNotTheEntrance() {
        GameState state = state(".aP.P..");
        command(state, 0, "MOVE RIGHT");
        state.playTurn(1);
        assertEquals("....0..", row(state));
    }

    @Test
    void swapOntoAPortalNeverTeleports() {
        // "A DASH or a SWAP never teleports"
        GameState state = state("a.P.P.d");
        place(state, 6, 4, 0);
        command(state, 6, "SWAP");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), pos(state, 0));
        assertEquals(Point.of(0, 0), pos(state, 6));
        assertTrue(result.getPortalJumps().isEmpty());
        assertEquals("....0..", row(state));
        command(state, 6, "WAIT");
        state.playTurn(2);
        assertEquals(Point.of(4, 0), pos(state, 0), "arriving on a portal does not teleport the robot again");
    }

    // ------------------------------------------------------------------ dashes

    @Test
    void dasherBehindAnEnemyDashingTheSameWayFollowsItWithoutTackling() {
        // dash in file: "unless that robot is itself dashing in the same direction and leaves the square"
        GameState state = state("Dd......");
        command(state, 9, "DASH RIGHT");
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(4, 0), pos(state, 9));
        assertEquals(Point.of(5, 0), pos(state, 6));
        assertTrue(result.getTackledRobotIds().isEmpty());
        assertEquals(0, state.getRobot(6).getStun());
        assertEquals(Rules.DASH_COOLDOWN, state.getRobot(6).getDashCooldown());
        assertEquals(Rules.DASH_COOLDOWN, state.getRobot(9).getDashCooldown());
    }

    @Test
    void dasherBehindAnEnemyDashingAcrossItsPathTacklesIt() {
        // "even if its occupant is also dashing": only a same-direction dasher can be followed
        GameState state = state(
                "dD....",
                "......",
                "......");
        command(state, 6, "DASH RIGHT");
        command(state, 9, "DASH DOWN");
        TurnResult result = state.playTurn(1);
        assertEquals(List.of(9), result.getTackledRobotIds());
        assertEquals(Point.of(1, 0), pos(state, 9), "tackled at once: it does not slide");
        assertEquals(Point.of(0, 0), pos(state, 6));
    }

    @Test
    void dashOnCooldownIsValidAndDoesNothing() {
        GameState state = state("d.......");
        command(state, 6, "DASH RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(4, 0), pos(state, 6));
        command(state, 6, "DASH LEFT");
        for (int turn = 2; turn <= 1 + Rules.DASH_COOLDOWN; turn++) {
            assertEquals(3 - turn + 1, state.getRobot(6).getDashCooldown(), "turn " + turn);
            assertTrue(state.playTurn(turn).getDashes().isEmpty(), "turn " + turn);
            assertEquals(Point.of(4, 0), pos(state, 6));
        }
        assertEquals(0, state.getRobot(6).getDashCooldown());
        assertEquals(1, state.playTurn(2 + Rules.DASH_COOLDOWN).getDashes().size());
        assertEquals(Point.of(0, 0), pos(state, 6));
    }

    @Test
    void enemyPainterWalkingInFrontOfADasherIsTackledAndPaintsNothing() {
        GameState state = state("d.A...");
        command(state, 3, "MOVE LEFT");
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(1, 0), pos(state, 3));
        assertEquals(Point.of(0, 0), pos(state, 6));
        assertEquals(List.of(3), result.getTackledRobotIds());
        assertEquals("......", row(state));
        assertEquals(Rules.TACKLE_STUN, state.getRobot(3).getStun());
    }

    @Test
    void painterDashEndingOnAnEnemyBombIsHitAndPaintsNothing() {
        // "A painter that is tackled or hit during the turn paints nothing."
        GameState state = state("a......");
        addBomb(state, 3, Point.of(2, 0), Direction.RIGHT);
        command(state, 0, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(2, 0), pos(state, 0));
        assertEquals(0, result.getExplosions().get(0).getSubStep());
        assertEquals(Rules.STUN_DURATION, state.getRobot(0).getStun());
        assertEquals(".33....", row(state), "the trail is not painted, the cone is the bomb owner's");
    }

    @Test
    void painterDashTrailContestedByAnEnemyConeKeepsItsColour() {
        // "If both teams claim the same square on the same turn, it keeps its colour."
        GameState state = state(
                "a......",
                ".......",
                ".#.....");
        addBomb(state, 3, Point.of(1, 1), Direction.DOWN);
        command(state, 0, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getExplosions().size());
        assertEquals(Point.of(1, 1), result.getExplosions().get(0).getImpact());
        assertEquals(Point.of(2, 0), pos(state, 0));
        assertArrayEquals(new String[] {
                "3......",
                ".3.....",
                ".#....."}, rows(state));
    }

    @Test
    void stunnedAttackerDashIsIgnoredAndKeepsTheCooldownReady() {
        GameState state = state("d.....");
        state.getRobot(6).setStun(1);
        command(state, 6, "DASH RIGHT");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getDashes().isEmpty());
        assertEquals(0, state.getRobot(6).getDashCooldown());
        assertEquals(0, state.getRobot(6).getStun());
        assertEquals(1, state.playTurn(2).getDashes().size());
    }

    // ------------------------------------------------------------------ swaps

    @Test
    void swapIgnoresWalls() {
        // "the attacker and its closest ally painter exchange places, wherever they are (walls do not matter)"
        GameState state = state("a#d");
        command(state, 6, "SWAP");
        state.playTurn(1);
        assertEquals(Point.of(2, 0), pos(state, 0));
        assertEquals(Point.of(0, 0), pos(state, 6));
        assertEquals(".#0", row(state));
    }

    @Test
    void swapOnCooldownIsValidAndDoesNothing() {
        GameState state = state("a..d");
        command(state, 6, "SWAP");
        assertEquals(1, state.playTurn(1).getSwaps().size());
        for (int turn = 2; turn <= 1 + Rules.SWAP_COOLDOWN; turn++) {
            assertEquals(Rules.SWAP_COOLDOWN - (turn - 2), state.getRobot(6).getSwapCooldown(), "turn " + turn);
            assertTrue(state.playTurn(turn).getSwaps().isEmpty(), "turn " + turn);
        }
        assertEquals(0, state.getRobot(6).getSwapCooldown());
        assertEquals(1, state.playTurn(2 + Rules.SWAP_COOLDOWN).getSwaps().size());
    }

    @Test
    void swapPullsThePainterOffAnEnemyBombAndTheAttackerSetsItOff() {
        // swaps (step 5) come before the trap (step 6.1): the attacker now stands on the enemy bomb
        GameState state = state(".a....d");
        addBomb(state, 3, Point.of(2, 0), Direction.UP);
        command(state, 0, "MOVE RIGHT");
        command(state, 6, "SWAP");
        TurnResult result = state.playTurn(1);
        assertEquals(Point.of(6, 0), pos(state, 0));
        assertEquals(Point.of(2, 0), pos(state, 6));
        assertEquals(List.of(6), result.getExplosions().get(0).getStunnedRobotIds());
        assertEquals(0, state.getRobot(0).getStun());
        assertEquals("..3...0", row(state));
    }

    // ------------------------------------------------------------------ bombs

    @Test
    void perpendicularBombsDoNotCollide() {
        GameState state = state("...", "...", "...");
        Bomb right = addBomb(state, 2, Point.of(0, 1), Direction.RIGHT);
        Bomb up = addBomb(state, 3, Point.of(1, 1), Direction.UP);
        TurnResult result = state.playTurn(1);
        assertEquals(1, result.getExplosions().size());
        Explosion explosion = result.getExplosions().get(0);
        assertEquals(up.getId(), explosion.getBombId());
        assertEquals(Explosion.Cause.WALL, explosion.getCause());
        assertEquals(Point.of(1, 0), explosion.getImpact());
        assertEquals(List.of(right), state.getBombs());
        assertEquals(Point.of(2, 1), right.getPosition());
    }

    @Test
    void bombsRollingInATrainDoNotCollide() {
        GameState state = state("........");
        Bomb first = addBomb(state, 2, Point.of(0, 0), Direction.RIGHT);
        Bomb second = addBomb(state, 3, Point.of(1, 0), Direction.RIGHT);
        TurnResult result = state.playTurn(1);
        assertTrue(result.getExplosions().isEmpty());
        assertEquals(Point.of(2, 0), first.getPosition());
        assertEquals(Point.of(3, 0), second.getPosition());
    }

    @Test
    void bombEnteringTheSquareOfACrossingBombExplodesThere() {
        // "a bomb entering ... the square of a bomb exploding in place, explodes on that square"
        GameState state = state("......");
        addBomb(state, 2, Point.of(1, 0), Direction.RIGHT);
        addBomb(state, 3, Point.of(2, 0), Direction.LEFT);
        Bomb third = addBomb(state, 3, Point.of(3, 0), Direction.LEFT);
        TurnResult result = state.playTurn(1);
        assertEquals(3, result.getExplosions().size());
        assertTrue(state.getBombs().isEmpty());
        Explosion last = result.getExplosions().stream().filter(e -> e.getBombId() == third.getId()).findFirst()
                .orElseThrow();
        assertEquals(Point.of(2, 0), last.getImpact());
        assertEquals(1, last.getSubStep());
        assertEquals(Explosion.Cause.BOMB, last.getCause());
    }

    @Test
    void bombRollingOntoAPortalSquareHoldingARobotGoesThroughTheLinkedPortal() {
        // DESIGN 6.2.4: "rules 3, 5 and 6 then apply on the exit square" - the robot on the entrance is not hit
        GameState state = state("A...P..P..");
        place(state, 3, 4, 0);
        Bomb bomb = addBomb(state, 2, Point.of(3, 0), Direction.RIGHT);
        TurnResult result = state.playTurn(1);
        assertTrue(result.getExplosions().isEmpty());
        assertEquals(Point.of(8, 0), bomb.getPosition());
        assertEquals(0, state.getRobot(3).getStun());
    }

    @Test
    void launcherStillOnItsBombIsHitWhenAnotherBombCrossesIt() {
        // technical rules: "two bombs crossing each other both explode, each on its own square" - so the
        // launcher standing on its new bomb is hit, not only when "a wall blocks it right away"
        GameState state = state("d.....");
        command(state, 6, "BOMB RIGHT");
        state.playTurn(1);
        command(state, 6, "WAIT");
        addBomb(state, 3, Point.of(1, 0), Direction.LEFT);
        TurnResult result = state.playTurn(2);
        assertEquals(2, result.getExplosions().size());
        assertTrue(result.getExplosions().stream().allMatch(e -> e.getCause() == Explosion.Cause.BOMB));
        assertEquals(Rules.STUN_DURATION, state.getRobot(6).getStun());
    }

    @Test
    void fuseOfTwoExplodesAfterTwoSquaresOnTheNextTurn() {
        GameState state = state("d.......");
        command(state, 6, "BOMB RIGHT 2");
        state.playTurn(1);
        command(state, 6, "WAIT");
        TurnResult result = state.playTurn(2);
        assertEquals(1, result.getExplosions().size());
        Explosion explosion = result.getExplosions().get(0);
        assertEquals(Point.of(2, 0), explosion.getImpact());
        assertEquals(2, explosion.getSubStep());
        assertEquals(Explosion.Cause.FUSE, explosion.getCause());
    }

    @Test
    void hugeFuseBombRollsUntilTheWall() {
        GameState state = state("d.....");
        command(state, 6, "BOMB RIGHT 999999999");
        state.playTurn(1);
        command(state, 6, "WAIT");
        state.playTurn(2);
        assertEquals(999999997, state.getBombs().get(0).getFuse());
        state.playTurn(3);
        TurnResult result = state.playTurn(4);
        assertEquals(1, result.getExplosions().size());
        assertEquals(Explosion.Cause.WALL, result.getExplosions().get(0).getCause());
        assertEquals(Point.of(5, 0), result.getExplosions().get(0).getImpact());
    }

    @Test
    void fuseIsVisibleToTheBombTeamAndHiddenFromTheEnemies() {
        // "fuse: ... -1 if it has no fuse or if it belongs to the other team (enemy fuses are hidden)"
        GameState state = state("....");
        Bomb bomb = state.addBomb(2, Point.of(1, 0), Direction.RIGHT, 3);
        assertEquals("0 0 1 0 R 3", bomb.toInputLine(2));
        assertEquals("0 1 1 0 R 3", bomb.toInputLine(0));
        assertEquals("0 2 1 0 R -1", bomb.toInputLine(3));
        assertEquals("0 3 1 0 R -1", bomb.toInputLine(1));
    }

    @Test
    void attackerHitByARollingBombLaunchesNothingAndItsBombIsStillReady() {
        GameState state = state("...D...");
        addBomb(state, 2, Point.of(1, 0), Direction.RIGHT);
        command(state, 9, "BOMB LEFT");
        TurnResult result = state.playTurn(1);
        assertTrue(result.getLaunches().isEmpty());
        assertEquals(0, state.getRobot(9).getBombCooldown());
        assertEquals(Rules.STUN_DURATION, state.getRobot(9).getStun());
    }

    @Test
    void robotHitByABombIgnoresItsCommandsForThreeTurns() {
        // "A robot hit by a bomb on turn t ignores its commands on turns t+1 to t+3"
        GameState state = state("A......");
        addBomb(state, 2, Point.of(1, 0), Direction.RIGHT);
        place(state, 3, 3, 0);
        state.playTurn(1);
        assertEquals("..22...", row(state));
        command(state, 3, "MOVE RIGHT");
        for (int turn = 2; turn <= 4; turn++) {
            state.playTurn(turn);
            assertEquals(Point.of(3, 0), pos(state, 3), "turn " + turn);
            assertEquals("..22...", row(state), "turn " + turn);
        }
        state.playTurn(5);
        assertEquals(Point.of(4, 0), pos(state, 3));
        assertEquals("..221..", row(state));
    }

    // ------------------------------------------------------------------ paint

    @Test
    void painterAndAnAllyConeOnTheSameSquareGiveItToTheTeam() {
        // "With an ally bomb the square becomes your team's" (DESIGN: lowest player index)
        GameState state = state(
                "a..",
                "...",
                "#..");
        addBomb(state, 2, Point.of(0, 1), Direction.DOWN);
        state.playTurn(1);
        assertArrayEquals(new String[] {"02.", "2..", "#.."}, rows(state));
        assertEquals(3, state.teamScore(0));
    }

    // ------------------------------------------------------------------ crashes and input

    @Test
    void robotsOfACrashedPlayerStopBeingObstaclesAtOnce() {
        GameState state = state("aAD.");
        state.crash(1);
        state.crash(3);
        command(state, 0, "MOVE RIGHT");
        state.playTurn(1);
        assertEquals(Point.of(1, 0), pos(state, 0));
        assertEquals(List.of(0), state.getRobots().stream().map(Robot::getId).collect(Collectors.toList()));
        assertFalse(state.robotAt(Point.of(2, 0)).isPresent());
    }

    @Test
    void turnInputListsRobotsAndBombsByIncreasingIdWithTheTeamScores() {
        GameState state = state("D.d.a.A", "2.3....");
        addBomb(state, 3, Point.of(1, 0), Direction.DOWN);
        addBomb(state, 2, Point.of(3, 1), Direction.UP);
        List<String> lines = GameSetup.turnInput(state, 1, 7);
        assertEquals("7", lines.get(0));
        assertEquals("1 1", lines.get(1));
        assertEquals(List.of(".......", "1.0...."), lines.subList(2, 4));
        assertEquals("4", lines.get(4));
        assertEquals(List.of(0, 3, 6, 9), lines.subList(5, 9).stream()
                .map(l -> Integer.parseInt(l.split(" ")[0])).collect(Collectors.toList()));
        assertEquals("3 0 6 0 0 0 0 0", lines.get(6), "the reader's own robot");
        assertEquals("2", lines.get(9));
        assertEquals("0 1 1 0 D -1", lines.get(10));
        assertEquals("1 3 3 1 U -1", lines.get(11));
    }

    @Test
    void dashEventsReportTheirLengthAndNoTackleAgainstWalls() {
        GameState state = state("#d..#");
        command(state, 6, "DASH LEFT");
        DashEvent dash = state.playTurn(1).getDashes().get(0);
        assertEquals(0, dash.getLength());
        assertFalse(dash.isTackle());
        assertEquals(Rules.DASH_COOLDOWN, state.getRobot(6).getDashCooldown());
    }
}
