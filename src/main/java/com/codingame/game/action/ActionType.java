package com.codingame.game.action;

import java.util.Locale;
import java.util.Optional;

/** Keywords of the robot commands, with the first league in which each one is available. */
public enum ActionType {
    WAIT(1, "WAIT"),
    MOVE(1, "MOVE <direction>, MOVE <x> <y>"),
    PAINT(1, "PAINT"),
    BOMB(2, "BOMB <direction> [fuse]"),
    /** Lab only (roles variant, RuleOptions.Roles): never available in a real league. */
    DASH(99, "DASH <direction>"),
    BARRIER(99, "BARRIER <direction>"),
    SWAP(99, "SWAP"),
    /** Lab only (roles variant with crates): attacker hits the adjacent crate. */
    HIT(99, "HIT <direction>");

    private final int firstLeague;
    private final String syntax;

    ActionType(int firstLeague, String syntax) {
        this.firstLeague = firstLeague;
        this.syntax = syntax;
    }

    public boolean isAvailableIn(int league) {
        return league >= firstLeague;
    }

    /** Syntax shown in the error messages, without the optional message. */
    public String getSyntax() {
        return syntax;
    }

    /** Case insensitive parsing, empty for an unknown keyword. */
    public static Optional<ActionType> fromString(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (ActionType type : values()) {
            if (type.name().equals(upper)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
