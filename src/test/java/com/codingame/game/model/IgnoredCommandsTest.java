package com.codingame.game.model;

import static com.codingame.game.model.Boards.command;
import static com.codingame.game.model.Boards.state;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Console lines of the valid commands that do nothing. */
class IgnoredCommandsTest {

    /** Plays one turn and returns the console lines. */
    private static List<String> play(GameState state) {
        IgnoredCommands ignored = new IgnoredCommands(state);
        return ignored.lines(state.playTurn(1), player -> "P" + player);
    }

    @ParameterizedTest
    @CsvSource({
        "MOVE -1 -1, outside the map",
        "MOVE 99 99, outside the map",
        "MOVE UP, outside the map",
        "MOVE LEFT, wall",
        "MOVE 0 0, wall",
        "MOVE 1 0, already there",
        "MOVE 5 0, unreachable",
        "SWAP 6, 'not the id of an ally painter, cooldown used'",
        "SWAP 7, 'not the id of an ally painter, cooldown used'",
        "SWAP 3, 'not the id of an ally painter, cooldown used'",
        "SWAP 42, 'not the id of an ally painter, cooldown used'",
        "DASH UP, 'blocked, cooldown used'"})
    void impossibleCommandsAreReported(String command, String reason) {
        GameState state = state("#d.e#a.A");
        command(state, 6, command);
        assertEquals(List.of("P2's robot 6: " + command + " ignored (" + reason + ")"), play(state));
    }

    @ParameterizedTest
    @ValueSource(strings = {"WAIT", "MOVE RIGHT", "MOVE 2 0", "MOVE 3 0", "DASH RIGHT", "BOMB LEFT", "SWAP 0"})
    void obeyedCommandsAreNotReported(String command) {
        GameState state = state("#d.e#a.A");
        command(state, 6, command);
        assertEquals(List.of(), play(state));
    }

    @Test
    void stunnedAndCooldownComeFirst() {
        GameState state = state("d.a");
        state.getRobot(6).setStun(2);
        command(state, 6, "MOVE 99 99");
        assertEquals(List.of("P2's robot 6: MOVE 99 99 ignored (stunned)"), play(state));

        GameState cooldown = state("d.a");
        command(cooldown, 6, "SWAP 0");
        cooldown.playTurn(1);
        command(cooldown, 6, "SWAP 42");
        assertEquals(List.of("P2's robot 6: SWAP 42 ignored (cooldown 6)"), play(cooldown));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SWAP 0", "BOMB UP"})
    void knockedOutRobotIsReported(String command) {
        GameState state = state("D.d...a");
        command(state, 9, "DASH RIGHT");
        command(state, 6, command);
        assertEquals(List.of("P2's robot 6: " + command + " ignored (knocked out)"), play(state));
    }

    @Test
    void dashAgainstAnAdjacentEnemyIsNotIgnoredButTheTackledDashIs() {
        GameState state = state("Dd..");
        command(state, 9, "DASH RIGHT");
        command(state, 6, "DASH UP");
        assertEquals(List.of("P2's robot 6: DASH UP ignored (tackled, cooldown used)"), play(state));
    }

    @Test
    void painterDashThatCannotJumpIsReported() {
        GameState state = state("a##.");
        command(state, 0, "DASH RIGHT");
        assertEquals(List.of("P0's robot 0: DASH RIGHT ignored (blocked, cooldown used)"), play(state));
    }
}
