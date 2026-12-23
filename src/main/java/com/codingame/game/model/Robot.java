package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;

/**
 * A robot. Player p owns the ids p*k .. p*k+k-1 (k robots per player); its role is the role of its
 * player.
 */
public final class Robot {

    private final int id;
    private final int owner;
    private Point position;
    private Direction facing;
    private int stun;
    private int bombCooldown;
    private int dashCooldown;
    private int swapCooldown;
    private Action action = Action.WAIT_ACTION;

    public Robot(int id, int owner, Point position, Direction facing) {
        this.id = id;
        this.owner = owner;
        this.position = position;
        this.facing = facing;
    }

    /**
     * Input line of this robot for the given player:
     * {@code id owner x y stun bombCooldown dashCooldown swapCooldown}, owner relative to the reader
     * (see {@link Rules#relativeOwner(int, int)}).
     */
    public String toInputLine(int reader) {
        return id + " " + Rules.relativeOwner(reader, owner) + " " + position.getX() + " " + position.getY() + " " + stun
                + " " + bombCooldown + " " + dashCooldown + " " + swapCooldown;
    }

    public int getId() {
        return id;
    }

    /** Index of the player controlling this robot. */
    public int getOwner() {
        return owner;
    }

    public int getTeam() {
        return Rules.team(owner);
    }

    public Role getRole() {
        return Role.of(owner);
    }

    public boolean isPainter() {
        return getRole() == Role.PAINTER;
    }

    public Point getPosition() {
        return position;
    }

    void setPosition(Point position) {
        this.position = position;
    }

    /** Last direction the robot moved, dashed or launched a bomb to. Only used by the viewer. */
    public Direction getFacing() {
        return facing;
    }

    void setFacing(Direction facing) {
        this.facing = facing;
    }

    /** Number of turns during which the robot ignores its commands. */
    public int getStun() {
        return stun;
    }

    void setStun(int stun) {
        this.stun = stun;
    }

    public boolean isStunned() {
        return stun > 0;
    }

    /** Number of turns before the robot can launch a bomb again (0: ready). */
    public int getBombCooldown() {
        return bombCooldown;
    }

    void setBombCooldown(int cooldown) {
        this.bombCooldown = cooldown;
    }

    /** Number of turns before the robot can dash again (0: ready). */
    public int getDashCooldown() {
        return dashCooldown;
    }

    void setDashCooldown(int cooldown) {
        this.dashCooldown = cooldown;
    }

    /** Number of turns before the robot can swap again (0: ready). */
    public int getSwapCooldown() {
        return swapCooldown;
    }

    void setSwapCooldown(int cooldown) {
        this.swapCooldown = cooldown;
    }

    /** Number of turns before the robot can use this action again (0: ready, or no cooldown). */
    public int getCooldown(ActionType type) {
        switch (type) {
            case BOMB:
                return bombCooldown;
            case DASH:
                return dashCooldown;
            case SWAP:
                return swapCooldown;
            default:
                return 0;
        }
    }

    /** Command given for the current turn. */
    public Action getAction() {
        return action;
    }

    public void setAction(Action action) {
        this.action = action;
    }
}
