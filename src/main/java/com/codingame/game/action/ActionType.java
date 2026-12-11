package com.codingame.game.action;

import java.util.Locale;
import java.util.Optional;

public enum ActionType {
    MOVE,
    WAIT,
    PUSH,
    PULL,
    TELEPORT;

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
