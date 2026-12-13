package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.WakeUp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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
public class GameState {

    private final Board board;
    /** Robots still on the board, by increasing id. */
    private final List<Robot> robots;
    /** Every robot of the game, removed ones included. */
    private final Map<Integer, Robot> robotsById = new HashMap<>();
    private final List<Portal> portals;
    /** Bombs on the board, by increasing id. */
    private final List<Bomb> bombs = new ArrayList<>();
    private final MovementPhase movementPhase;
    private final PortalPhase portalPhase;
    private final PaintPhase paintPhase;
    private final List<Crash> pendingCrashes = new ArrayList<>();
    private int nextBombId;
    private RolePhase rolePhase;
    private RuleOptions options = RuleOptions.DEFAULT;

    /** A game on a left/right mirrored map (see the other constructor). */
    public GameState(Board board, List<Robot> robots, List<Portal> portals) {
        this(board, robots, portals, false);
    }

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
        this.movementPhase = new MovementPhase(board, new PathFinder(board, portals, halfTurn));
        this.portalPhase = new PortalPhase(portals);
        this.paintPhase = new PaintPhase(board);
    }

    /** Paints the starting squares of the robots. */
    public void paintSpawns() {
        robots.forEach(r -> board.set(r.getPosition(), Cell.ofPlayer(r.getOwner())));
    }

    /** Experimental rule variants (balance lab only); the game always uses the defaults. */
    public void setOptions(RuleOptions options) {
        this.options = options;
        this.rolePhase = options.roles.enabled ? new RolePhase(board, options.roles, portals) : null;
    }

    /** Roles variant (lab): removes the active barriers (call before the final score is read). */
    public void clearBarriers() {
        if (rolePhase != null) {
            rolePhase.clearBarriers();
            rolePhase.clearCrates();
        }
    }

    /** Crates variant (lab): puts a crate on a free walkable square. */
    public void placeCrate(Point p, int hp) {
        rolePhase.placeCrate(p, hp);
    }

    /** Crates variant (lab): crates as {x, y, hp}. */
    public List<int[]> crates() {
        return rolePhase == null ? List.of() : rolePhase.crateList();
    }

    /** Roles variant (lab): kit statistics of the last turn played. */
    public RoleReport roleReport() {
        return rolePhase == null ? null : rolePhase.report;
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
     * Resolves the commands of every robot. Each step is one phase of docs/DESIGN.md section 3; the
     * paint of steps 4 and 5 is only applied at step 6, all at once.
     */
    public TurnResult playTurn(int turn) {
        List<Crash> crashes = takeCrashes();
        Cell[][] before = board.snapshot();

        Set<Integer> tackled = Set.of();
        if (rolePhase != null) {
            rolePhase.report = new RoleReport();
            rolePhase.filterCommands(robots);
            rolePhase.crateActions(robots, bombs);
        }
        Orders orders = Orders.of(robots);                                          // 1. stunned robots
        MovementPhase.Outcome movement = movementPhase.play(robots, orders);       // 2. movement
        List<PortalJump> jumps = portalPhase.play(movement.walked(), robots);      // 3. portals
        if (rolePhase != null) {                                                   // 3b. roles: dash, swap, barrier
            tackled = rolePhase.dash(robots, orders);
            rolePhase.swap(robots, orders);
            rolePhase.barrier(robots, orders, bombs);
        }
        List<PaintPhase.Claim> paintClaims = paintPhase.claims(orders, robots, options.roles, tackled); // 4. paint claims
        // 5. rolling bombs. Unlike the other phases, which keep only the board, a BombPhase holds the
        // state of one turn (stopped bombs, relayers, hit robots), so a new one is built every turn.
        BombPhase bombPhase = new BombPhase(board, robots, bombs, orders, this::addBomb, options);
        bombPhase.markHit(tackled);
        BombPhase.Outcome bombResult = bombPhase.play();
        if (rolePhase != null) {
            rolePhase.bombHits(bombResult.blasts());
        }
        Set<Point> changed = applyPaint(paintClaims, bombResult.blasts());          // 6. painting
        Set<Integer> bombHit = Set.copyOf(bombResult.hitRobotIds());
        TimerPhase.updateTimers(robots, orders, bombResult, options.bombCooldown);                       // 7. timers
        if (rolePhase != null) {
            RuleOptions.Roles ro = options.roles;
            for (Robot robot : robots) {
                int id = robot.getId();
                robot.setKitCooldowns(
                        rolePhase.report.dashUsers.contains(id) ? ro.dashCooldown : Math.max(0, robot.getDashCooldown() - 1),
                        rolePhase.report.barrierUsers.contains(id) ? ro.barrierCooldown : Math.max(0, robot.getBarrierCooldown() - 1),
                        rolePhase.report.swapUsers.contains(id) ? ro.swapCooldown : Math.max(0, robot.getSwapCooldown() - 1));
                if (tackled.contains(id) && !bombHit.contains(id)) {
                    robot.setStun(Math.max(robot.getStun(), ro.dashStun));
                }
            }
            rolePhase.tick();
        }
        List<WakeUp> wakeUps = TimerPhase.wakeUp(robots);                           // 8. wake-up

        List<PaintEvent> paints = paintClaims.stream().map(c -> c.toEvent(changed, board))
                .collect(Collectors.toList());
        List<Explosion> explosions = bombResult.blasts().stream().map(b -> b.toEvent(changed, board))
                .collect(Collectors.toList());
        return new TurnResult(turn, crashes, ids(orders.stunned()), movement.events(), jumps, paints,
                bombResult.launches(), bombResult.moves(), bombResult.relays(), explosions, wakeUps,
                changesSince(before));
    }

    /**
     * Step 6: every claim is applied at once (see {@link PaintBatch} for conflicts).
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
