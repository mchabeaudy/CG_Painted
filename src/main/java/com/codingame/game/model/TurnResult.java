package com.codingame.game.model;

import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.SwapEvent;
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
    private final List<DashEvent> dashes;
    private final List<SwapEvent> swaps;
    private final List<BombLaunch> launches;
    private final List<BombMove> bombMoves;
    private final List<Explosion> explosions;
    private final List<PaintEvent> paints;
    private final List<SquareChange> changes;

    TurnResult(int turn, List<Crash> crashes, List<Integer> stunnedRobotIds, List<MoveEvent> moves,
            List<PortalJump> portalJumps, List<DashEvent> dashes, List<SwapEvent> swaps, List<BombLaunch> launches,
            List<BombMove> bombMoves, List<Explosion> explosions, List<PaintEvent> paints,
            List<SquareChange> changes) {
        this.turn = turn;
        this.crashes = List.copyOf(crashes);
        this.stunnedRobotIds = List.copyOf(stunnedRobotIds);
        this.moves = List.copyOf(moves);
        this.portalJumps = List.copyOf(portalJumps);
        this.dashes = List.copyOf(dashes);
        this.swaps = List.copyOf(swaps);
        this.launches = List.copyOf(launches);
        this.bombMoves = List.copyOf(bombMoves);
        this.explosions = List.copyOf(explosions);
        this.paints = List.copyOf(paints);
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

    /** Dashes, in robot id order, after the moves and portal jumps. */
    public List<DashEvent> getDashes() {
        return dashes;
    }

    /** Robots tackled by a dash this turn (stunned for {@link Rules#TACKLE_STUN} turn). */
    public List<Integer> getTackledRobotIds() {
        return dashes.stream().filter(DashEvent::isTackle).map(DashEvent::getTackledRobotId).distinct()
                .collect(Collectors.toList());
    }

    /** Swaps between an attacker and a painter robot of its team, after the dashes. */
    public List<SwapEvent> getSwaps() {
        return swaps;
    }

    /**
     * New bombs (BOMB commands of robots that are not stunned or knocked out, on bomb cooldown 0).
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

    /** Explosions in order of sub-step (0, 1, 2). */
    public List<Explosion> getExplosions() {
        return explosions;
    }

    /** Squares claimed by the painter robots at the end of the turn. */
    public List<PaintEvent> getPaints() {
        return paints;
    }

    /** Every square whose colour differs between the start and the end of the turn. */
    public List<SquareChange> getChanges() {
        return changes;
    }
}
