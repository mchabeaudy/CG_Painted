package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionParser;
import com.codingame.game.action.InvalidAction;

/** Parses commands as an attacker would give them, to check that the engine ignores them for painters. */
final class ActionTestSupport {

    private ActionTestSupport() {
    }

    static Action attackerAction(String command) {
        try {
            return ActionParser.parse(command, 3, Role.ATTACKER);
        } catch (InvalidAction e) {
            throw new IllegalArgumentException(e);
        }
    }
}
