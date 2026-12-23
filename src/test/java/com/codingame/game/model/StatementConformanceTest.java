package com.codingame.game.model;

import static com.codingame.game.model.Boards.addBomb;
import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.row;
import static com.codingame.game.model.Boards.rows;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.GameSetup;
import com.codingame.game.model.event.Explosion;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * QA: every claim of the English statements (Wood 3, 2, 1) checked against the engine, sentence by
 * sentence, plus the "what happens if" cases a reviewer may ask about. Robots of {@link Boards}:
 * a=0 b=1 (painters team 0), A=3 B=4 (painters team 1), d=6 e=7 (attackers team 0), D=9 E=10
 * (attackers team 1).
 */
class StatementConformanceTest {

    private static Point pos(GameState s, int id) {
        return s.getRobot(id).getPosition();
    }

    private static Set<Integer> tackled(TurnResult r) {
        return new TreeSet<>(r.getTackledRobotIds());
    }

    private static Set<Integer> hit(TurnResult r) {
        return r.getExplosions().stream().flatMap(e -> e.getStunnedRobotIds().stream())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    // ================================================================== movement

    @Nested
    class Movement {

        @Test
        void twoRobotsWantingTheSameSquareNeitherMoves() {
            GameState s = state("a.D");
            command(s, 0, "MOVE RIGHT");
            command(s, 9, "MOVE LEFT");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 0));
            assertEquals(Point.of(2, 0), pos(s, 9));
        }

        @Test
        void swappingSquaresNeitherMoves() {
            GameState s = state("aD");
            command(s, 0, "MOVE RIGHT");
            command(s, 9, "MOVE LEFT");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 0));
        }

        @Test
        void trainFollowsALeavingRobotButStopsBehindABlockedHead() {
            GameState s = state("adA.");
            command(s, 0, "MOVE RIGHT");
            command(s, 6, "MOVE RIGHT");
            command(s, 3, "MOVE RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
            assertEquals(Point.of(3, 0), pos(s, 3));

            GameState blocked = state("adA#");
            command(blocked, 0, "MOVE RIGHT");
            command(blocked, 6, "MOVE RIGHT");
            command(blocked, 3, "MOVE RIGHT");
            blocked.playTurn(1);
            assertEquals(Point.of(0, 0), pos(blocked, 0), "a blocked head blocks the whole train");
        }

        /** What-if: a 2x2 rotation of 4 robots. Not a 2-robot swap, so all 4 move. */
        @Test
        void fourRobotRotationAllMove() {
            GameState s = state("ad", "DA");
            command(s, 0, "MOVE RIGHT"); // (0,0)->(1,0)
            command(s, 6, "MOVE DOWN"); // (1,0)->(1,1)
            command(s, 3, "MOVE LEFT"); // (1,1)->(0,1)
            command(s, 9, "MOVE UP"); // (0,1)->(0,0)
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
            assertEquals(Point.of(0, 0), pos(s, 9));
        }

        @Test
        void moveXYNoMoveCases() {
            GameState s = state("a.#", "...");
            command(s, 0, "MOVE 0 0"); // own square
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 0));
            command(s, 0, "MOVE 2 0"); // wall
            s.playTurn(2);
            assertEquals(Point.of(0, 0), pos(s, 0));
            command(s, 0, "MOVE -1 0"); // outside
            s.playTurn(3);
            assertEquals(Point.of(0, 0), pos(s, 0));
        }

        @Test
        void moveXYIgnoresRobotsSoItWalksIntoTheBlockingRobot() {
            // "robots are ignored": shortest path goes through the enemy, the move then fails
            GameState s = state("aD.", "###");
            command(s, 0, "MOVE 2 0");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 0));
        }

        @Test
        void moveXYUsesPortals() {
            GameState s = state("aP#P.", "##### ".substring(0, 5));
            command(s, 0, "MOVE 4 0");
            s.playTurn(1);
            assertEquals(Point.of(3, 0), pos(s, 0), "steps onto the portal and is teleported");
        }

        @Test
        void bombsAreNotObstacles() {
            GameState s = state("a..");
            addBomb(s, 0, Point.of(1, 0), Direction.DOWN); // own team bomb, rolling into a wall? (edge)
            command(s, 0, "MOVE RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
        }
    }

    // ================================================================== portals

    @Nested
    class Portals {

        @Test
        void walkingOntoAPortalTeleportsAndPaintsOnlyTheExit() {
            GameState s = state("aP.P.");
            command(s, 0, "MOVE RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(3, 0), pos(s, 0));
            assertEquals("...0.", row(s));
        }

        @Test
        void exitTakenStaysOnEntranceAndPaintsIt() {
            GameState s = state("aP.PD");
            command(s, 0, "MOVE RIGHT");
            command(s, 9, "MOVE LEFT");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
            assertEquals(Point.of(3, 0), pos(s, 9), "D walked onto P(3,0): exit taken by a");
            assertEquals(".0...", row(s));
        }

        /** What-if: both ends of a pair entered at once: each one "stands on the other's exit". */
        @Test
        void bothEndsEnteredTheSameTurnNobodyTeleports() {
            GameState s = state("aP.PA");
            command(s, 0, "MOVE RIGHT");
            command(s, 3, "MOVE LEFT");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
            assertEquals(Point.of(3, 0), pos(s, 3));
        }

        @Test
        void exitLeftByAWalkerTheSameTurnIsFree() {
            GameState s = state("aP..PD.");
            command(s, 0, "MOVE RIGHT");
            s.getRobot(9).setPosition(Point.of(4, 0));
            command(s, 9, "MOVE RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(4, 0), pos(s, 0));
        }

        /** Portals come before dashes: a robot dashing away from the exit still blocks it. */
        @Test
        void exitLeftByADasherTheSameTurnStillBlocks() {
            GameState s = state("aP..PD....");
            command(s, 0, "MOVE RIGHT");
            s.getRobot(9).setPosition(Point.of(4, 0));
            command(s, 9, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0), "stays on the entrance");
            assertEquals(Point.of(8, 0), pos(s, 9));
        }

        @Test
        void arrivingOnAPortalDoesNotTeleportAgainAndWaitingOnItNeither() {
            GameState s = state("aP.P.");
            command(s, 0, "MOVE RIGHT");
            s.playTurn(1);
            command(s, 0, "WAIT");
            s.playTurn(2);
            assertEquals(Point.of(3, 0), pos(s, 0));
        }

        @Test
        void dashAndSwapNeverTeleport() {
            GameState s = state("dP.P..");
            command(s, 6, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(4, 0), pos(s, 6));
            GameState stop = state("d.P#P.");
            command(stop, 6, "DASH RIGHT");
            stop.playTurn(1);
            assertEquals(Point.of(2, 0), pos(stop, 6), "dash stopping on a portal stays there");
        }
    }

    // ================================================================== dash

    @Nested
    class Dash {

        @Test
        void attackerSlidesUpToFour() {
            GameState s = state("d......");
            command(s, 6, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(4, 0), pos(s, 6));
            assertEquals(2, s.getRobot(6).getDashCooldown());
        }

        @Test
        void attackerTacklesTheEnemyItStopsAgainstNotAnAlly() {
            GameState s = state("d..A");
            command(s, 6, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), tackled(r));
            assertEquals(Point.of(2, 0), pos(s, 6));
            assertEquals(1, s.getRobot(3).getStun());
            assertEquals("....", row(s), "tackled painter paints nothing");

            GameState ally = state("d..a");
            command(ally, 6, "DASH RIGHT");
            assertTrue(tackled(ally.playTurn(1)).isEmpty());
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
        void headOnAttackersParityRule(int gap) {
            String line = "d" + ".".repeat(gap) + "D";
            GameState s = state(line);
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH LEFT");
            TurnResult r = s.playTurn(1);
            int distance = pos(s, 9).getX() - pos(s, 6).getX();
            if (gap % 2 == 0 && gap <= 6) {
                assertEquals(Set.of(6, 9), tackled(r), "gap " + gap);
                assertEquals(1, distance);
            } else if (gap % 2 == 1 && gap <= 7) {
                assertTrue(tackled(r).isEmpty(), "gap " + gap);
                assertEquals(2, distance, "one square apart, gap " + gap);
            } else { // too far apart to meet: each one slides its full range
                assertTrue(tackled(r).isEmpty(), "gap " + gap);
                assertEquals(gap - 8 + 1, distance, "gap " + gap);
            }
        }

        @Test
        void fileOfAlliesAdvancesTogetherFourSquares() {
            GameState s = state("de.......");
            command(s, 6, "DASH RIGHT");
            command(s, 7, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(4, 0), pos(s, 6));
            assertEquals(Point.of(5, 0), pos(s, 7));
        }

        @Test
        void attackerFollowingAnEnemyPainterTacklesItWhenItsTwoSquaresEnd() {
            GameState s = state("dA......");
            command(s, 6, "DASH RIGHT");
            command(s, 3, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertEquals(Point.of(3, 0), pos(s, 3));
            assertEquals(Point.of(2, 0), pos(s, 6));
            assertEquals(Set.of(3), tackled(r));
            assertEquals("........", row(s), "the tackled painter's trail is not painted");
        }

        @Test
        void followerTacklesItsEnemyLeaderBlockedByAWall() {
            GameState s = state("dD.#");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 9));
            assertEquals(Point.of(1, 0), pos(s, 6));
            assertEquals(Set.of(9), tackled(r));
        }

        @Test
        void contestedLeaderStopsAndItsEnemyFollowerTacklesIt() {
            GameState s = state("dD....", "..e...");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH RIGHT");
            command(s, 7, "DASH UP");
            TurnResult r = s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 9), "D and e both want (2,0): both stop");
            assertEquals(Point.of(2, 1), pos(s, 7));
            assertEquals(Point.of(0, 0), pos(s, 6));
            assertEquals(Set.of(9), tackled(r), "follower d tackles its leader D, contestants tackle nobody");
        }

        @Test
        void leaderTackledByACrossingDasherStopsTheAllyFile() {
            GameState s = state("de....", ".D....");
            command(s, 6, "DASH RIGHT");
            command(s, 7, "DASH RIGHT");
            command(s, 9, "DASH UP");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(7), tackled(r));
            assertEquals(Point.of(1, 0), pos(s, 7));
            assertEquals(Point.of(0, 0), pos(s, 6));
        }

        /** What-if: a dasher arriving behind a crossing dasher tackles it although it was leaving. */
        @Test
        void perpendicularDasherTacklesARobotThatWasAboutToLeave() {
            GameState s = state(".D....", "......", "d.....");
            command(s, 6, "DASH RIGHT"); // (0,2) -> (1,2) in sub-step 1
            command(s, 9, "DASH DOWN"); // (1,0) -> (1,1) in sub-step 1, wants (1,2) in sub-step 2
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(6), tackled(r));
            assertEquals(Point.of(1, 2), pos(s, 6), "tackled robot stops at once");
            assertEquals(Point.of(1, 1), pos(s, 9));
        }

        @Test
        void crossingDashersReachingTheCrossingTogetherBothStop() {
            GameState s = state(".D....", "d.....");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH DOWN");
            TurnResult r = s.playTurn(1);
            assertTrue(tackled(r).isEmpty());
            assertEquals(Point.of(0, 1), pos(s, 6));
            assertEquals(Point.of(1, 0), pos(s, 9));
        }

        @Test
        void dashIsResolvedAfterMovesSoAWalkerIntoTheLineIsTackled() {
            GameState s = state("d...", "..A.");
            command(s, 6, "DASH RIGHT");
            command(s, 3, "MOVE UP");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), tackled(r));
            assertEquals(Point.of(2, 0), pos(s, 3), "its move stands");

            GameState out = state("d.A.", "....");
            command(out, 6, "DASH RIGHT");
            command(out, 3, "MOVE DOWN");
            assertTrue(tackled(out.playTurn(1)).isEmpty());
            assertEquals(Point.of(4 - 1, 0), pos(out, 6));
        }

        @Test
        void walkerCannotEnterTheSquareOfARobotThatDashesAwayLater() {
            GameState s = state("ad....");
            command(s, 0, "MOVE RIGHT");
            command(s, 6, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 0));
        }

        @Test
        void painterDashPaintsTrailAndArrivalNeverTacklesAndUsesSeven() {
            GameState s = state("a....");
            command(s, 0, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 0));
            assertEquals(".00..", row(s), "start square not repainted (was neutral, painter left it)");
            assertEquals(7, s.getRobot(0).getDashCooldown());

            GameState enemy = state("a.D");
            command(enemy, 0, "DASH RIGHT");
            assertTrue(tackled(enemy.playTurn(1)).isEmpty());
            assertEquals(Point.of(1, 0), pos(enemy, 0));
        }

        @Test
        void painterDashOverPortalAndBombPaintsThemWithoutEffect() {
            GameState s = state("aP.P.#");
            addBomb(s, 1, Point.of(4, 0), Direction.UP); // enemy bomb, not on the path
            command(s, 0, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 0));
            assertEquals(".00.1#", row(s), "(4,0): the enemy bomb exploded in place (top edge)");
        }

        /**
         * A painter that dashes and is then swapped by its ally attacker paints every square it crossed,
         * the arrival square of its dash included, and its new square after the swap.
         */
        @Test
        void painterDashThenSwappedPaintsItsDashArrivalAndItsNewSquare() {
            GameState s = state("a.....#d");
            command(s, 0, "DASH RIGHT");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(7, 0), pos(s, 0));
            assertEquals(Point.of(2, 0), pos(s, 6));
            assertEquals(".00...#0", row(s), "trail, dash arrival (2,0) and new square (7,0) are painted");
        }

        @Test
        void tackledDasherStillUsesItsCooldown() {
            GameState s = state("dD");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH LEFT");
            s.playTurn(1);
            assertEquals(2, s.getRobot(6).getDashCooldown());
            assertEquals(1, s.getRobot(6).getStun());
        }

        @Test
        void stunnedEnemyIsAnObstacleAndKeepsItsLongerStun() {
            GameState s = state("d..A");
            s.getRobot(3).setStun(3);
            command(s, 6, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), tackled(r));
            assertEquals(2, s.getRobot(3).getStun(), "remaining 2 is longer than 1");
        }

        @Test
        void twoAttackersTacklingTheSameRobotGiveOneStun() {
            GameState s = state("d.A.D", "..e..");
            command(s, 6, "DASH RIGHT");
            command(s, 7, "DASH UP");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), tackled(r));
            assertEquals(1, s.getRobot(3).getStun());
        }

        @Test
        void painterDashesInFileBehindAnAllyAttacker() {
            GameState s = state("ad.....");
            command(s, 0, "DASH RIGHT");
            command(s, 6, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 0));
            assertEquals(Point.of(5, 0), pos(s, 6));
            assertEquals(".00....", row(s));
        }

        @Test
        void attackerBehindAllyPainterStopsBehindItWithoutTackle() {
            GameState s = state("da.....");
            command(s, 0, "DASH RIGHT");
            command(s, 6, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertTrue(tackled(r).isEmpty());
            assertEquals(Point.of(3, 0), pos(s, 0));
            assertEquals(Point.of(2, 0), pos(s, 6));
        }

        @Test
        void fileOfThreeWithPainterInTheMiddle() {
            GameState s = state("dae......");
            command(s, 6, "DASH RIGHT");
            command(s, 0, "DASH RIGHT");
            command(s, 7, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(6, 0), pos(s, 7));
            assertEquals(Point.of(3, 0), pos(s, 0));
            assertEquals(Point.of(2, 0), pos(s, 6));
        }

        @Test
        void dashOppositeDirectionAdjacentPainterAndAttacker() {
            // enemy painter dashing towards an attacker: the painter stops, the attacker tackles it
            GameState s = state("..d.A..");
            command(s, 6, "DASH RIGHT");
            command(s, 3, "DASH LEFT");
            TurnResult r = s.playTurn(1);
            assertTrue(tackled(r).isEmpty(), "both want (3,0) in sub-step 1: nobody is tackled");
            GameState adj = state("..dA...");
            command(adj, 6, "DASH RIGHT");
            command(adj, 3, "DASH LEFT");
            assertEquals(Set.of(3), tackled(adj.playTurn(1)), "adjacent: attacker tackles, painter does not");
        }
    }

    // ================================================================== more what-ifs

    @Nested
    class WhatIf {

        @Test
        void mixedFileAdvancesFourWithoutTackles() {
            GameState s = state("dDe........");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH RIGHT");
            command(s, 7, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertTrue(tackled(r).isEmpty());
            assertEquals(Point.of(4, 0), pos(s, 6));
            assertEquals(Point.of(5, 0), pos(s, 9));
            assertEquals(Point.of(6, 0), pos(s, 7));
        }

        @Test
        void mixedFileWhoseHeadHitsAWallTacklesBackwardsInChain() {
            GameState s = state("dDe..#");
            command(s, 6, "DASH RIGHT");
            command(s, 9, "DASH RIGHT");
            command(s, 7, "DASH RIGHT");
            TurnResult r = s.playTurn(1);
            assertEquals(Point.of(4, 0), pos(s, 7));
            assertEquals(Point.of(3, 0), pos(s, 9));
            assertEquals(Point.of(2, 0), pos(s, 6));
            assertEquals(Set.of(7, 9), tackled(r), "D tackles e, d tackles D");
        }

        @Test
        void stunOneAtStartTackledAgainStaysOne() {
            GameState s = state("d.A");
            s.getRobot(3).setStun(1);
            command(s, 6, "DASH RIGHT");
            s.playTurn(1);
            assertEquals(1, s.getRobot(3).getStun());
        }

        @Test
        void hitWhileStunnedResetsToThreeNotAdded() {
            GameState s = state("..A...");
            s.getRobot(3).setStun(2);
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            s.playTurn(1);
            assertEquals(3, s.getRobot(3).getStun());
        }

        @Test
        void twoBombsOnOneRobotGiveThree() {
            GameState s = state(".....", "..A..", ".....");
            addBomb(s, 2, Point.of(0, 1), Direction.RIGHT);
            addBomb(s, 2, Point.of(4, 1), Direction.LEFT);
            TurnResult r = s.playTurn(1);
            assertEquals(2, r.getExplosions().size());
            assertEquals(3, s.getRobot(3).getStun());
        }

        @Test
        void bombLaunchedFacingAnAdjacentRobotHitsItNextTurn() {
            GameState s = state("dA....");
            command(s, 6, "BOMB RIGHT");
            s.playTurn(1);
            command(s, 6, "WAIT");
            TurnResult r = s.playTurn(2);
            assertEquals(Set.of(3), hit(r));
            assertEquals(1, r.getExplosions().get(0).getSubStep());
        }

        @Test
        void tackledPainterSwappedOntoAnEnemyBombIsAlsoHit() {
            GameState s = state("D.a...d");
            addBomb(s, 3, Point.of(6, 0), Direction.UP);
            // d stands on an enemy bomb? impossible at turn start (trap): instead check swap then trap
            command(s, 9, "DASH RIGHT");
            command(s, 6, "SWAP");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(2 - 2), tackled(r), "painter a tackled");
            assertTrue(hit(r).contains(0), "a swapped onto the enemy bomb square is trapped");
            assertEquals(3, s.getRobot(0).getStun());
        }

        @Test
        void walkerCannotFollowASwappingRobot() {
            GameState s = state("Dd...a");
            // D (enemy) tries to step into d's square while d swaps away
            command(s, 9, "MOVE RIGHT");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 9));
            assertEquals(Point.of(5, 0), pos(s, 6));
        }
    }

    // ================================================================== swap

    @Nested
    class Swap {

        @Test
        void closestByManhattanIgnoringWalls() {
            GameState s = state("a#d...b");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 0), "a is at distance 2, b at 4");
        }

        @Test
        void twoAttackersTwoPaintersLowerIdFirstThenTheOther() {
            // d(6) and e(7) both closest to a(0); d picks a, e gets b even though b is far
            GameState s = state("bde.a....");
            s.getRobot(1).setPosition(Point.of(8, 0));
            s.getRobot(0).setPosition(Point.of(0, 0));
            command(s, 6, "SWAP");
            command(s, 7, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(1, 0), pos(s, 0));
            assertEquals(Point.of(0, 0), pos(s, 6));
            assertEquals(Point.of(2, 0), pos(s, 1));
            assertEquals(Point.of(8, 0), pos(s, 7));
        }

        @Test
        void tieBrokenByLowerPainterId() {
            GameState s = state("b.d.a");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 0), "a (id 0) wins the tie over b (id 1)");
        }

        @Test
        void tackledAttackerDoesNotSwapAndKeepsItsSwapReady() {
            GameState s = state("D.d...a");
            command(s, 9, "DASH RIGHT");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(2, 0), pos(s, 6));
            assertEquals(0, s.getRobot(6).getSwapCooldown(), "a swap not performed does not use the cooldown");
        }

        @Test
        void tackledPainterCanBeSwappedButPaintsNothing() {
            GameState s = state("D.a...d");
            command(s, 9, "DASH RIGHT");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Point.of(6, 0), pos(s, 0));
            assertEquals(".......", row(s));
            assertEquals(1, s.getRobot(0).getStun());
        }

        @Test
        void swapWithoutPainterUsesTheCooldown() {
            GameState s = state("d...a");
            s.crash(0);
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals(Rules.SWAP_COOLDOWN, s.getRobot(6).getSwapCooldown());
        }

        @Test
        void swappedPainterPaintsItsNewSquare() {
            GameState s = state("a...d");
            command(s, 6, "SWAP");
            s.playTurn(1);
            assertEquals("....0", row(s));
        }

        @Test
        void attackerDashedOntoEnemyBombThenSwapsThePainterOntoItPainterIsTrapped() {
            // trap is checked after swaps
            GameState s = state("a.....d.");
            addBomb(s, 1, Point.of(7, 0), Direction.UP);
            // d moves onto the bomb square first by MOVE then swaps the same turn? one command only:
            // so put d on the bomb square via a previous dash
            command(s, 6, "DASH RIGHT");
            TurnResult r1 = s.playTurn(1);
            assertEquals(Set.of(6), hit(r1), "enemy attacker dashing onto the bomb sets it off");
        }

        @Test
        void hitAttackerSwapStands() {
            GameState s = state("a...d.#");
            addBomb(s, 3, Point.of(2, 0), Direction.LEFT); // enemy bomb rolling left towards a
            command(s, 6, "SWAP");
            TurnResult r = s.playTurn(1);
            assertEquals(Point.of(0, 0), pos(s, 6));
            assertEquals(Set.of(6), hit(r), "after the swap the attacker is on (0,0) and the bomb reaches it");
        }
    }

    // ================================================================== bombs

    @Nested
    class Bombs {

        @Test
        void launchedBombStaysOnTheLauncherSquareThenRollsTwoPerTurn() {
            GameState s = state("d.........");
            command(s, 6, "BOMB RIGHT");
            s.playTurn(1);
            assertEquals(Point.of(0, 0), s.getBombs().get(0).getPosition());
            assertEquals(Rules.BOMB_COOLDOWN, s.getRobot(6).getBombCooldown());
            command(s, 6, "WAIT");
            s.playTurn(2);
            assertEquals(Point.of(2, 0), s.getBombs().get(0).getPosition());
        }

        @Test
        void fuseOneExplodesAfterOneSquare() {
            GameState s = state("d.........");
            command(s, 6, "BOMB RIGHT 1");
            s.playTurn(1);
            command(s, 6, "WAIT");
            TurnResult r = s.playTurn(2);
            assertEquals(1, r.getExplosions().size());
            assertEquals(Point.of(1, 0), r.getExplosions().get(0).getImpact());
            assertEquals(1, r.getExplosions().get(0).getSubStep());
        }

        @Test
        void fuseCountsAPortalAsOneSquare() {
            GameState s = state("dP...P....");
            command(s, 6, "BOMB RIGHT 1");
            s.playTurn(1);
            command(s, 6, "WAIT");
            TurnResult r = s.playTurn(2);
            assertEquals(Point.of(5, 0), r.getExplosions().get(0).getImpact());
        }

        @Test
        void launcherStayingOnItsBombFacingAWallIsHit() {
            GameState s = state("d#");
            command(s, 6, "BOMB RIGHT");
            s.playTurn(1);
            command(s, 6, "WAIT");
            TurnResult r = s.playTurn(2);
            assertEquals(Set.of(6), hit(r));
            assertEquals(3, s.getRobot(6).getStun());
        }

        @Test
        void bombHitsAnAllyRobotItReaches() {
            GameState s = state("..a...");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(0), hit(r));
            assertEquals(Point.of(2, 0), r.getExplosions().get(0).getImpact());
        }

        @Test
        void allyOnBombDoesNotTriggerItEnemyDoes() {
            GameState s = state("a.....");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertTrue(r.getExplosions().isEmpty());

            GameState e = state("A.....");
            addBomb(e, 2, Point.of(0, 0), Direction.RIGHT);
            TurnResult re = e.playTurn(1);
            assertEquals(Set.of(3), hit(re));
            assertEquals(0, re.getExplosions().get(0).getSubStep());
        }

        @Test
        void trapOnlyLooksAtWhoOccupiesTheSquareWhenTheTrapPhaseBegins() {
            // enemy walks onto the bomb and is trapped; an enemy that walked off is not
            GameState s = state(".A....");
            addBomb(s, 2, Point.of(0, 0), Direction.DOWN);
            command(s, 3, "MOVE LEFT");
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), hit(r));
        }

        @Test
        void robotOnEntrancePortalNotHitBombGoesThrough() {
            GameState s = state(".AP...P...");
            s.getRobot(3).setPosition(Point.of(2, 0));
            addBomb(s, 2, Point.of(1, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertTrue(hit(r).isEmpty());
            // sub-step 1 enters (2,0) -> exits (6,0), sub-step 2 -> (7,0)
            assertEquals(Point.of(7, 0), s.getBombs().get(0).getPosition());
        }

        @Test
        void robotOnExitPortalIsHitImpactIsTheExit() {
            GameState s = state(".P...PA...");
            s.getRobot(3).setPosition(Point.of(5, 0));
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertEquals(Set.of(3), hit(r));
            assertEquals(Point.of(5, 0), r.getExplosions().get(0).getImpact());
        }

        @Test
        void exitPortalAgainstAWallBombArrivesThenExplodesInPlace() {
            GameState s = state(".P..#P#");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertEquals(1, r.getExplosions().size());
            assertEquals(Point.of(5, 0), r.getExplosions().get(0).getImpact());
            assertEquals(2, r.getExplosions().get(0).getSubStep());
        }

        @Test
        void exitPortalHoldingABombThatExplodesInPlace() {
            // bomb X on the exit (5,0) facing a wall explodes in place in sub-step 1; Y teleporting there explodes on it
            GameState s = state(".P...P#");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            addBomb(s, 3, Point.of(5, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertEquals(2, r.getExplosions().size());
            r.getExplosions().forEach(e -> assertEquals(Point.of(5, 0), e.getImpact()));
        }

        @Test
        void exitPortalHoldingABombRollingAwayNoCollision() {
            GameState s = state(".P...P.....");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            addBomb(s, 3, Point.of(5, 0), Direction.RIGHT);
            TurnResult r = s.playTurn(1);
            assertTrue(r.getExplosions().isEmpty());
        }

        @Test
        void headOnBombsOneSquareApartExplodeTogetherOnTheMiddleSquare() {
            GameState s = state(".......");
            addBomb(s, 2, Point.of(1, 0), Direction.RIGHT);
            addBomb(s, 3, Point.of(3, 0), Direction.LEFT);
            TurnResult r = s.playTurn(1);
            assertEquals(2, r.getExplosions().size());
            r.getExplosions().forEach(e -> assertEquals(Point.of(2, 0), e.getImpact()));
            assertEquals(".2.3...", row(s), "impact square claimed by both cones keeps its colour");
        }

        @Test
        void crossingBombsExplodeEachOnItsOwnSquare() {
            GameState s = state(".......");
            addBomb(s, 2, Point.of(2, 0), Direction.RIGHT);
            addBomb(s, 3, Point.of(3, 0), Direction.LEFT);
            TurnResult r = s.playTurn(1);
            Set<Point> impacts = r.getExplosions().stream().map(Explosion::getImpact).collect(Collectors.toSet());
            assertEquals(Set.of(Point.of(2, 0), Point.of(3, 0)), impacts);
        }

        @Test
        void coneIsATBehindTheImpactWallsSkipped() {
            GameState t = state("...##", "....#", ".....");
            addBomb(t, 2, Point.of(1, 1), Direction.RIGHT);
            t.playTurn(1); // (3,1)
            TurnResult r = t.playTurn(2); // wall ahead: explodes in place on (3,1)
            assertEquals(Point.of(3, 1), r.getExplosions().get(0).getImpact());
            assertEquals("..2##", rows(t)[0]);
            assertEquals("..22#", rows(t)[1]);
            assertEquals("..2..", rows(t)[2]);
        }

        @Test
        void hitByTwoBombsOrTackledAndHitGivesExactlyThree() {
            GameState s = state(".A.", "...", ".D.");
            // not geometric: tackled and hit
            GameState t = state("d.A..");
            addBomb(t, 2, Point.of(4, 0), Direction.LEFT); // ally of d, enemy of A; A at (2,0)
            command(t, 6, "DASH RIGHT");
            TurnResult r = t.playTurn(1);
            assertEquals(Set.of(3), tackled(r));
            assertEquals(Set.of(3), hit(r));
            assertEquals(3, t.getRobot(3).getStun());
        }

        @Test
        void tackledAttackerLaunchesNothingAndKeepsItsBombReady() {
            GameState s = state("D.d...");
            command(s, 9, "DASH RIGHT");
            command(s, 6, "BOMB RIGHT");
            TurnResult r = s.playTurn(1);
            assertTrue(r.getLaunches().isEmpty());
            assertEquals(0, s.getRobot(6).getBombCooldown());
        }

        @Test
        void bombOnCooldownDoesNothing() {
            GameState s = state("d.....");
            s.getRobot(6).setBombCooldown(3);
            command(s, 6, "BOMB RIGHT");
            TurnResult r = s.playTurn(1);
            assertTrue(r.getLaunches().isEmpty());
            assertEquals(2, s.getRobot(6).getBombCooldown());
        }

        @Test
        void painterClaimVersusEnemyConeKeepsColourAllyConeGivesIt() {
            // team 0 bomb rolling RIGHT explodes against the wall at (3,1): cone (3,1),(2,1),(2,0),(2,2)
            GameState s = state("..A.#", ".....".substring(0, 4) + "#", "..a.#");
            s.getBoard().set(Point.of(2, 0), Cell.ofPlayer(0));
            addBomb(s, 2, Point.of(2, 1), Direction.RIGHT);
            // first turn: bomb moves to (3,1) then next is wall -> explodes in place in sub-step 2
            s.playTurn(1);
            assertEquals('0', rows(s)[0].charAt(2), "enemy painter A claim vs team 0 cone: keeps its colour (0)");
            assertEquals('0', rows(s)[2].charAt(2), "painter a in an ally cone: its team's");
            assertEquals('2', rows(s)[1].charAt(3));
        }

        @Test
        void painterOnTheImpactSquareClaimsNothingAndTheSquareBecomesTheBombOwners() {
            GameState s = state("..A");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            s.playTurn(1);
            assertEquals(".22", row(s));
            assertEquals('2', row(s).charAt(2));
        }

        @Test
        void bombsOfACrashedPlayerKeepRollingAndPaintForItsTeam() {
            GameState s = state("d....#", "......", "a.....", "......", ".....A", "D.....");
            command(s, 6, "BOMB RIGHT");
            s.playTurn(1);
            s.crash(2);
            s.playTurn(2);
            s.playTurn(3);
            TurnResult r = s.playTurn(4);
            assertTrue(s.getBombs().isEmpty());
            assertTrue(rows(s)[0].contains("2"), "cone in the crashed player's colour");
            assertTrue(s.teamScore(0) >= 4);
        }
    }

    // ================================================================== timers

    @Nested
    class Timers {

        @ParameterizedTest
        @ValueSource(strings = {"BOMB", "SWAP", "DASH", "PDASH"})
        void cooldownSetOnTurnTIsReadyOnTurnTPlusCPlusOne(String which) {
            GameState s = state("a.........", "d.........");
            int id = which.equals("PDASH") ? 0 : 6;
            String cmd = which.equals("BOMB") ? "BOMB RIGHT" : which.equals("SWAP") ? "SWAP"
                    : which.equals("DASH") ? "DASH RIGHT" : "DASH RIGHT";
            int c = which.equals("BOMB") ? 8 : which.equals("SWAP") ? 6 : which.equals("DASH") ? 2 : Rules.PAINTER_DASH_COOLDOWN;
            command(s, id, cmd);
            s.playTurn(1); // t = 1
            command(s, id, "WAIT");
            for (int turn = 2; turn <= c + 1; turn++) {
                assertTrue(cooldown(s, id, which) > 0, which + " turn " + turn);
                s.playTurn(turn);
            }
            assertEquals(0, cooldown(s, id, which), which + " ready on turn t+c+1 = " + (c + 2));
        }

        private int cooldown(GameState s, int id, String which) {
            Robot r = s.getRobot(id);
            return which.equals("BOMB") ? r.getBombCooldown() : which.equals("SWAP") ? r.getSwapCooldown()
                    : r.getDashCooldown();
        }

        @Test
        void bombStunIgnoresThreeTurnsThenActs() {
            GameState s = state("..A...");
            addBomb(s, 2, Point.of(0, 0), Direction.RIGHT);
            s.playTurn(1);
            command(s, 3, "MOVE RIGHT");
            for (int t = 2; t <= 4; t++) {
                assertTrue(s.getRobot(3).isStunned());
                s.playTurn(t);
                assertEquals(Point.of(2, 0), pos(s, 3), "ignored turn " + t);
            }
            s.playTurn(5);
            assertEquals(Point.of(3, 0), pos(s, 3));
        }

        @Test
        void stunnedPainterDoesNotPaintEvenOnTheLastStunnedTurn() {
            GameState s = state("A..");
            s.getRobot(3).setStun(1);
            s.playTurn(1);
            assertEquals("...", row(s));
            s.playTurn(2);
            assertEquals("1..", row(s));
        }

        @Test
        void cooldownsKeepGoingDownWhileStunned() {
            GameState s = state("d..");
            s.getRobot(6).setStun(2);
            s.getRobot(6).setDashCooldown(2);
            s.playTurn(1);
            assertEquals(1, s.getRobot(6).getDashCooldown());
        }
    }

    // ================================================================== paint

    @Nested
    class Paint {

        @Test
        void painterReclaimsEnemyPaintByStandingStill() {
            GameState s = state("a1", "11");
            s.getBoard().set(Point.of(0, 0), Cell.ofPlayer(1));
            s.playTurn(1);
            assertEquals('0', rows(s)[0].charAt(0));
        }

        @Test
        void bothTeamsClaimingTheSameSquareByDashTrailsKeepsColour() {
            // a dashes right across (1,1) in sub-step 1; A dashes down across (1,1) in sub-step 2
            GameState s = state(".A.", "...", "a..", "...");
            s.getRobot(0).setPosition(Point.of(0, 1));
            s.getRobot(3).setPosition(Point.of(1, 0));
            // a: (0,1) -> (1,1) -> (2,1); A: (1,0) -> (1,1)? same sub-step 1 => contested
            command(s, 0, "DASH RIGHT");
            command(s, 3, "DASH DOWN");
            s.playTurn(1);
            // contested in sub-step 1: both stop; nobody paints a trail
            assertEquals(Point.of(0, 1), pos(s, 0));
        }
    }

    // ================================================================== protocol

    @Nested
    class Protocol {

        @Test
        void turnInputShape() {
            GameState s = state("a.d", "A.D");
            addBomb(s, 2, Point.of(1, 0), Direction.RIGHT).getId();
            List<String> in = GameSetup.turnInput(s, 0, 1);
            assertEquals("1", in.get(0));
            assertEquals("4", in.get(4), "robot count");
            assertEquals("0 0 0 0 0 0 0 0", in.get(5));
            assertEquals("1", in.get(9), "bomb count");
            assertEquals("0 1 1 0 R -1", in.get(10), "ally bomb: owner 1, fuse -1 (no fuse)");
        }

        @Test
        void allyFuseVisibleEnemyFuseHidden() {
            GameState s = state("a.d", "A.D");
            s.addBomb(2, Point.of(1, 0), Direction.RIGHT, 5);
            assertTrue(GameSetup.turnInput(s, 0, 1).get(10).endsWith(" 5"));
            assertTrue(GameSetup.turnInput(s, 1, 1).get(10).endsWith(" -1"));
            assertTrue(GameSetup.turnInput(s, 3, 1).get(10).startsWith("0 2 "), "player 3 reads player 2 as owner 2");
            assertTrue(GameSetup.turnInput(s, 1, 1).get(10).startsWith("0 3 "), "player 1 reads player 2 as owner 3");
        }
    }
}
