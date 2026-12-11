package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.Capture;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PortalJump;
import com.codingame.game.model.event.ShotEvent;
import com.codingame.game.model.event.SquareChange;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Pure game model: board, robots, portals and bombs, plus every rule of docs/DESIGN.md section 3.
 * It has no dependency on the CodinGame engine so it can be unit tested.
 *
 * <p>Usage: set the {@link Robot#setAction(Action) action} of every robot, then call
 * {@link #playTurn(int)}.
 */
public class GameState {

    private final Board board;
    private final List<Robot> robots;
    private final Map<Integer, Robot> robotsById = new HashMap<>();
    private final List<Portal> portals;
    private final List<Bomb> bombs = new ArrayList<>();
    private final PathFinder pathFinder;
    private final UnaryOperator<Point> mirror;
    private final boolean bombSpawning;
    private final Random random;
    private int nextBombId;

    /**
     * @param mirror       symmetry of the map, used to spawn bombs in symmetric pairs
     * @param bombSpawning whether bombs appear every {@link Rules#BOMB_INTERVAL} turns
     * @param random       source of the bomb positions
     */
    public GameState(Board board, List<Robot> robots, List<Portal> portals, UnaryOperator<Point> mirror,
            boolean bombSpawning, Random random) {
        this.board = board;
        this.robots = robots.stream()
                .sorted(Comparator.comparingInt(Robot::getId))
                .collect(Collectors.toUnmodifiableList());
        this.portals = List.copyOf(portals);
        this.pathFinder = new PathFinder(board, portals);
        this.mirror = mirror;
        this.bombSpawning = bombSpawning;
        this.random = random;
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

    /** Every robot, by increasing id. */
    public List<Robot> getRobots() {
        return robots;
    }

    public Robot getRobot(int id) {
        return robotsById.get(id);
    }

    public List<Robot> robotsOf(int player) {
        return robots.stream().filter(r -> r.getOwner() == player).collect(Collectors.toList());
    }

    public Optional<Robot> robotAt(Point p) {
        return robots.stream().filter(r -> r.getPosition().equals(p)).findFirst();
    }

    public List<Portal> getPortals() {
        return portals;
    }

    public List<Bomb> getBombs() {
        return Collections.unmodifiableList(bombs);
    }

    /** Number of squares painted by the player. */
    public int score(int player) {
        return board.score(player);
    }

    /** Puts a bomb on the board (bombs normally appear by themselves at the end of a turn). */
    public Bomb addBomb(Point p) {
        Bomb bomb = new Bomb(nextBombId++, p);
        bombs.add(bomb);
        return bomb;
    }

    // ------------------------------------------------------------------ turn

    /** Resolves the actions of every robot. */
    public TurnResult playTurn(int turn) {
        Cell[][] before = board.snapshot();
        List<Robot> stunned = robots.stream().filter(Robot::isStunned).collect(Collectors.toList());

        List<MoveEvent> moves = new ArrayList<>();
        Set<Robot> walked = move(stunned, moves);
        List<PortalJump> jumps = usePortals(walked);
        List<ShotEvent> shots = shoot(stunned);
        List<Point> robotPaint = paintUnderRobots();
        List<Explosion> explosions = explodeBombs();
        List<Capture> captures = capture();
        List<Bomb> spawned = shouldSpawnBombs(turn) ? spawnBombs() : List.of();
        updateTimers(stunned, shots);

        return new TurnResult(turn, ids(stunned), moves, jumps, shots, robotPaint, explosions, captures, spawned,
                changesSince(before));
    }

    /** Simultaneous movement. Returns the robots that walked to another square. */
    private Set<Robot> move(List<Robot> stunned, List<MoveEvent> moves) {
        Map<Robot, Direction> steps = new LinkedHashMap<>();
        Map<Robot, Point> wanted = new LinkedHashMap<>();
        for (Robot robot : robots) {
            Action action = robot.getAction();
            if (stunned.contains(robot) || action.getType() != ActionType.MOVE) {
                continue;
            }
            Direction step = action.getDirection() != null ? action.getDirection()
                    : pathFinder.firstStep(robot.getPosition(), action.getTarget());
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
        steps.forEach((robot, step) ->
                moves.add(new MoveEvent(robot.getId(), robot.getPosition(), step, !movers.containsKey(robot))));
        movers.forEach(Robot::setPosition);
        return movers.keySet();
    }

    /**
     * Robots that walked into a portal are transported, unless a robot stands on the exit or
     * another robot is transported to the same exit.
     */
    private List<PortalJump> usePortals(Set<Robot> walked) {
        Map<Robot, Portal> travellers = new LinkedHashMap<>();
        for (Robot robot : walked) {
            portalAt(robot.getPosition()).ifPresent(portal -> travellers.put(robot, portal));
        }
        Map<Point, Long> arrivals = travellers.values().stream()
                .collect(Collectors.groupingBy(Portal::getExit, Collectors.counting()));
        List<PortalJump> jumps = new ArrayList<>();
        for (Map.Entry<Robot, Portal> travel : travellers.entrySet()) {
            Point exit = travel.getValue().getExit();
            if (arrivals.get(exit) == 1 && robotAt(exit).isEmpty()) {
                jumps.add(new PortalJump(travel.getKey().getId(), travel.getValue().getPosition(), exit));
            }
        }
        jumps.forEach(jump -> getRobot(jump.getRobotId()).setPosition(jump.getExit()));
        return jumps;
    }

    private Optional<Portal> portalAt(Point p) {
        return portals.stream().filter(portal -> portal.getPosition().equals(p)).findFirst();
    }

    /** Simultaneous shots, from the positions after movement. */
    private List<ShotEvent> shoot(List<Robot> stunned) {
        List<Robot> shooters = robots.stream()
                .filter(r -> r.getAction().getType() == ActionType.SHOOT && !stunned.contains(r)
                        && r.getCooldown() == 0)
                .collect(Collectors.toList());
        Map<Robot, List<Point>> paths = new LinkedHashMap<>();
        PaintBatch batch = new PaintBatch();
        for (Robot shooter : shooters) {
            shooter.setFacing(shooter.getAction().getDirection());
            List<Point> path = shotPath(shooter.getPosition(), shooter.getAction().getDirection());
            path.forEach(p -> batch.claim(p, shooter.getOwner()));
            paths.put(shooter, path);
        }
        Set<Point> changed = batch.applyTo(board);
        List<ShotEvent> shots = new ArrayList<>();
        paths.forEach((shooter, path) -> {
            Optional<Robot> hit = path.isEmpty() ? Optional.empty() : robotAt(path.get(path.size() - 1));
            shots.add(new ShotEvent(shooter.getId(), shooter.getOwner(), shooter.getPosition(),
                    shooter.getAction().getDirection(), path, paintedBy(path, changed, shooter.getOwner()),
                    hit.map(Robot::getId).orElse(ShotEvent.NO_ROBOT),
                    hit.filter(r -> r.getOwner() != shooter.getOwner()).isPresent()));
        });
        return shots;
    }

    /** Squares reached by a shot: up to the range, before a wall or the edge, up to the first robot. */
    private List<Point> shotPath(Point from, Direction direction) {
        List<Point> path = new ArrayList<>();
        for (int i = 1; i <= Rules.SHOOT_RANGE; i++) {
            Point p = from.add(direction, i);
            if (!board.isWalkable(p)) {
                break;
            }
            path.add(p);
            if (robotAt(p).isPresent()) {
                break;
            }
        }
        return path;
    }

    /** Every robot paints its square. Returns the squares whose colour changed. */
    private List<Point> paintUnderRobots() {
        List<Point> changed = new ArrayList<>();
        for (Robot robot : robots) {
            Cell paint = Cell.ofPlayer(robot.getOwner());
            if (board.get(robot.getPosition()) != paint) {
                board.set(robot.getPosition(), paint);
                changed.add(robot.getPosition());
            }
        }
        return changed;
    }

    /** Robots standing on a bomb pick it up: it paints every square around it. */
    private List<Explosion> explodeBombs() {
        Map<Bomb, Robot> pickups = new LinkedHashMap<>();
        for (Bomb bomb : bombs) {
            robotAt(bomb.getPosition()).ifPresent(robot -> pickups.put(bomb, robot));
        }
        Map<Bomb, List<Point>> areas = new LinkedHashMap<>();
        PaintBatch batch = new PaintBatch();
        pickups.forEach((bomb, robot) -> {
            List<Point> area = blastArea(bomb.getPosition());
            area.forEach(p -> batch.claim(p, robot.getOwner()));
            areas.put(bomb, area);
        });
        Set<Point> changed = batch.applyTo(board);
        bombs.removeAll(pickups.keySet());
        List<Explosion> explosions = new ArrayList<>();
        pickups.forEach((bomb, robot) -> explosions.add(new Explosion(bomb.getId(), robot.getId(), robot.getOwner(),
                bomb.getPosition(), areas.get(bomb), paintedBy(areas.get(bomb), changed, robot.getOwner()))));
        return explosions;
    }

    private List<Point> blastArea(Point center) {
        return board.points().stream()
                .filter(p -> p.manhattan(center) <= Rules.BOMB_RADIUS && board.isWalkable(p))
                .sorted(Comparator.comparingInt(p -> p.manhattan(center)))
                .collect(Collectors.toList());
    }

    /**
     * Each player captures the areas of at most {@link Rules#MAX_CAPTURE_SIZE} squares, without
     * opponent robot, enclosed by their paint, walls and the board edges.
     */
    private List<Capture> capture() {
        AreaFinder finder = new AreaFinder(board);
        PaintBatch batch = new PaintBatch();
        List<Area> areas = new ArrayList<>();
        for (int player = 0; player < Rules.PLAYER_COUNT; player++) {
            List<Point> opponentRobots = robotsOf(Rules.opponent(player)).stream()
                    .map(Robot::getPosition).collect(Collectors.toList());
            for (List<Point> squares : finder.capturableAreas(player, opponentRobots)) {
                if (squares.size() > Rules.MAX_CAPTURE_SIZE) {
                    continue;
                }
                int capturer = player;
                squares.forEach(p -> batch.claim(p, capturer));
                areas.add(new Area(player, finder.waves(player, squares)));
            }
        }
        Set<Point> changed = batch.applyTo(board);
        List<Capture> captures = new ArrayList<>();
        for (Area area : areas) {
            List<List<Point>> captured = area.waves.stream()
                    .map(wave -> paintedBy(wave, changed, area.player))
                    .filter(wave -> !wave.isEmpty())
                    .collect(Collectors.toList());
            if (!captured.isEmpty()) {
                captures.add(new Capture(area.player, captured));
            }
        }
        return captures;
    }

    /** An area a player is about to capture, as waves of squares. */
    private record Area(int player, List<List<Point>> waves) {
    }

    private boolean shouldSpawnBombs(int turn) {
        return bombSpawning && turn % Rules.BOMB_INTERVAL == 0 && bombs.size() + 2 <= Rules.MAX_BOMBS;
    }

    /** A symmetric pair of bombs on random free squares (no wall, robot, bomb or portal). */
    private List<Bomb> spawnBombs() {
        List<Point> candidates = board.points().stream()
                .filter(p -> isFreeForBomb(p) && !mirror.apply(p).equals(p) && isFreeForBomb(mirror.apply(p)))
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            return List.of();
        }
        Point first = candidates.get(random.nextInt(candidates.size()));
        return List.of(addBomb(first), addBomb(mirror.apply(first)));
    }

    private boolean isFreeForBomb(Point p) {
        return board.isWalkable(p) && robotAt(p).isEmpty() && portalAt(p).isEmpty()
                && bombs.stream().noneMatch(b -> b.getPosition().equals(p));
    }

    private void updateTimers(List<Robot> stunned, List<ShotEvent> shots) {
        Set<Integer> shooters = shots.stream().map(ShotEvent::getRobotId).collect(Collectors.toSet());
        for (Robot robot : robots) {
            robot.setCooldown(shooters.contains(robot.getId()) ? Rules.SHOOT_COOLDOWN
                    : Math.max(0, robot.getCooldown() - 1));
            if (stunned.contains(robot)) {
                robot.setStun(robot.getStun() - 1);
            }
        }
        shots.stream().filter(ShotEvent::isStun)
                .forEach(shot -> getRobot(shot.getHitRobotId()).setStun(Rules.STUN_DURATION));
    }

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

    private static List<Integer> ids(List<Robot> robots) {
        return robots.stream().map(Robot::getId).collect(Collectors.toList());
    }
}
