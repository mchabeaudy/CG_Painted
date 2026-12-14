package com.codingame.game.action;

import com.codingame.game.model.Role;
import java.util.Locale;
import java.util.Optional;

/**
 * Keywords of the robot commands, with the first league in which each one is available to the
 * attackers, whether painters may use it and from which league (attackers may use every command).
 */
public enum ActionType {
    WAIT(1, true, 1, "WAIT"),
    MOVE(1, true, 1, "MOVE <direction>, MOVE <x> <y>"),
    DASH(1, true, 2, "DASH <direction>"),
    BOMB(2, false, 2, "BOMB <direction> [fuse]"),
    SWAP(2, false, 2, "SWAP");

    private final int firstLeague;
    private final boolean allowedForPainters;
    private final int painterFirstLeague;
    private final String syntax;

    ActionType(int firstLeague, boolean allowedForPainters, int painterFirstLeague, String syntax) {
        this.firstLeague = firstLeague;
        this.allowedForPainters = allowedForPainters;
        this.painterFirstLeague = painterFirstLeague;
        this.syntax = syntax;
    }

    /** Available in the league to the attackers (the role that has every command). */
    public boolean isAvailableIn(int league) {
        return league >= firstLeague;
    }

    /** Available in the league to a robot of this role (DASH comes one league later for painters). */
    public boolean isAvailableFor(int league, Role role) {
        return isAllowedFor(role) && league >= (role == Role.PAINTER ? painterFirstLeague : firstLeague);
    }

    public boolean isAllowedFor(Role role) {
        return role == Role.ATTACKER || allowedForPainters;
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
