package com.codingame.game.model;

/**
 * Role of a player, fixed by its seat: players 0 and 1 are painters, players 2 and 3 attackers, so
 * each team (0 = players 0 and 2, 1 = players 1 and 3) has one of each. Every robot of a player
 * has its role.
 */
public enum Role {
    /** Paints its square automatically at the end of every turn; only moves. */
    PAINTER,
    /** Never paints; tackles (DASH), rolls bombs (BOMB) and swaps places with its painter (SWAP). */
    ATTACKER;

    public static Role of(int player) {
        return player < 2 ? PAINTER : ATTACKER;
    }

    /** Value sent in the protocol: 0 painter, 1 attacker. */
    public int code() {
        return ordinal();
    }
}
