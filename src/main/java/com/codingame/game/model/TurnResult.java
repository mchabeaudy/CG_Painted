package com.codingame.game.model;

import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.BombRelay;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.WakeUp;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Everything that happened during one turn, in resolution order: what the viewer animates and
 * what the referee reports in the game summary.
 */
public final class TurnResult {

    private final int turn;
    private final List<Crash> crashes;
    private final List<Integer> stunnedRobotIds;
    private final List<MoveEvent> moves;
    private final List<PortalJump> portalJumps;
    private final List<PaintEvent> paints;
    private final List<BombLaunch> launches;
    private final List<BombMove> bombMoves;
    private final List<BombRelay> relays;
    private final List<Explosion> explosions;
    private final List<WakeUp> wakeUps;
    private final List<SquareChange> changes;

    TurnResult(int turn, List<Crash> crashes, List<Integer> stunnedRobotIds, List<MoveEvent> moves,
            List<PortalJump> portalJumps, List<PaintEvent> paints, List<BombLaunch> launches,
            List<BombMove> bombMoves, List<BombRelay> relays, List<Explosion> explosions, List<WakeUp> wakeUps,
            List<SquareChange> changes) {
        this.turn = turn;
        this.crashes = List.copyOf(crashes);
        this.stunnedRobotIds = List.copyOf(stunnedRobotIds);
        this.moves = List.copyOf(moves);
        this.portalJumps = List.copyOf(portalJumps);
        this.paints = List.copyOf(paints);
        this.launches = List.copyOf(launches);
        this.bombMoves = List.copyOf(bombMoves);
        this.relays = List.copyOf(relays);
        this.explosions = List.copyOf(explosions);
        this.wakeUps = List.copyOf(wakeUps);
        this.changes = List.copyOf(changes);
    }

    public int getTurn() {
        return turn;
    }

    /** Players who crashed before this turn was played (their robots are already removed). */
    public List<Crash> getCrashes() {
        return crashes;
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

    /** Squares claimed by PAINT commands, duo paint bonus squares included. */
    public List<PaintEvent> getPaints() {
        return paints;
    }

    /**
     * New bombs (BOMB commands of robots that are not stunned, on cooldown 0 and did not relay).
     * They stay on the launcher's square this turn and start rolling on the next one.
     */
    public List<BombLaunch> getLaunches() {
        return launches;
    }

    /** Every square rolled by a bomb, in sub-step order (sub-step 1 then 2). */
    public List<BombMove> getBombMoves() {
        return bombMoves;
    }

    /** The bomb moves of one sub-step (1 or 2). */
    public List<BombMove> getBombMoves(int subStep) {
        return bombMoves.stream().filter(m -> m.getSubStep() == subStep).collect(Collectors.toList());
    }

    /** Bombs stopped by a relayer this turn: they start rolling in their new direction next turn. */
    public List<BombRelay> getRelays() {
        return relays;
    }

    /** Explosions in order of sub-step (0, 1, 2). */
    public List<Explosion> getExplosions() {
        return explosions;
    }

    /** Stunned robots helped by an adjacent ally at the end of the turn. */
    public List<WakeUp> getWakeUps() {
        return wakeUps;
    }

    /** Every square whose colour differs between the start and the end of the turn. */
    public List<SquareChange> getChanges() {
        return changes;
    }
}
