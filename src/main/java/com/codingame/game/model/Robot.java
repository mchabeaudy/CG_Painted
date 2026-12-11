package com.codingame.game.model;

import com.codingame.game.action.Action;

/**
 * A painting robot. Player 0 owns the ids 0 .. k-1, player 1 the ids k .. 2k-1.
 */
public class Robot {

    private final int id;
    private final int owner;
    private Point position;
    private Direction facing;
    private int stun;
    private int cooldown;
    private Action action = Action.WAIT_ACTION;

    public Robot(int id, int owner, Point position, Direction facing) {
        this.id = id;
        this.owner = owner;
        this.position = position;
        this.facing = facing;
    }

    /** Input line of this robot for the given player: {@code id owner x y stun cooldown}. */
    public String toInputLine(int reader) {
        return id + " " + (owner == reader ? 0 : 1) + " " + position.getX() + " " + position.getY() + " " + stun
                + " " + cooldown;
    }

    public int getId() {
        return id;
    }

    /** Index of the player controlling this robot. */
    public int getOwner() {
        return owner;
    }

    public Point getPosition() {
        return position;
    }

    void setPosition(Point position) {
        this.position = position;
    }

    /** Last direction the robot moved or shot to. Only used by the viewer. */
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

    /** Number of turns before the robot can shoot again. */
    public int getCooldown() {
        return cooldown;
    }

    void setCooldown(int cooldown) {
        this.cooldown = cooldown;
    }

    /** Command given for the current turn. */
    public Action getAction() {
        return action;
    }

    public void setAction(Action action) {
        this.action = action;
    }
}
