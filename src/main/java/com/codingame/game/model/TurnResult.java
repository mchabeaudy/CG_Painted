package com.codingame.game.model;

import com.codingame.game.model.event.Capture;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.ShotEvent;
import com.codingame.game.model.event.SquareChange;
import java.util.List;

/**
 * Everything that happened during one turn, in resolution order: what the viewer animates and
 * what the referee reports in the game summary.
 */
public final class TurnResult {

    private final int turn;
    private final List<Integer> stunnedRobotIds;
    private final List<MoveEvent> moves;
    private final List<PortalJump> portalJumps;
    private final List<ShotEvent> shots;
    private final List<Point> robotPaint;
    private final List<Explosion> explosions;
    private final List<Capture> captures;
    private final List<Bomb> spawnedBombs;
    private final List<SquareChange> changes;

    TurnResult(int turn, List<Integer> stunnedRobotIds, List<MoveEvent> moves, List<PortalJump> portalJumps,
            List<ShotEvent> shots, List<Point> robotPaint, List<Explosion> explosions, List<Capture> captures,
            List<Bomb> spawnedBombs, List<SquareChange> changes) {
        this.turn = turn;
        this.stunnedRobotIds = List.copyOf(stunnedRobotIds);
        this.moves = List.copyOf(moves);
        this.portalJumps = List.copyOf(portalJumps);
        this.shots = List.copyOf(shots);
        this.robotPaint = List.copyOf(robotPaint);
        this.explosions = List.copyOf(explosions);
        this.captures = List.copyOf(captures);
        this.spawnedBombs = List.copyOf(spawnedBombs);
        this.changes = List.copyOf(changes);
    }

    public int getTurn() {
        return turn;
    }

    /** Robots that were stunned at the start of the turn and ignored their command. */
    public List<Integer> getStunnedRobotIds() {
        return stunnedRobotIds;
    }

    /** Every attempted step (MOVE commands that gave a direction), successful or blocked. */
    public List<MoveEvent> getMoves() {
        return moves;
    }

    /** Robots transported by a portal, after their move. */
    public List<PortalJump> getPortalJumps() {
        return portalJumps;
    }

    /** Shots fired (SHOOT commands while on cooldown or stunned do not appear). */
    public List<ShotEvent> getShots() {
        return shots;
    }

    /** Squares whose colour changed when the robots painted the square they stand on. */
    public List<Point> getRobotPaint() {
        return robotPaint;
    }

    public List<Explosion> getExplosions() {
        return explosions;
    }

    /** Captured areas, one event per area. */
    public List<Capture> getCaptures() {
        return captures;
    }

    /** Bombs that appeared at the end of the turn. */
    public List<Bomb> getSpawnedBombs() {
        return spawnedBombs;
    }

    /** Every square whose colour differs between the start and the end of the turn. */
    public List<SquareChange> getChanges() {
        return changes;
    }

    /** Number of squares captured by the player this turn. */
    public int capturedBy(int player) {
        return captures.stream().filter(c -> c.getPlayer() == player).mapToInt(Capture::getSize).sum();
    }
}
