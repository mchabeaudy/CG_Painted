package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionParser;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.model.Role;
import com.codingame.gameengine.core.AbstractMultiplayerPlayer;
import java.util.ArrayList;
import java.util.List;

/** A player of the game, controlling {@link #getRobotCount()} robots. */
public class Player extends AbstractMultiplayerPlayer {

    private int robotCount;

    @Override
    public int getExpectedOutputLines() {
        return robotCount;
    }

    /**
     * One action per robot, in increasing robot id order.
     *
     * @param league level of the league, which decides the available commands (with the role)
     */
    public List<Action> getActions(int league) throws TimeoutException, InvalidAction {
        List<Action> actions = new ArrayList<>();
        for (String output : getOutputs()) {
            actions.add(ActionParser.parse(output, league, getRole()));
        }
        return actions;
    }

    /** Players 0 and 1 are painters, players 2 and 3 attackers. */
    public Role getRole() {
        return Role.of(getIndex());
    }

    public int getRobotCount() {
        return robotCount;
    }

    public void setRobotCount(int robotCount) {
        this.robotCount = robotCount;
    }
}
