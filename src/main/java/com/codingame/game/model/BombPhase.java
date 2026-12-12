package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.BombRelay;
import com.codingame.game.model.event.Explosion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step 5 of the turn: rolling bombs (league 2+). In this order:
 *
 * <ol>
 * <li><b>Trap.</b> A bomb whose square holds a robot of the other team (it walked or jumped onto
 * the bomb) explodes there. A bomb sharing its square with a robot of its owner's team (its
 * launcher or relayer) does not.</li>
 * <li><b>Rolling.</b> The bombs already on the board roll {@link Rules#BOMB_SPEED} squares, one
 * square per sub-step (see {@link #roll(int)}). A bomb entering the square of a robot of its
 * owner's team that obeys a BOMB command is <b>relayed</b>: it stops there for the rest of the
 * turn and takes the relayer's player, direction and fuse.</li>
 * <li><b>Launch.</b> Every BOMB command not used by a relay, from a robot whose cooldown is 0
 * and that was not hit by an explosion during this phase, creates a bomb on the robot's square.</li>
 * </ol>
 *
 * A launched or relayed bomb only starts rolling on the next turn, so players see it in their
 * input before it moves. A BOMB command is never both a launch and a relay.
 *
 * <p>Paint is not applied here: each explosion is returned as a {@link Blast} whose cone is
 * claimed with the other paint of the turn.
 */
final class BombPhase {

    /** Creates a bomb on the board with the next free id. */
    interface BombFactory {
        Bomb create(int owner, Point position, Direction direction, int fuse);
    }

    /** An explosion whose cone has not been painted yet. */
    record Blast(Bomb bomb, int player, int subStep, Point impact, Direction direction, Explosion.Cause cause,
            List<Point> cone, List<Integer> stunnedRobotIds) {

        Explosion toEvent(Set<Point> changed, Board board) {
            List<Point> painted = cone.stream()
                    .filter(p -> changed.contains(p) && board.get(p).isOwnedBy(player))
                    .collect(Collectors.toList());
            return new Explosion(bomb.getId(), player, subStep, impact, direction, cause, cone, painted,
                    stunnedRobotIds);
        }
    }

    /** Everything that happened to the bombs this turn. */
    record Outcome(List<BombLaunch> launches, List<BombMove> moves, List<BombRelay> relays, List<Blast> blasts) {

        Set<Integer> launcherIds() {
            return launches.stream().map(BombLaunch::getRobotId).collect(Collectors.toSet());
        }

        Set<Integer> hitRobotIds() {
            return blasts.stream().flatMap(b -> b.stunnedRobotIds().stream()).collect(Collectors.toSet());
        }
    }

    /** Sub-step of the explosions that happen before the bombs roll. */
    private static final int BEFORE_ROLLING = 0;

    private final Board board;
    private final List<Robot> robots;
    /** The bombs of the game state, changed in place. */
    private final List<Bomb> bombs;
    private final Orders orders;
    private final BombFactory factory;

    /** Bombs relayed this turn: they stay on the relayer's square until the next turn. */
    private final Set<Bomb> stopped = new LinkedHashSet<>();
    /** Robots whose BOMB command was used by a relay. */
    private final Set<Robot> relayers = new HashSet<>();
    private final List<BombLaunch> launches = new ArrayList<>();
    private final List<BombMove> moves = new ArrayList<>();
    private final List<BombRelay> relays = new ArrayList<>();
    private final List<Blast> blasts = new ArrayList<>();

    BombPhase(Board board, List<Robot> robots, List<Bomb> bombs, Orders orders, BombFactory factory) {
        this.board = board;
        this.robots = robots;
        this.bombs = bombs;
        this.orders = orders;
        this.factory = factory;
    }

    Outcome play() {
        explodeTrappedBombs();
        for (int subStep = 1; subStep <= Rules.BOMB_SPEED; subStep++) {
            roll(subStep);
        }
        launchBombs();
        return new Outcome(launches, moves, relays, blasts);
    }

    // ------------------------------------------------------------------ 1. trap

    /** A robot of the other team standing on a bomb (it arrived there this turn) sets it off. */
    private void explodeTrappedBombs() {
        for (Bomb bomb : List.copyOf(bombs)) {
            boolean enemyOnIt = robots.stream()
                    .anyMatch(r -> r.getPosition().equals(bomb.getPosition()) && r.getTeam() != bomb.getTeam());
            if (enemyOnIt) {
                explode(bomb, bomb.getPosition(), BEFORE_ROLLING, Explosion.Cause.ROBOT);
            }
        }
    }

    // ------------------------------------------------------------------ 2. rolling

    /**
     * Every bomb that is not stopped rolls one square, resolved in this order:
     *
     * <ol>
     * <li>a bomb whose next square is a wall or outside the board explodes on its current square;</li>
     * <li>two bombs crossing each other (each entering the other's square) both explode, each on its
     * current square;</li>
     * <li>a bomb entering the square of a bomb that stays there (exploding in place, or stopped by a
     * relay), or entering the same square as another bomb, explodes on that square; a stopped bomb
     * entered this way explodes too;</li>
     * <li>the other bombs roll one square (a lit fuse burns one square);</li>
     * <li>a bomb that entered a robot's square is relayed (see {@link #canRelay}) or explodes there;</li>
     * <li>a bomb whose fuse is spent explodes on its new square.</li>
     * </ol>
     */
    private void roll(int subStep) {
        List<Bomb> rolling = bombs.stream().filter(b -> !stopped.contains(b)).collect(Collectors.toList());
        Map<Bomb, Impact> impacts = new LinkedHashMap<>();
        findBombsExplodingInPlace(rolling, impacts);
        rolling.removeAll(impacts.keySet());
        findBombsEnteringATakenSquare(rolling, impacts);
        rolling.removeAll(impacts.keySet());

        for (Bomb bomb : rolling) {
            Point from = bomb.getPosition();
            bomb.roll();
            moves.add(new BombMove(bomb.getId(), subStep, from, bomb.getPosition()));
        }
        impacts.forEach((bomb, impact) -> {
            if (!impact.at().equals(bomb.getPosition())) {
                moves.add(new BombMove(bomb.getId(), subStep, bomb.getPosition(), impact.at()));
            }
            explode(bomb, impact.at(), subStep, impact.cause());
        });
        for (Bomb bomb : rolling) {
            Robot robot = robotAt(bomb.getPosition());
            if (robot != null && canRelay(robot, bomb)) {
                relay(bomb, robot, subStep);
            } else if (robot != null) {
                explode(bomb, bomb.getPosition(), subStep, Explosion.Cause.ROBOT);
            } else if (bomb.isFuseSpent()) {
                explode(bomb, bomb.getPosition(), subStep, Explosion.Cause.FUSE);
            }
        }
    }

    /** Where and why a bomb explodes during a sub-step. */
    private record Impact(Point at, Explosion.Cause cause) {
    }

    /** Rules 1 and 2: a wall ahead, or two bombs crossing each other. */
    private void findBombsExplodingInPlace(List<Bomb> rolling, Map<Bomb, Impact> impacts) {
        for (Bomb bomb : rolling) {
            if (!board.isWalkable(bomb.next())) {
                impacts.put(bomb, new Impact(bomb.getPosition(), Explosion.Cause.WALL));
            }
        }
        for (Bomb a : rolling) {
            for (Bomb b : rolling) {
                boolean crossing = a != b && a.next().equals(b.getPosition()) && b.next().equals(a.getPosition());
                if (crossing && !impacts.containsKey(a) && !impacts.containsKey(b)) {
                    impacts.put(a, new Impact(a.getPosition(), Explosion.Cause.BOMB));
                    impacts.put(b, new Impact(b.getPosition(), Explosion.Cause.BOMB));
                }
            }
        }
    }

    /**
     * Rule 3: entering the square of a bomb that stays there (exploding in place or stopped by a
     * relay), or the same square as another bomb. A stopped bomb entered this way explodes too.
     */
    private void findBombsEnteringATakenSquare(List<Bomb> rolling, Map<Bomb, Impact> impacts) {
        Map<Point, Bomb> staying = new LinkedHashMap<>();
        impacts.forEach((bomb, impact) -> staying.put(impact.at(), bomb));
        stopped.forEach(bomb -> staying.put(bomb.getPosition(), bomb));
        Map<Point, Long> entering = rolling.stream()
                .collect(Collectors.groupingBy(Bomb::next, Collectors.counting()));
        for (Bomb bomb : rolling) {
            Point next = bomb.next();
            if (staying.containsKey(next) || entering.get(next) > 1) {
                impacts.put(bomb, new Impact(next, Explosion.Cause.BOMB));
                Bomb hit = staying.get(next);
                if (hit != null && stopped.contains(hit)) {
                    impacts.putIfAbsent(hit, new Impact(next, Explosion.Cause.BOMB));
                }
            }
        }
    }

    /**
     * A robot relays a bomb entering its square when it belongs to the bomb owner's team (ally or
     * another robot of the owner), obeys a BOMB command and has not relayed another bomb this turn.
     * Its cooldown does not matter.
     */
    private boolean canRelay(Robot robot, Bomb bomb) {
        return robot.getTeam() == bomb.getTeam() && orders.obeys(robot, ActionType.BOMB)
                && !relayers.contains(robot);
    }

    /** The bomb stops on the relayer's square and takes its player, direction and fuse. */
    private void relay(Bomb bomb, Robot relayer, int subStep) {
        Action command = relayer.getAction();
        relays.add(new BombRelay(bomb.getId(), subStep, relayer.getId(), bomb.getPosition(), bomb.getOwner(),
                relayer.getOwner(), command.getDirection(), command.getFuse()));
        bomb.relay(relayer.getOwner(), command.getDirection(), command.getFuse());
        relayer.setFacing(command.getDirection());
        stopped.add(bomb);
        relayers.add(relayer);
    }

    // ------------------------------------------------------------------ 3. launch

    /**
     * BOMB commands not used by a relay launch a bomb when the robot's cooldown is over. A robot
     * hit by an explosion earlier in this phase is knocked out and launches nothing.
     */
    private void launchBombs() {
        Set<Integer> hitThisTurn = blasts.stream().flatMap(b -> b.stunnedRobotIds().stream())
                .collect(Collectors.toSet());
        for (Robot robot : orders.robotsOrdering(ActionType.BOMB)) {
            if (relayers.contains(robot) || robot.getCooldown() > 0 || hitThisTurn.contains(robot.getId())) {
                continue;
            }
            Action command = robot.getAction();
            Bomb bomb = factory.create(robot.getOwner(), robot.getPosition(), command.getDirection(),
                    command.getFuse());
            robot.setFacing(command.getDirection());
            launches.add(new BombLaunch(bomb.getId(), robot.getId(), robot.getOwner(), bomb.getPosition(),
                    bomb.getDirection(), bomb.getFuse()));
        }
    }

    // ------------------------------------------------------------------ explosions

    /** Removes the bomb; every robot on the impact square is hit. */
    private void explode(Bomb bomb, Point impact, int subStep, Explosion.Cause cause) {
        bombs.remove(bomb);
        stopped.remove(bomb);
        List<Integer> hit = robots.stream().filter(r -> r.getPosition().equals(impact))
                .map(Robot::getId).collect(Collectors.toList());
        blasts.add(new Blast(bomb, bomb.getOwner(), subStep, impact, bomb.getDirection(), cause,
                cone(board, impact, bomb.getDirection()), hit));
    }

    /**
     * T-shaped cone of an explosion, pointing back toward the thrower: for impact square p and
     * travel direction d, the squares p, p-d and the two squares beside p-d. Walls and squares
     * outside the board are skipped.
     */
    static List<Point> cone(Board board, Point impact, Direction direction) {
        Point back = impact.add(direction.opposite());
        List<Point> cone = new ArrayList<>(List.of(impact, back));
        for (Direction side : direction.perpendiculars()) {
            cone.add(back.add(side));
        }
        return cone.stream().filter(board::isWalkable).collect(Collectors.toList());
    }

    private Robot robotAt(Point p) {
        return robots.stream().filter(r -> r.getPosition().equals(p)).findFirst().orElse(null);
    }
}
