package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import com.codingame.gameengine.core.AbstractMultiplayerPlayer;
import java.util.ArrayList;
import java.util.List;

public class Player extends AbstractMultiplayerPlayer {

    private int teamId;
    private int robotCount;

    @Override
    public int getExpectedOutputLines() {
        return robotCount;
    }

    /** One action per robot, in increasing robot id order. */
    public List<Action> getActions() throws TimeoutException, InvalidAction {
        List<Action> actions = new ArrayList<>();
        for (String output : getOutputs()) {
            actions.add(Action.fromInput(output));
        }
        return actions;
    }

    public int getTeamId() {
        return teamId;
    }

    public void setTeamId(int teamId) {
        this.teamId = teamId;
    }

    public int getRobotCount() {
        return robotCount;
    }

    public void setRobotCount(int robotCount) {
        this.robotCount = robotCount;
    }
}
