package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.GameSetup;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * What the Game Protocol section of the statements promises for the values of the input, checked on the lines
 * the referee really builds (GameSetup.turnInput): fuse, cooldowns (c set on turn t: usable again on turn
 * t+c+1), stun durations and where a freshly launched bomb is listed.
 */
class ProtocolSemanticsTest {

    private static final int ATTACKER_2 = 6; // 'd'
    private static final int ATTACKER_3 = 9; // 'D'

    private static String[] robotLine(GameState s, int reader, int robotId) {
        List<String> lines = GameSetup.turnInput(s, reader, 1);
        int h = s.getBoard().getHeight();
        int count = Integer.parseInt(lines.get(2 + h));
        for (int i = 0; i < count; i++) {
            String[] f = lines.get(3 + h + i).split(" ");
            if (Integer.parseInt(f[0]) == robotId) {
                return f;
            }
        }
        throw new AssertionError("robot " + robotId + " not in the input");
    }

    private static List<String> bombLines(GameState s, int reader) {
        List<String> lines = GameSetup.turnInput(s, reader, 1);
        int h = s.getBoard().getHeight();
        int robots = Integer.parseInt(lines.get(2 + h));
        int bombs = Integer.parseInt(lines.get(3 + h + robots));
        return lines.subList(4 + h + robots, 4 + h + robots + bombs);
    }

    @Test
    void fuseIsTheNumberOfSquaresTheBombCanStillRoll() {
        GameState s = state("d.........");
        command(s, ATTACKER_2, "BOMB RIGHT 5");
        s.playTurn(1);
        // listed on its launcher's square, before it moves, with the full fuse
        assertEquals("0 0 0 0 R 5", bombLines(s, 2).get(0).replaceFirst(" \\d ", " 0 "));
        s.playTurn(2);
        assertEquals("0 0 2 0 R 3", bombLines(s, 2).get(0).replaceFirst(" \\d ", " 0 "));
        s.playTurn(3);
        assertEquals("0 0 4 0 R 1", bombLines(s, 2).get(0).replaceFirst(" \\d ", " 0 "));
        s.playTurn(4);
        assertTrue(bombLines(s, 2).isEmpty(), "exploded after rolling exactly 5 squares");
    }

    @Test
    void bombOwnerIsRelativeAndEnemyFuseHidden() {
        GameState s = state("d.........");
        command(s, ATTACKER_2, "BOMB RIGHT 5");
        s.playTurn(1);
        // owner player 2: reader 2 -> 0, reader 0 (ally painter) -> 1, readers 1 and 3 -> 2 / 3
        assertEquals("0 0 0 0 R 5", bombLines(s, 2).get(0));
        assertEquals("0 1 0 0 R 5", bombLines(s, 0).get(0));
        assertEquals("0 3 0 0 R -1", bombLines(s, 1).get(0));
        assertEquals("0 2 0 0 R -1", bombLines(s, 3).get(0));
    }

    @Test
    void bombWithoutFuseReadsMinusOne() {
        GameState s = state("d.........");
        command(s, ATTACKER_2, "BOMB RIGHT");
        s.playTurn(1);
        assertEquals("0 0 0 0 R -1", bombLines(s, 2).get(0));
    }

    @Test
    void cooldownCSetOnTurnTIsZeroAgainOnTurnTPlusCPlusOne() {
        GameState s = state("d.........", "..........");
        command(s, ATTACKER_2, "BOMB DOWN 1");
        s.playTurn(1); // t = 1
        // input of turn 2 shows 8, turn 3 shows 7 ... turn 10 = t + 8 + 1 shows 0
        for (int turn = 2; turn <= 10; turn++) {
            assertEquals(String.valueOf(Math.max(0, 8 - (turn - 2))), robotLine(s, 2, ATTACKER_2)[5], "turn " + turn);
            command(s, ATTACKER_2, "WAIT");
            s.playTurn(turn);
        }
    }

    @Test
    void dashAndSwapCooldownsFollowTheSameRule() {
        GameState s = state("a.d.........", "............");
        command(s, ATTACKER_2, "DASH RIGHT");
        command(s, 0, "DASH RIGHT");
        s.playTurn(1);
        assertEquals("2", robotLine(s, 2, ATTACKER_2)[6], "attacker dash cooldown");
        assertEquals("7", robotLine(s, 0, 0)[6], "painter dash cooldown");
        s.playTurn(2);
        s.playTurn(3);
        assertEquals("0", robotLine(s, 2, ATTACKER_2)[6], "attacker dash ready on turn 1 + 2 + 1");
        assertEquals("5", robotLine(s, 0, 0)[6]);
        command(s, ATTACKER_2, "SWAP 0");
        s.playTurn(4);
        assertEquals("6", robotLine(s, 2, ATTACKER_2)[7], "swap cooldown");
    }

    @Test
    void stunLengthsSeenInTheInput() {
        // bomb: stun 3 shown on the three following turns' inputs (3, 2, 1) then 0
        GameState s = state("d.......E", "........."); // E = robot 10 of player 3 (attacker)
        command(s, ATTACKER_2, "BOMB RIGHT");
        s.playTurn(1);
        s.playTurn(2);
        s.playTurn(3);
        s.playTurn(4);
        s.playTurn(5); // launched on turn 1, rolls 2 squares per turn: reaches x = 8 on turn 5
        int stun = Integer.parseInt(robotLine(s, 3, 10)[4]);
        assertEquals(3, stun, "stun right after a hit");
        s.playTurn(6);
        assertEquals("2", robotLine(s, 3, 10)[4]);
        s.playTurn(7);
        assertEquals("1", robotLine(s, 3, 10)[4]);
        s.playTurn(8);
        assertEquals("0", robotLine(s, 3, 10)[4]);
    }

    @Test
    void tackleStunIsOneTurn() {
        GameState s = state("d.E.......");
        command(s, ATTACKER_2, "DASH RIGHT");
        s.playTurn(1);
        assertEquals("1", robotLine(s, 3, 10)[4]);
        s.playTurn(2);
        assertEquals("0", robotLine(s, 3, 10)[4]);
    }
}
