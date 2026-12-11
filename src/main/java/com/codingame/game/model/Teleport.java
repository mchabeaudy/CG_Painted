package com.codingame.game.model;

/**
 * Teleport portal. Portals sharing the same group id are linked two by two.
 */
public class Teleport {

    private final Point position;
    private final int groupId;
    private Teleport paired;

    public Teleport(Point position, int groupId) {
        this.position = position;
        this.groupId = groupId;
    }

    public static void link(Teleport a, Teleport b) {
        a.paired = b;
        b.paired = a;
    }

    public Point getPosition() {
        return position;
    }

    public int getGroupId() {
        return groupId;
    }

    public Teleport getPaired() {
        return paired;
    }

    public String toInputLine() {
        return position.getX() + " " + position.getY() + " " + groupId;
    }
}
