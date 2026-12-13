package com.codingame.game.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Roles variant (lab): statistics of the kit commands of the last turn; entries are robot ids and coordinates. */
public final class RoleReport {
    /** {dasherId, squaresMoved, victimId or -1}. */
    public final List<int[]> dashes = new ArrayList<>();
    /** {attackerId, painterId}. */
    public final List<int[]> swaps = new ArrayList<>();
    /** {robotId, x, y}. */
    public final List<int[]> barriers = new ArrayList<>();
    public final Set<Integer> dashUsers = new HashSet<>();
    public final Set<Integer> swapUsers = new HashSet<>();
    public final Set<Integer> barrierUsers = new HashSet<>();
    public final Set<Integer> tackled = new LinkedHashSet<>();
    /** Crates (exp5): {robotId, fromX, fromY, toX, toY} for every push. */
    public final List<int[]> pushes = new ArrayList<>();
    /** Crates (exp5): {team of the damager, source (0 HIT, 1 bomb, 2 dash), x, y, destroyed 0/1}. */
    public final List<int[]> crateDamage = new ArrayList<>();
    /** Crates (exp5): HIT or blocked-push attempts: HIT commands obeyed with no crate in front (wasted). */
    public int wastedHits;
}
