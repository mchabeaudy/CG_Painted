package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.SquareChange;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure game model: board, robots, portals and rolling bombs, and the turn pipeline of
 * docs/DESIGN.md section 3. It has no dependency on the CodinGame engine so it can be unit tested.
 *
 * <p>Usage: set the {@link Robot#setAction(Action) action} of every robot, then call
 * {@link #playTurn(int)}. A crashed player is removed with {@link #crash(int)}.
 */
public final class GameState {

    private final Board board;
    /** Robots still on the board, by increasing id. */
    private final List<Robot> robots;
    /** Every robot of the game, removed ones included. */
    private final Map<Integer, Robot> robotsById = new HashMap<>();
    private final List<Portal> portals;
    /** Bombs on the board, by increasing id. */
    private final List<Bomb> bombs = new ArrayList<>();
    private final MovementPhase movementPhase;
    private final PathFinder pathFinder;
    private final PortalPhase portalPhase;
    private final DashPhase dashPhase;
    private final List<Crash> pendingCrashes = new ArrayList<>();
    private int nextBombId;

    /**
     * @param halfTurn true when the map is symmetric by a half turn, false for a left/right mirror:
     *     team 1 breaks the ties of {@code MOVE x y} in the mirrored order (see {@link PathFinder})
     */
    public GameState(Board board, List<Robot> robots, List<Portal> portals, boolean halfTurn) {
        this.board = board;
        this.robots = robots.stream()
                .sorted(Comparator.comparingInt(Robot::getId))
                .collect(Collectors.toCollection(ArrayList::new));
        this.portals = List.copyOf(portals);
        robots.forEach(r -> robotsById.put(r.getId(), r));
        this.pathFinder = new PathFinder(board, portals, halfTurn);
        this.movementPhase = new MovementPhase(board, pathFinder);
        this.portalPhase = new PortalPhase(portals);
        this.dashPhase = new DashPhase(board);
    }

    /** Paints the starting squares of the robots. */
    public void paintSpawns() {
        robots.forEach(r -> board.set(r.getPosition(), Cell.ofPlayer(r.getOwner())));
    }

    // ------------------------------------------------------------------ queries

    public Board getBoard() {
        return board;
    }

    /** Robots on the board (crashed players' robots are removed), by increasing id. */
    public List<Robot> getRobots() {
        return Collections.unmodifiableList(robots);
    }

    /** Any robot of the game, including removed ones. */
    public Robot getRobot(int id) {
        return robotsById.get(id);
    }

    /** Robots of the player still on the board, by increasing id. */
    public List<Robot> robotsOf(int player) {
        return robots.stream().filter(r -> r.getOwner() == player).collect(Collectors.toList());
    }

    public Optional<Robot> robotAt(Point p) {
        return robots.stream().filter(r -> r.getPosition().equals(p)).findFirst();
    }

    /** True when {@code MOVE x y} toward the target gives the robot a step. */
    boolean hasPath(Robot robot, Point target) {
        return pathFinder.firstStep(robot.getTeam(), robot.getPosition(), target) != null;
    }

    public List<Portal> getPortals() {
        return portals;
    }

    /** Rolling bombs, by increasing id. */
    public List<Bomb> getBombs() {
        return Collections.unmodifiableList(bombs);
    }

    /** Number of squares painted by the player. */
    public int score(int player) {
        return board.score(player);
    }

    /** Number of squares painted by the team: the score of both its players. */
    public int teamScore(int team) {
        return board.teamScore(team);
    }

    /** Puts a bomb on the board with the next free id; it rolls during the next turn played. */
    public Bomb addBomb(int owner, Point p, Direction direction, int fuse) {
        Bomb bomb = new Bomb(nextBombId++, owner, p, direction, fuse);
        bombs.add(bomb);
        return bomb;
    }

    // ------------------------------------------------------------------ crashes

    /**
     * Removes the robots of a crashed player. Its paint and its bombs stay. The event is also
     * reported by the next {@link #playTurn(int)}.
     */
    public Crash crash(int player) {
        Map<Integer, Point> removed = new LinkedHashMap<>();
        robotsOf(player).forEach(robot -> removed.put(robot.getId(), robot.getPosition()));
        robots.removeIf(r -> r.getOwner() == player);
        Crash crash = new Crash(player, removed);
        pendingCrashes.add(crash);
        return crash;
    }

    /** Crashes since the last turn, which are then no longer pending. */
    public List<Crash> takeCrashes() {
        List<Crash> crashes = List.copyOf(pendingCrashes);
        pendingCrashes.clear();
        return crashes;
    }

    // ------------------------------------------------------------------ turn

    /**
     * Resolves the commands of every robot: the steps below are those of docs/DESIGN.md section 3,
     * in the same order, one phase class per step. The paint of the painters (step 7) and of the
     * explosions (step 6) is applied at once in step 8.
     */
    public TurnResult playTurn(int turn) {
        List<Crash> crashes = takeCrashes();
        Cell[][] boardBefore = board.snapshot();

        // 1. Robots stunned at the start of the turn ignore their command.
        Orders orders = Orders.of(robots);
        // 2. Movement, all robots at once.
        MovementPhase.Outcome movement = movementPhase.play(robots, orders);
        // 3. Portals, for the robots that walked into one.
        List<PortalJump> portalJumps = portalPhase.play(movement.walked(), robots);
        // 4. Dashes and tackles.
        DashPhase.Outcome dashes = dashPhase.play(robots, orders);
        Set<Integer> tackledIds = dashes.tackledIds();
        // 5. Swaps (a tackled robot does not swap).
        SwapPhase.Outcome swaps = SwapPhase.play(robots, orders, tackledIds);
        // 6. Bombs: trap, rolling sub-steps, launches.
        BombPhase.Outcome bombing = new BombPhase(board, portals, robots, bombs, orders, this::addBomb, tackledIds)
                .play();
        Set<Integer> knockedOutIds = new HashSet<>(tackledIds);
        knockedOutIds.addAll(bombing.hitRobotIds());
        // 7. Painters claim their square and their dash trail.
        List<PaintPhase.Claim> paintClaims = PaintPhase.claims(robots, orders, knockedOutIds,
                dashes.events(), board);
        // 8. Every claim of steps 6 and 7 is painted at once.
        Set<Point> repainted = applyPaint(paintClaims, bombing.blasts());
        // 9. Cooldowns and stuns.
        TimerPhase.updateTimers(robots, orders, new TimerPhase.Usage(bombing.launcherIds(), dashes.dasherIds(),
                swaps.swapperIds(), bombing.hitRobotIds(), tackledIds));

        List<PaintEvent> paints = paintClaims.stream().map(claim -> claim.toEvent(repainted, board))
                .collect(Collectors.toList());
        List<Explosion> explosions = bombing.blasts().stream().map(blast -> blast.toEvent(repainted, board))
                .collect(Collectors.toList());
        return new TurnResult(turn, crashes, ids(orders.stunned()), movement.events(), portalJumps, dashes.events(),
                swaps.events(), bombing.launches(), bombing.moves(), explosions, paints, changesSince(boardBefore));
    }

    /**
     * Step 8: every claim is applied at once (see {@link PaintBatch} for conflicts).
     *
     * @return the squares whose colour changed
     */
    private Set<Point> applyPaint(List<PaintPhase.Claim> paintClaims, List<BombPhase.Blast> blasts) {
        PaintBatch batch = new PaintBatch();
        paintClaims.forEach(claim -> batch.claim(claim.point(), claim.player()));
        blasts.forEach(blast -> blast.cone().forEach(p -> batch.claim(p, blast.player())));
        return batch.applyTo(board);
    }

    private List<SquareChange> changesSince(Cell[][] before) {
        List<SquareChange> changes = new ArrayList<>();
        for (Point p : board.points()) {
            Cell previous = before[p.getY()][p.getX()];
            if (previous != board.get(p)) {
                changes.add(new SquareChange(p, previous, board.get(p)));
            }
        }
        return changes;
    }

    private static List<Integer> ids(List<Robot> robots) {
        return robots.stream().map(Robot::getId).collect(Collectors.toList());
    }
}
