package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GameMap;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Outcome;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.view.Viewer;
import com.codingame.gameengine.core.AbstractPlayer.TimeoutException;
import com.codingame.gameengine.core.AbstractReferee;
import com.codingame.gameengine.core.GameManager;
import com.codingame.gameengine.core.MultiplayerGameManager;
import com.codingame.gameengine.module.endscreen.EndScreenModule;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.toggle.ToggleModule;
import com.codingame.gameengine.module.tooltip.TooltipModule;
import com.google.inject.Inject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

public class Referee extends AbstractReferee {

    public static final int MAX_TURNS = 100;
    static final int FIRST_TURN_MAX_TIME = 1000;
    /**
     * 4 players x 100 turns x 50ms = 20s, safely below the 30s the engine allows for a whole game.
     */
    static final int TURN_MAX_TIME = 50;
    static final int FRAME_DURATION = 500;

    @Inject
    private MultiplayerGameManager<Player> gameManager;
    @Inject
    private GraphicEntityModule graphicEntityModule;
    @Inject
    private EndScreenModule endScreenModule;
    @Inject
    private TooltipModule tooltipModule;
    @Inject
    private ToggleModule toggleModule;

    private League league;
    private GameState state;
    private Viewer viewer;
    private final List<Robot> robots = new ArrayList<>();

    @Override
    public void init() {
        league = League.of(gameManager.getLeagueLevel());
        if (gameManager.getPlayerCount() != league.getPlayerCount()) {
            throw new IllegalStateException("League " + league.getLevel() + " needs " + league.getPlayerCount()
                    + " players, got " + gameManager.getPlayerCount());
        }
        gameManager.setMaxTurns(MAX_TURNS);
        gameManager.setTurnMaxTime(TURN_MAX_TIME);
        gameManager.setFirstTurnMaxTime(FIRST_TURN_MAX_TIME);
        gameManager.setFrameDuration(FRAME_DURATION);

        for (Player player : gameManager.getPlayers()) {
            player.setTeamId(league.teamOf(player.getIndex()));
            player.setRobotCount(league.robotsPerPlayer());
        }

        Random random = new Random(gameManager.getSeed());
        List<Point> spawns = league.getRobots().stream().map(r -> r.start).collect(Collectors.toList());
        GameMap map = new GameMap(random, league.getWidth(), league.getHeight(), league.hasWalls(),
                league.hasSpecialElements(), spawns);
        for (League.RobotSpec spec : league.getRobots()) {
            robots.add(new Robot(spec.id, league.teamOf(spec.playerIndex), spec.playerIndex, spec.initiative,
                    spec.start, spec.initialFacing(league.getWidth())));
        }
        state = new GameState(map.getCells(), robots, map.getBoxes(), map.getTeleports());
        state.paint();

        viewer = new Viewer(graphicEntityModule, tooltipModule, toggleModule, league, state, MAX_TURNS);
        viewer.init(gameManager.getPlayers());
    }

    @Override
    public void gameTurn(int turn) {
        robots.forEach(r -> r.rotateInitiative(robots.size()));

        for (Player player : gameManager.getActivePlayers()) {
            if (turn == 1) {
                sendInitialInput(player);
            }
            sendTurnInput(player);
            player.execute();
        }

        for (Player player : gameManager.getActivePlayers()) {
            readActions(player);
        }

        Set<Integer> active = activePlayerIndexes();
        List<Outcome> outcomes = robots.stream()
                .filter(r -> active.contains(r.getPlayerIndex()))
                .sorted(Comparator.comparingInt(Robot::getInitiative))
                .map(state::resolve)
                .collect(Collectors.toList());
        List<Point> painted = state.paint();

        viewer.update(turn, outcomes, painted, active);
        addSummary(outcomes);

        if (turn >= MAX_TURNS || !bothTeamsStillPlaying()) {
            endGame();
        }
    }

    private void sendInitialInput(Player player) {
        player.sendInputLine(Integer.toString(player.getIndex()));
        player.sendInputLine(Integer.toString(player.getTeamId()));
        player.sendInputLine(Integer.toString(state.getWidth()));
        player.sendInputLine(Integer.toString(state.getHeight()));
        player.sendInputLine(Integer.toString(state.getTeleports().size()));
        player.sendInputLine(Integer.toString(state.getBoxes().size()));
        player.sendInputLine(Integer.toString(robots.size()));
        player.sendInputLine(Integer.toString(league.robotsPerPlayer()));
        state.getTeleports().forEach(tp -> player.sendInputLine(tp.toInputLine()));
    }

    private void sendTurnInput(Player player) {
        for (int y = 0; y < state.getHeight(); y++) {
            player.sendInputLine(state.rowString(y));
        }
        robots.forEach(r -> player.sendInputLine(r.toInputLine()));
        state.getBoxes().forEach(b -> player.sendInputLine(b.toInputLine()));
    }

    private void readActions(Player player) {
        try {
            List<Action> actions = player.getActions();
            List<Robot> playerRobots = robotsOf(player);
            for (int i = 0; i < actions.size(); i++) {
                playerRobots.get(i).setAction(actions.get(i));
            }
        } catch (TimeoutException e) {
            deactivate(player, "timeout!");
        } catch (InvalidAction e) {
            deactivate(player, "invalid action: " + e.getMessage());
        }
    }

    private List<Robot> robotsOf(Player player) {
        return robots.stream()
                .filter(r -> r.getPlayerIndex() == player.getIndex())
                .sorted(Comparator.comparingInt(Robot::getId))
                .collect(Collectors.toList());
    }

    private Set<Integer> activePlayerIndexes() {
        return gameManager.getActivePlayers().stream().map(Player::getIndex).collect(Collectors.toSet());
    }

    private boolean bothTeamsStillPlaying() {
        return gameManager.getActivePlayers().stream().map(Player::getTeamId).distinct().count() == 2;
    }

    private void addSummary(List<Outcome> outcomes) {
        for (Outcome outcome : outcomes) {
            Robot robot = outcome.getRobot();
            Player owner = gameManager.getPlayer(robot.getPlayerIndex());
            StringBuilder line = new StringBuilder()
                    .append(owner.getNicknameToken())
                    .append(" robot ").append(robot.getId())
                    .append(": ").append(robot.getAction().instruction());
            if (outcome.getType() == Outcome.Type.BLOCKED) {
                line.append(" (blocked: ").append(outcome.getReason()).append(')');
            }
            gameManager.addToGameSummary(line.toString());
        }
        gameManager.addToGameSummary(String.format("Score: team 1 = %d, team 2 = %d", state.score(1),
                state.score(2)));
    }

    private void deactivate(Player player, String message) {
        gameManager.addToGameSummary(GameManager.formatErrorMessage(player.getNicknameToken() + " - " + message));
        gameManager.addTooltip(player, player.getNicknameToken() + " " + message);
        player.deactivate(player.getNicknameToken() + " " + message);
        player.setScore(-1);
    }

    private void endGame() {
        for (Player player : gameManager.getPlayers()) {
            if (player.isActive()) {
                player.setScore(state.score(player.getTeamId()));
            }
        }
        gameManager.endGame();
    }

    @Override
    public void onEnd() {
        int[] scores = gameManager.getPlayers().stream().mapToInt(Player::getScore).toArray();
        String[] texts = gameManager.getPlayers().stream()
                .map(p -> p.isActive() ? p.getScore() + " squares" : "eliminated")
                .toArray(String[]::new);
        endScreenModule.setScores(scores, texts);
        endScreenModule.setTitleRankingsSprite("logo.png");
    }
}
