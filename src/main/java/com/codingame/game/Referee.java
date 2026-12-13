package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.Explosion;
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
import java.util.List;
import java.util.Random;

/**
 * Runs a 2 vs 2 game: protocol with the 4 players (docs/DESIGN.md section 5), crashes, summary and
 * end screen.
 */
public class Referee extends AbstractReferee {

    static final int FIRST_TURN_MAX_TIME = 1000;
    static final int TURN_MAX_TIME = 50;
    static final int FRAME_DURATION = 800;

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
    private GeneratedMap map;
    private GameState state;
    private Viewer viewer;

    @Override
    public void init() {
        league = League.of(gameManager.getLeagueLevel());
        if (gameManager.getPlayerCount() != Rules.PLAYER_COUNT) {
            throw new IllegalStateException("Painted is played by " + Rules.PLAYER_COUNT + " players, got "
                    + gameManager.getPlayerCount());
        }
        gameManager.setMaxTurns(Rules.MAX_TURNS);
        gameManager.setTurnMaxTime(TURN_MAX_TIME);
        gameManager.setFirstTurnMaxTime(FIRST_TURN_MAX_TIME);
        gameManager.setFrameDuration(FRAME_DURATION);
        gameManager.getPlayers().forEach(p -> p.setRobotCount(league.getRobotsPerPlayer()));

        Random random = new Random(gameManager.getSeed());
        map = MapGenerator.generate(random, league.getMapSpec());
        state = GameSetup.createState(map, league.getRobotsPerPlayer());

        viewer = new Viewer(graphicEntityModule, tooltipModule, toggleModule, league, state, map.getStyle());
        viewer.init(gameManager.getPlayers());
    }

    /**
     * One turn: protocol with every player still in the game, removal of the players that crashed,
     * then the game rules ({@link GameState#playTurn(int)}).
     */
    @Override
    public void gameTurn(int turn) {
        for (Player player : gameManager.getActivePlayers()) {
            sendInput(player, turn);
            player.execute();
        }
        for (Player player : gameManager.getActivePlayers()) {
            readActions(player);
        }
        if (turn == 1) {
            summary(String.format("Map: %s (%dx%d)", map.getStyle().getDisplayName(), map.getWidth(),
                    map.getHeight()));
        }
        if (isATeamOut()) {
            viewer.showCrashes(state.takeCrashes());
            endGame();
            return;
        }

        TurnResult result = state.playTurn(turn);
        viewer.update(result);
        reportEvents(result);
        if (turn >= Rules.MAX_TURNS) {
            endGame();
        }
    }

    private void sendInput(Player player, int turn) {
        if (turn == 1) {
            GameSetup.initialInput(state, player.getIndex(), league.getRobotsPerPlayer()).forEach(player::sendInputLine);
        }
        GameSetup.turnInput(state, player.getIndex(), turn).forEach(player::sendInputLine);
    }

    private boolean isATeamOut() {
        for (int team = 0; team < Rules.TEAM_COUNT; team++) {
            if (isTeamOut(team)) {
                return true;
            }
        }
        return false;
    }

    private boolean isTeamOut(int team) {
        return gameManager.getPlayers().stream().noneMatch(p -> p.isActive() && Rules.team(p.getIndex()) == team);
    }

    private void readActions(Player player) {
        try {
            List<Action> actions = player.getActions(league.getLevel());
            List<Robot> robots = state.robotsOf(player.getIndex());
            for (int i = 0; i < actions.size(); i++) {
                robots.get(i).setAction(actions.get(i));
            }
        } catch (TimeoutException e) {
            crash(player, "timeout!");
        } catch (InvalidAction e) {
            crash(player, "invalid command: " + e.getMessage());
        }
    }

    private void reportEvents(TurnResult result) {
        for (Explosion explosion : result.getExplosions()) {
            for (int id : explosion.getStunnedRobotIds()) {
                Robot robot = state.getRobot(id);
                summary(String.format("%s's bomb stunned %s's robot %d!", nickname(explosion.getPlayer()),
                        nickname(robot.getOwner()), id));
            }
        }
        for (DashEvent dash : result.getDashes()) {
            if (dash.isTackle()) {
                Robot victim = state.getRobot(dash.getTackledRobotId());
                summary(String.format("%s's robot %d tackled %s's robot %d!",
                        nickname(state.getRobot(dash.getRobotId()).getOwner()), dash.getRobotId(),
                        nickname(victim.getOwner()), victim.getId()));
            }
        }
    }

    private String nickname(int player) {
        return gameManager.getPlayer(player).getNicknameToken();
    }

    private void summary(String line) {
        gameManager.addToGameSummary(line);
    }

    /** The player's robots disintegrate; its paint stays and the game goes on for the others. */
    private void crash(Player player, String message) {
        summary(GameManager.formatErrorMessage(player.getNicknameToken() + " - " + message));
        gameManager.addTooltip(player, player.getNicknameToken() + " " + message);
        player.deactivate(player.getNicknameToken() + " " + message);
        state.crash(player.getIndex());
    }

    /**
     * Both players of a team get the team score; a team whose players all crashed gets -1 (even if
     * the game went to the end).
     */
    private void endGame() {
        for (Player player : gameManager.getPlayers()) {
            int team = Rules.team(player.getIndex());
            player.setScore(isTeamOut(team) ? -1 : state.teamScore(team));
        }
        gameManager.endGame();
    }

    private static String squares(int count) {
        return count + (count == 1 ? " square" : " squares");
    }

    /**
     * The end screen ranks by score, so both players of a team show the same team result: the team
     * names, the final score line and whether the team won. A crashed player keeps its team text.
     */
    @Override
    public void onEnd() {
        int[] scores = gameManager.getPlayers().stream().mapToInt(Player::getScore).toArray();
        int a = state.teamScore(0);
        int b = state.teamScore(1);
        String[] texts = gameManager.getPlayers().stream().map(p -> {
            int team = Rules.team(p.getIndex());
            String name = "TEAM " + (char) ('A' + team);
            String text;
            if (p.getScore() < 0) {
                text = name + " OUT";
            } else {
                int mine = team == 0 ? a : b;
                int theirs = team == 0 ? b : a;
                text = name + (mine > theirs ? " WINS " : mine == theirs ? " DRAW " : " ") + mine + " - " + theirs;
            }
            return p.isActive() ? text : text + " (crashed)";
        }).toArray(String[]::new);
        endScreenModule.setScores(scores, texts);
        endScreenModule.setTitleRankingsSprite("logo.png");
    }
}
