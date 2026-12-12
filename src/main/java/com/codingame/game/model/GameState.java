package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure game model: board, robots, portals and rolling bombs, plus every rule of docs/DESIGN.md
 * section 3. It has no dependency on the CodinGame engine so it can be unit tested.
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
    private final List<Bomb> bombs = new ArrayList<>();
    private final PathFinder pathFinder;
    private final List<Crash> pendingCrashes = new ArrayList<>();
    private int nextBombId;

    public GameState(Board board, List<Robot> robots, List<Portal> portals) {
        this.board = board;
        this.robots = robots.stream()
                .sorted(Comparator.comparingInt(Robot::getId))
                .collect(Collectors.toCollection(ArrayList::new));
        this.portals = List.copyOf(portals);
        this.pathFinder = new PathFinder(board, portals);
        robots.forEach(r -> robotsById.put(r.getId(), r));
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

    /** Puts a rolling bomb on the board (bombs are normally launched with BOMB). */
    public Bomb addBomb(int owner, Point p, Direction direction) {
        return addBomb(owner, p, direction, Bomb.NO_FUSE);
    }

    public Bomb addBomb(int owner, Point p, Direction direction, int fuse) {
        Bomb bomb = new Bomb(nextBombId++, owner, p, direction, fuse);
        bombs.add(bomb);
        return bomb;
    }

    /**
     * Removes the robots of a crashed player. Its paint and its bombs stay. The event is also
     * reported by the next {@link #playTurn(int)}.
     */
    public Crash crash(int player) {
        Map<Integer, Point> removed = new LinkedHashMap<>();
        for (Robot robot : robotsOf(player)) {
            removed.put(robot.getId(), robot.getPosition());
        }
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
     * Resolves the actions of every robot, following the turn order of docs/DESIGN.md section 3.
     */
    public TurnResult playTurn(int turn) {
        List<Crash> crashes = takeCrashes();
        Cell[][] before = board.snapshot();
        Set<Robot> stunned = stunnedRobots();
        Movement movement = moveRobots(stunned);
        List<PortalJump> jumps = usePortals(movement.walked());

        PaintBatch batch = new PaintBatch();
        List<PaintClaim> paintClaims = paintClaims(stunned);
        paintClaims.forEach(c -> batch.claim(c.point(), c.robot().getOwner()));
        BombPhase bombPhase = resolveBombs(stunned, movement.walked());
        bombPhase.blasts().forEach(b -> b.cone().forEach(p -> batch.claim(p, b.player())));
        Set<Point> changed = batch.applyTo(board);

        List<PaintEvent> paints = paintClaims.stream().map(c -> c.toEvent(changed, board)).collect(Collectors.toList());
        List<Explosion> explosions = bombPhase.blasts().stream()
                .map(b -> b.toEvent(paintedBy(b.cone(), changed, b.player())))
                .collect(Collectors.toList());
        bombs.clear();
        bombs.addAll(bombPhase.remaining());
        nextBombId = bombPhase.nextBombId();
        bombPhase.launches().forEach(l -> getRobot(l.getRobotId()).setFacing(l.getDirection()));
        bombPhase.relays().forEach(r -> getRobot(r.getRobotId()).setFacing(r.getDirection()));

        Set<Integer> hit = new HashSet<>();
        explosions.forEach(e -> hit.addAll(e.getStunnedRobotIds()));
        Set<Integer> launchers = bombPhase.launches().stream().map(BombLaunch::getRobotId).collect(Collectors.toSet());
        updateTimers(stunned, launchers, hit);
        List<WakeUp> wakeUps = wakeUp();

        return new TurnResult(turn, crashes, ids(stunned), movement.events(), jumps, paints,
                bombPhase.launches(), bombPhase.moves(), bombPhase.relays(), explosions, wakeUps,
                changesSince(before));
    }

    /** Step 1: robots stunned at the start of the turn ignore their command. */
    private Set<Robot> stunnedRobots() {
        return robots.stream().filter(Robot::isStunned).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private boolean obeys(Robot robot, Set<Robot> stunned, ActionType type) {
        return !stunned.contains(robot) && robot.getAction().getType() == type;
    }

    /** Every attempted step, and the robots that actually walked to another square. */
    private record Movement(List<MoveEvent> events, Set<Robot> walked) {
    }

    /** Step 2: simultaneous movement. */
    private Movement moveRobots(Set<Robot> stunned) {
        Map<Robot, Direction> steps = new LinkedHashMap<>();
        Map<Robot, Point> wanted = new LinkedHashMap<>();
        for (Robot robot : robots) {
            Direction step = stunned.contains(robot) ? null : requestedStep(robot);
            if (step == null) {
                continue;
            }
            robot.setFacing(step);
            steps.put(robot, step);
            Point destination = robot.getPosition().add(step);
            if (board.isWalkable(destination)) {
                wanted.put(robot, destination);
            }
        }
        Map<Robot, Point> movers = MovementResolver.resolve(wanted, robots);
        List<MoveEvent> events = new ArrayList<>();
        steps.forEach((robot, step) ->
                events.add(new MoveEvent(robot.getId(), robot.getPosition(), step, !movers.containsKey(robot))));
        movers.forEach(Robot::setPosition);
        return new Movement(events, movers.keySet());
    }

    /** Direction of the step a MOVE command asks for, null for other commands or when there is no path. */
    private Direction requestedStep(Robot robot) {
        Action action = robot.getAction();
        if (action.getType() != ActionType.MOVE) {
            return null;
        }
        if (action.getDirection() != null) {
            return action.getDirection();
        }
        return pathFinder.firstStep(robot.getPosition(), action.getTarget());
    }

    /**
     * Step 3: robots that walked into a portal are transported, unless a robot stands on the exit
     * or another robot is transported to the same exit.
     */
    private List<PortalJump> usePortals(Set<Robot> walked) {
        Map<Robot, Portal> travellers = new LinkedHashMap<>();
        for (Robot robot : walked) {
            portalAt(robot.getPosition()).ifPresent(portal -> travellers.put(robot, portal));
        }
        Map<Point, Long> arrivals = travellers.values().stream()
                .collect(Collectors.groupingBy(Portal::getExit, Collectors.counting()));
        List<PortalJump> jumps = new ArrayList<>();
        travellers.forEach((robot, portal) -> {
            Point exit = portal.getExit();
            if (arrivals.get(exit) == 1 && robotAt(exit).isEmpty()) {
                jumps.add(new PortalJump(robot.getId(), portal.getPosition(), exit));
            }
        });
        jumps.forEach(jump -> getRobot(jump.getRobotId()).setPosition(jump.getExit()));
        return jumps;
    }

    private Optional<Portal> portalAt(Point p) {
        return portals.stream().filter(portal -> portal.getPosition().equals(p)).findFirst();
    }

    // ------------------------------------------------------------------ painting

    /** A square a PAINT command claims, {@code partner} is set for a duo paint bonus square. */
    private record PaintClaim(Robot robot, Point point, Robot partner) {

        PaintEvent toEvent(Set<Point> changed, Board board) {
            boolean painted = changed.contains(point) && board.get(point).isOwnedBy(robot.getOwner());
            return new PaintEvent(robot.getId(), robot.getOwner(), point,
                    partner == null ? PaintEvent.NO_PARTNER : partner.getId(), painted);
        }
    }

    /**
     * Step 4: PAINT claims the robot's square. Duo paint: two adjacent robots of allied players
     * (same team, different players) both painting also claim the square on their far side.
     */
    private List<PaintClaim> paintClaims(Set<Robot> stunned) {
        List<Robot> painters = robots.stream().filter(r -> obeys(r, stunned, ActionType.PAINT))
                .collect(Collectors.toList());
        List<PaintClaim> claims = new ArrayList<>();
        painters.forEach(r -> claims.add(new PaintClaim(r, r.getPosition(), null)));
        for (int i = 0; i < painters.size(); i++) {
            for (int j = i + 1; j < painters.size(); j++) {
                Robot a = painters.get(i);
                Robot b = painters.get(j);
                Direction d = Direction.between(a.getPosition(), b.getPosition());
                if (d == null || a.getOwner() == b.getOwner() || !Rules.sameTeam(a.getOwner(), b.getOwner())) {
                    continue;
                }
                Point behindA = a.getPosition().add(d.opposite());
                Point behindB = b.getPosition().add(d);
                if (board.isWalkable(behindA)) {
                    claims.add(new PaintClaim(a, behindA, b));
                }
                if (board.isWalkable(behindB)) {
                    claims.add(new PaintClaim(b, behindB, a));
                }
            }
        }
        return claims;
    }

    // ------------------------------------------------------------------ bombs

    /** An explosion before painting: the cone is claimed with the owner's colour. */
    private record Blast(int bombId, int player, int subStep, Point impact, Direction direction,
            Explosion.Cause cause, List<Point> cone, List<Integer> stunned) {

        Explosion toEvent(List<Point> painted) {
            return new Explosion(bombId, player, subStep, impact, direction, cause, cone, painted, stunned);
        }
    }

    /** Outcome of the bomb phase, computed without touching the state. */
    private record BombPhase(List<Bomb> remaining, List<BombLaunch> launches, List<BombMove> moves,
            List<BombRelay> relays, List<Blast> blasts, Set<Robot> relayers, int nextBombId) {
    }

    /**
     * Step 5: launches and rolling. A robot that relays a bomb this turn does not launch its own:
     * the phase is simulated, the launches of relayers are cancelled and it is simulated again
     * until no relayer launches.
     */
    private BombPhase resolveBombs(Set<Robot> stunned, Set<Robot> walked) {
        Set<Robot> canRelay = robots.stream().filter(r -> obeys(r, stunned, ActionType.BOMB))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Robot> launchers = canRelay.stream().filter(r -> r.getCooldown() == 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        while (true) {
            BombPhase phase = new BombSimulation(launchers, canRelay, walked).run();
            Set<Robot> both = new HashSet<>(phase.relayers());
            both.retainAll(launchers);
            if (both.isEmpty()) {
                return phase;
            }
            launchers.removeAll(both);
        }
    }

    /** One simulation of the bomb phase. */
    private final class BombSimulation {

        /** A bomb during the simulation. */
        private final class Rolling {

            final int id;
            int owner;
            Point position;
            Direction direction;
            int fuse;

            Rolling(int id, int owner, Point position, Direction direction, int fuse) {
                this.id = id;
                this.owner = owner;
                this.position = position;
                this.direction = direction;
                this.fuse = fuse;
            }

            Point next() {
                return position.add(direction);
            }
        }

        private final Set<Robot> launchers;
        private final Set<Robot> canRelay;
        private final Set<Robot> walked;
        private final List<Rolling> live = new ArrayList<>();
        private final List<BombLaunch> launches = new ArrayList<>();
        private final List<BombMove> moves = new ArrayList<>();
        private final List<BombRelay> relays = new ArrayList<>();
        private final List<Blast> blasts = new ArrayList<>();
        private final Set<Robot> relayers = new LinkedHashSet<>();
        private int nextId = nextBombId;

        BombSimulation(Set<Robot> launchers, Set<Robot> canRelay, Set<Robot> walked) {
            this.launchers = launchers;
            this.canRelay = canRelay;
            this.walked = walked;
        }

        BombPhase run() {
            bombs.forEach(b -> live.add(new Rolling(b.getId(), b.getOwner(), b.getPosition(), b.getDirection(),
                    b.getFuse())));
            // sub-step 0: a robot that arrived on a bomb this turn sets it off
            for (Rolling bomb : new ArrayList<>(live)) {
                Optional<Robot> robot = robotAt(bomb.position);
                if (robot.isPresent() && walked.contains(robot.get())) {
                    explode(bomb, bomb.position, 0, Explosion.Cause.ROBOT);
                }
            }
            for (Robot robot : launchers) {
                Rolling bomb = new Rolling(nextId++, robot.getOwner(), robot.getPosition(),
                        robot.getAction().getDirection(), robot.getAction().getFuse());
                live.add(bomb);
                launches.add(new BombLaunch(bomb.id, robot.getId(), robot.getOwner(), bomb.position, bomb.direction));
            }
            for (int subStep = 1; subStep <= Rules.BOMB_SPEED; subStep++) {
                roll(subStep);
            }
            live.sort(Comparator.comparingInt(b -> b.id));
            List<Bomb> remaining = live.stream().map(b -> new Bomb(b.id, b.owner, b.position, b.direction, b.fuse))
                    .collect(Collectors.toList());
            return new BombPhase(remaining, launches, moves, relays, blasts, relayers, nextId);
        }

        /** Every live bomb rolls one square, or explodes. */
        private void roll(int subStep) {
            List<Rolling> movers = new ArrayList<>();
            Set<Point> stayingBlasts = new HashSet<>();
            Map<Rolling, Point> blastAt = new LinkedHashMap<>();
            Map<Rolling, Explosion.Cause> causes = new HashMap<>();
            // wall or edge ahead: explodes on its current square
            for (Rolling bomb : live) {
                if (board.isWalkable(bomb.next())) {
                    movers.add(bomb);
                } else {
                    blastAt.put(bomb, bomb.position);
                    causes.put(bomb, Explosion.Cause.WALL);
                    stayingBlasts.add(bomb.position);
                }
            }
            // two bombs crossing each other: each explodes on its current square
            for (Rolling a : movers) {
                for (Rolling b : movers) {
                    if (a != b && a.next().equals(b.position) && b.next().equals(a.position)) {
                        blastAt.put(a, a.position);
                        causes.put(a, Explosion.Cause.BOMB);
                        stayingBlasts.add(a.position);
                    }
                }
            }
            movers.removeAll(blastAt.keySet());
            // entering the square of a bomb exploding in place, or the same square as another bomb
            Map<Point, Long> demand = movers.stream().collect(Collectors.groupingBy(Rolling::next, Collectors.counting()));
            for (Rolling bomb : movers) {
                Point next = bomb.next();
                if (stayingBlasts.contains(next) || demand.get(next) > 1) {
                    blastAt.put(bomb, next);
                    causes.put(bomb, Explosion.Cause.BOMB);
                }
            }
            movers.removeAll(blastAt.keySet());
            for (Rolling bomb : movers) {
                Point from = bomb.position;
                bomb.position = bomb.next();
                if (bomb.fuse != Bomb.NO_FUSE) {
                    bomb.fuse--;
                }
                moves.add(new BombMove(bomb.id, subStep, from, bomb.position));
            }
            blastAt.forEach((bomb, at) -> {
                if (!at.equals(bomb.position)) {
                    moves.add(new BombMove(bomb.id, subStep, bomb.position, at));
                }
                explode(bomb, at, subStep, causes.get(bomb));
            });
            // a bomb entering a robot's square explodes, unless an allied robot relays it
            for (Rolling bomb : movers) {
                Optional<Robot> robot = robotAt(bomb.position);
                if (robot.isEmpty()) {
                    if (bomb.fuse == 0) {
                        explode(bomb, bomb.position, subStep, Explosion.Cause.FUSE);
                    }
                    continue;
                }
                Robot r = robot.get();
                if (canRelay.contains(r) && Rules.sameTeam(r.getOwner(), bomb.owner)) {
                    relays.add(new BombRelay(bomb.id, subStep, r.getId(), bomb.position, bomb.owner, r.getOwner(),
                            r.getAction().getDirection(), r.getAction().getFuse()));
                    bomb.owner = r.getOwner();
                    bomb.direction = r.getAction().getDirection();
                    bomb.fuse = r.getAction().getFuse();
                    relayers.add(r);
                } else {
                    explode(bomb, bomb.position, subStep, Explosion.Cause.ROBOT);
                }
            }
        }

        private void explode(Rolling bomb, Point impact, int subStep, Explosion.Cause cause) {
            live.remove(bomb);
            List<Integer> stunned = robots.stream().filter(r -> r.getPosition().equals(impact))
                    .map(Robot::getId).collect(Collectors.toList());
            blasts.add(new Blast(bomb.id, bomb.owner, subStep, impact, bomb.direction, cause,
                    cone(impact, bomb.direction), stunned));
        }
    }

    /**
     * T-shaped cone of an explosion pointing back toward the thrower: the impact square p, p - d
     * and the two squares beside p - d. Walls and squares outside the board are skipped.
     */
    public List<Point> cone(Point impact, Direction direction) {
        Point back = impact.add(direction.opposite());
        List<Point> cone = new ArrayList<>();
        cone.add(impact);
        cone.add(back);
        for (Direction side : direction.perpendiculars()) {
            cone.add(back.add(side));
        }
        return cone.stream().filter(board::isWalkable).collect(Collectors.toList());
    }

    // ------------------------------------------------------------------ timers

    /** Step 6: cooldowns and stuns. */
    private void updateTimers(Set<Robot> stunned, Set<Integer> launchers, Set<Integer> hit) {
        for (Robot robot : robots) {
            robot.setCooldown(launchers.contains(robot.getId()) ? Rules.BOMB_COOLDOWN
                    : Math.max(0, robot.getCooldown() - 1));
            if (stunned.contains(robot)) {
                robot.setStun(robot.getStun() - 1);
            }
            if (hit.contains(robot.getId())) {
                robot.setStun(Rules.STUN_DURATION);
            }
        }
    }

    /** Step 7: a stunned robot next to a robot of its team that is not stunned loses 1 more stun. */
    private List<WakeUp> wakeUp() {
        Map<Robot, Robot> helpers = new LinkedHashMap<>();
        for (Robot robot : robots) {
            if (!robot.isStunned()) {
                continue;
            }
            robots.stream()
                    .filter(o -> !o.isStunned() && o.getTeam() == robot.getTeam()
                            && o.getPosition().manhattan(robot.getPosition()) == 1)
                    .findFirst()
                    .ifPresent(helper -> helpers.put(robot, helper));
        }
        List<WakeUp> wakeUps = new ArrayList<>();
        helpers.forEach((robot, helper) -> {
            robot.setStun(robot.getStun() - 1);
            wakeUps.add(new WakeUp(robot.getId(), helper.getId(), robot.getStun()));
        });
        return wakeUps;
    }

    // ------------------------------------------------------------------ helpers

    /** Squares of the list painted with the player's colour during the last batch. */
    private List<Point> paintedBy(List<Point> squares, Set<Point> changed, int player) {
        return squares.stream()
                .filter(p -> changed.contains(p) && board.get(p).isOwnedBy(player))
                .collect(Collectors.toList());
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

    private static List<Integer> ids(Set<Robot> robots) {
        return robots.stream().map(Robot::getId).collect(Collectors.toList());
    }
}
