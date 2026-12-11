package com.codingame.game.model;

import com.codingame.game.action.Action;

/**
 * A painting robot. Its square is painted with the robot's team colour at the end of each turn.
 */
public class Robot {

    private final int id;
    private final int team;
    private final int playerIndex;
    private int initiative;
    private Point position;
    private Direction facing;
    private Action action = Action.WAIT_ACTION;

    public Robot(int id, int team, int playerIndex, int initiative, Point position, Direction facing) {
        this.id = id;
        this.team = team;
        this.playerIndex = playerIndex;
        this.initiative = initiative;
        this.position = position;
        this.facing = facing;
    }

    /** Initiative goes up by one each turn, wrapping back to 1 after the number of robots. */
    public void rotateInitiative(int robotCount) {
        initiative = initiative >= robotCount ? 1 : initiative + 1;
    }

    public String toInputLine() {
        return id + " " + position.getX() + " " + position.getY() + " " + playerIndex + " " + team + " "
                + initiative;
    }

    public int getId() {
        return id;
    }

    public int getTeam() {
        return team;
    }

    public int getPlayerIndex() {
        return playerIndex;
    }

    public int getInitiative() {
        return initiative;
    }

    public Point getPosition() {
        return position;
    }

    public void setPosition(Point position) {
        this.position = position;
    }

    public Direction getFacing() {
        return facing;
    }

    public void setFacing(Direction facing) {
        this.facing = facing;
    }

    public Action getAction() {
        return action;
    }

    public void setAction(Action action) {
        this.action = action;
    }
}
