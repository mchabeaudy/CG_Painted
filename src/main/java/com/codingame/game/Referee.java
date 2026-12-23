package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * CodinGame entry point of a 2 vs 2 game: protocol with the 4 players (docs/DESIGN.md section 5),
 * crashes, game summary, scores and end screen. The rules themselves live in {@link GameState}.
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
     * One turn: protocol with every player still in the game (a player whose output is missing or
     * invalid crashes), then the game rules ({@link GameState#playTurn(int)}). The game ends early
     * when both players of a team have crashed.
     */
    @Override
    public void gameTurn(int turn) {
        for (Player player : gameManager.getActivePlayers()) {
            sendInput(player, turn);
            player.execute();
        }
        for (Player player : gameManager.getActivePlayers()) {
            readCommands(player);
        }
        if (turn == 1) {
            summary(String.format("Map: %s (%dx%d)", map.getStyle().getDisplayName(), map.getWidth(),
                    map.getHeight()));
        }
        if (isATeamOut()) { // both players of a team crashed: the game is over
            viewer.showCrashes(state.takeCrashes());
            endGame();
            return;
        }

        List<String> ignoredCommands = ignoredCommands(); // before the turn changes stuns and cooldowns
        TurnResult result = state.playTurn(turn);
        viewer.update(result);
        summarizeStunsAndTackles(result);
        // last: the SDK drops the lines that exceed its quota per turn
        ignoredCommands.forEach(this::summary);
        if (turn >= Rules.MAX_TURNS) {
            endGame();
        }
    }

    /** The initialization input on the first turn, then the input of the turn. */
    private void sendInput(Player player, int turn) {
        if (turn == 1) {
            GameSetup.initialInput(state, player.getIndex(), league.getRobotsPerPlayer()).forEach(player::sendInputLine);
        }
        GameSetup.turnInput(state, player.getIndex(), turn).forEach(player::sendInputLine);
    }

    /** Gives each robot of the player the command of its output line, or crashes the player. */
    private void readCommands(Player player) {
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

    /** The player's robots disintegrate; its paint stays and the game goes on for the others. */
    private void crash(Player player, String message) {
        summary(GameManager.formatErrorMessage(player.getNicknameToken() + " - " + message));
        gameManager.addTooltip(player, player.getNicknameToken() + " " + message);
        player.deactivate(player.getNicknameToken() + " " + message);
        state.crash(player.getIndex());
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

    /** Game summary lines for the robots hit by a bomb and the robots tackled this turn. */
    private void summarizeStunsAndTackles(TurnResult result) {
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

    /** One game summary line per command that the turn to come ignores: stunned robot, or action on cooldown. */
    private List<String> ignoredCommands() {
        List<String> lines = new ArrayList<>();
        for (Robot robot : state.getRobots()) {
            ActionType type = robot.getAction().getType();
            int cooldown = robot.getCooldown(type);
            if (type == ActionType.WAIT || !robot.isStunned() && cooldown == 0) {
                continue;
            }
            String reason = robot.isStunned() ? "stunned" : "cooldown " + cooldown;
            lines.add(String.format("%s's robot %d: %s ignored (%s)", nickname(robot.getOwner()), robot.getId(), type,
                    reason));
        }
        return lines;
    }

    private String nickname(int player) {
        return gameManager.getPlayer(player).getNicknameToken();
    }

    private void summary(String line) {
        gameManager.addToGameSummary(line);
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

    /**
     * The end screen ranks by score, so both players of a team show the same team result: the team
     * names, the final score line and whether the team won. A crashed player keeps its team text.
     */
    @Override
    public void onEnd() {
        int[] scores = gameManager.getPlayers().stream().mapToInt(Player::getScore).toArray();
        String[] texts = gameManager.getPlayers().stream().map(this::endScreenText).toArray(String[]::new);
        endScreenModule.setScores(scores, texts);
        endScreenModule.setTitleRankingsSprite("title.png");
    }

    /** "TEAM 0 WINS 40 - 32", "TEAM 1 LOSES 32 - 40", "TEAM 1 DRAW 35 - 35", "TEAM 1 OUT (crashed)"... */
    private String endScreenText(Player player) {
        int team = Rules.team(player.getIndex());
        String teamName = "TEAM " + team;
        String text;
        if (player.getScore() < 0) {
            text = teamName + " OUT";
        } else {
            int ownScore = state.teamScore(team);
            int opponentScore = state.teamScore(Rules.opposingTeam(team));
            String outcome = ownScore > opponentScore ? " WINS " : ownScore == opponentScore ? " DRAW " : " LOSES ";
            text = teamName + outcome + ownScore + " - " + opponentScore;
        }
        return player.isActive() ? text : text + " (crashed)";
    }
}
