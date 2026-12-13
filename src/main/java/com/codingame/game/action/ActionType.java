package com.codingame.game.action;

import com.codingame.game.model.Role;
import java.util.Locale;
import java.util.Optional;

/**
 * Keywords of the robot commands, with the first league in which each one is available and whether
 * painters may use it (attackers may use every command).
 */
public enum ActionType {
    WAIT(1, true, "WAIT"),
    MOVE(1, true, "MOVE <direction>, MOVE <x> <y>"),
    DASH(1, false, "DASH <direction>"),
    BOMB(2, false, "BOMB <direction> [fuse]"),
    SWAP(2, false, "SWAP");

    private final int firstLeague;
    private final boolean forPainters;
    private final String syntax;

    ActionType(int firstLeague, boolean forPainters, String syntax) {
        this.firstLeague = firstLeague;
        this.forPainters = forPainters;
        this.syntax = syntax;
    }

    public boolean isAvailableIn(int league) {
        return league >= firstLeague;
    }

    public boolean isAllowedFor(Role role) {
        return role == Role.ATTACKER || forPainters;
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
