package com.codingame.game;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import com.codingame.game.map.GeneratedMap;
import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.Board;
import com.codingame.game.model.Direction;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.ShotEvent;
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
import java.util.stream.Collectors;

/** Runs a game: protocol with the players (docs/DESIGN.md section 5), summary and end screen. */
public class Referee extends AbstractReferee {

    static final int FIRST_TURN_MAX_TIME = 1000;
    static final int TURN_MAX_TIME = 50;
    static final int FRAME_DURATION = 800;
    /** Captures at least this big get a tooltip on the replay timeline. */
    static final int BIG_CAPTURE = 10;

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
        state = new GameState(new Board(map.getWalls()), createRobots(), createPortals(), map::mirror,
                league.hasBombs(), random);
        state.paintSpawns();

        viewer = new Viewer(graphicEntityModule, tooltipModule, toggleModule, league, state, map.getStyle());
        viewer.init(gameManager.getPlayers());
    }

    /** Player 0 owns the robots 0 .. k-1, player 1 the robots k .. 2k-1. */
    private List<Robot> createRobots() {
        List<Robot> robots = new ArrayList<>();
        int k = league.getRobotsPerPlayer();
        for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
            Direction facing = player == 0 ? Direction.RIGHT : Direction.LEFT;
            List<Point> spawns = map.getSpawns().get(player);
            for (int i = 0; i < k; i++) {
                robots.add(new Robot(player * k + i, player, spawns.get(i), facing));
            }
        }
        return robots;
    }

    private List<Portal> createPortals() {
        List<Portal> portals = new ArrayList<>();
        for (Point[] pair : map.getPortalPairs()) {
            portals.add(new Portal(pair[0], pair[1]));
            portals.add(new Portal(pair[1], pair[0]));
        }
        return portals;
    }

    @Override
    public void gameTurn(int turn) {
        for (Player player : gameManager.getActivePlayers()) {
            if (turn == 1) {
                sendInitialInput(player);
            }
            sendTurnInput(player, turn);
            player.execute();
        }
        for (Player player : gameManager.getActivePlayers()) {
            readActions(player);
        }
        if (gameManager.getActivePlayers().size() < Rules.PLAYER_COUNT) {
            viewer.showEliminations();
            endGame();
            return;
        }

        TurnResult result = state.playTurn(turn);
        viewer.update(result);
        if (turn == 1) {
            gameManager.addToGameSummary(String.format("Map: %s (%dx%d)", map.getStyle().getDisplayName(),
                    map.getWidth(), map.getHeight()));
        }
        reportEvents(result);
        if (turn >= Rules.MAX_TURNS) {
            endGame();
        }
    }

    private void sendInitialInput(Player player) {
        player.sendInputLine(Integer.toString(player.getIndex()));
        player.sendInputLine(map.getWidth() + " " + map.getHeight());
        player.sendInputLine(Integer.toString(league.getRobotsPerPlayer()));
        player.sendInputLine(Integer.toString(state.getPortals().size()));
        state.getPortals().forEach(portal -> player.sendInputLine(portal.toInputLine()));
    }

    private void sendTurnInput(Player player, int turn) {
        int me = player.getIndex();
        player.sendInputLine(Integer.toString(turn));
        player.sendInputLine(state.score(me) + " " + state.score(Rules.opponent(me)));
        for (int y = 0; y < map.getHeight(); y++) {
            player.sendInputLine(state.getBoard().rowFor(me, y));
        }
        player.sendInputLine(Integer.toString(state.getRobots().size()));
        state.getRobots().forEach(r -> player.sendInputLine(r.toInputLine(me)));
        player.sendInputLine(Integer.toString(state.getBombs().size()));
        state.getBombs().forEach(b -> player.sendInputLine(b.getPosition().toString()));
    }

    private void readActions(Player player) {
        try {
            List<Action> actions = player.getActions(league.getLevel());
            List<Robot> robots = state.robotsOf(player.getIndex());
            for (int i = 0; i < actions.size(); i++) {
                robots.get(i).setAction(actions.get(i));
            }
        } catch (TimeoutException e) {
            eliminate(player, "timeout!");
        } catch (InvalidAction e) {
            eliminate(player, "invalid command: " + e.getMessage());
        }
    }

    private void reportEvents(TurnResult result) {
        for (ShotEvent shot : result.getShots()) {
            if (shot.isStun()) {
                summary(String.format("%s's robot %d stunned %s's robot %d!", nickname(shot.getPlayer()),
                        shot.getRobotId(), nickname(Rules.opponent(shot.getPlayer())), shot.getHitRobotId()));
            }
        }
        for (Explosion explosion : result.getExplosions()) {
            summary(String.format("%s's robot %d picked up a paint bomb (+%d)", nickname(explosion.getPlayer()),
                    explosion.getRobotId(), explosion.getPainted().size()));
        }
        for (Player player : gameManager.getPlayers()) {
            int captured = result.capturedBy(player.getIndex());
            if (captured > 0) {
                summary(player.getNicknameToken() + " captured " + squares(captured) + "!");
            }
            if (captured >= BIG_CAPTURE) {
                gameManager.addTooltip(player, player.getNicknameToken() + " captured " + squares(captured) + "!");
            }
        }
        if (!result.getSpawnedBombs().isEmpty()) {
            summary("Paint bombs appeared at " + result.getSpawnedBombs().stream()
                    .map(b -> "(" + b.getPosition().getX() + "," + b.getPosition().getY() + ")")
                    .collect(Collectors.joining(" and ")));
        }
    }

    private static String squares(int count) {
        return count + (count == 1 ? " square" : " squares");
    }

    private String nickname(int player) {
        return gameManager.getPlayer(player).getNicknameToken();
    }

    private void summary(String line) {
        gameManager.addToGameSummary(line);
    }

    private void eliminate(Player player, String message) {
        summary(GameManager.formatErrorMessage(player.getNicknameToken() + " - " + message));
        gameManager.addTooltip(player, player.getNicknameToken() + " " + message);
        player.deactivate(player.getNicknameToken() + " " + message);
        player.setScore(-1);
    }

    private void endGame() {
        for (Player player : gameManager.getActivePlayers()) {
            player.setScore(state.score(player.getIndex()));
        }
        gameManager.endGame();
    }

    @Override
    public void onEnd() {
        int[] scores = gameManager.getPlayers().stream().mapToInt(Player::getScore).toArray();
        String[] texts = gameManager.getPlayers().stream()
                .map(p -> p.isActive() ? squares(p.getScore()) : "eliminated")
                .toArray(String[]::new);
        endScreenModule.setScores(scores, texts);
        endScreenModule.setTitleRankingsSprite("logo.png");
    }
}
