package com.codingame.game.action;

import java.util.Locale;
import java.util.Optional;

/** Keywords of the robot commands, with the first league in which each one is available. */
public enum ActionType {
    WAIT(1),
    MOVE(1),
    PAINT(1),
    BOMB(2);

    private final int firstLeague;

    ActionType(int firstLeague) {
        this.firstLeague = firstLeague;
    }

    public int getFirstLeague() {
        return firstLeague;
    }

    public boolean isAvailableIn(int league) {
        return league >= firstLeague;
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
