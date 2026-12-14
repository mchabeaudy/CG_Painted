package com.codingame.game.model;

import com.codingame.game.action.Action;
import com.codingame.game.action.ActionType;
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.Explosion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step 6 of the turn: the bombs (league 2+). In this order:
 *
 * <ol>
 * <li><b>Trap.</b> A bomb whose square holds a robot of the other team (it walked, jumped, dashed
 * or swapped onto the bomb) explodes there. A bomb sharing its square with a robot of its owner's
 * team (its launcher, or a teammate) does not.</li>
 * <li><b>Rolling.</b> The bombs already on the board roll {@link Rules#BOMB_SPEED} squares, one
 * square per sub-step (see {@link #roll(int)}).</li>
 * <li><b>Launch.</b> Every BOMB command from a robot whose bomb cooldown is 0 and that was not
 * knocked out this turn (tackled by a dash, or hit by an explosion during this phase) creates a
 * bomb on the robot's square.</li>
 * </ol>
 *
 * A launched bomb only starts rolling on the next turn, so players see it in their input before it
 * moves.
 *
 * <p>Paint is not applied here: each explosion is returned as a {@link Blast} whose cone is
 * claimed with the other paint of the turn.
 *
 * <p>Unlike the other phases, a BombPhase holds the state of a single turn (robots per square,
 * robots hit so far), so a new one is built every turn.
 */
final class BombPhase {

    /** Creates a bomb on the board with the next free id. */
    interface BombFactory {
        Bomb create(int owner, Point position, Direction direction, int fuse);
    }

    /** An explosion whose cone has not been painted yet. */
    record Blast(Bomb bomb, int subStep, Point impact, Direction direction, Explosion.Cause cause,
            List<Point> cone, List<Integer> stunnedRobotIds) {

        /** Player whose colour the cone spreads (the bomb owner when it exploded). */
        int player() {
            return bomb.getOwner();
        }

        Explosion toEvent(Set<Point> changed, Board board) {
            List<Point> painted = cone.stream()
                    .filter(p -> changed.contains(p) && board.get(p).isOwnedBy(player()))
                    .collect(Collectors.toList());
            return new Explosion(bomb.getId(), player(), subStep, impact, direction, cause, cone, painted,
                    stunnedRobotIds);
        }
    }

    /** Everything that happened to the bombs this turn. */
    record Outcome(List<BombLaunch> launches, List<BombMove> moves, List<Blast> blasts, Set<Integer> hitRobotIds) {

        Set<Integer> launcherIds() {
            return launches.stream().map(BombLaunch::getRobotId).collect(Collectors.toSet());
        }
    }

    /** Sub-step of the explosions that happen before the bombs roll. */
    private static final int BEFORE_ROLLING = 0;

    private final Board board;
    /** The bombs of the game state, changed in place. */
    private final List<Bomb> bombs;
    private final Map<Point, Point> portalExits = new HashMap<>();
    private final Orders orders;
    private final BombFactory factory;
    /** Robots tackled earlier this turn: they launch nothing. */
    private final Set<Integer> tackledIds;
    /** Robots on each square (robots do not move during this phase), by increasing id. */
    private final Map<Point, List<Robot>> robotsAt = new HashMap<>();

    private final List<BombLaunch> launches = new ArrayList<>();
    private final List<BombMove> moves = new ArrayList<>();
    private final List<Blast> blasts = new ArrayList<>();
    /** Ids of the robots hit by an explosion so far this turn. */
    private final Set<Integer> hitRobotIds = new LinkedHashSet<>();

    /** @param tackledIds robots tackled by a dash earlier this turn (knocked out: they launch nothing) */
    BombPhase(Board board, List<Portal> portals, List<Robot> robots, List<Bomb> bombs, Orders orders, BombFactory factory,
            Set<Integer> tackledIds) {
        this.board = board;
        portals.forEach(p -> portalExits.put(p.getPosition(), p.getExit()));
        this.bombs = bombs;
        this.orders = orders;
        this.factory = factory;
        this.tackledIds = tackledIds;
        robots.forEach(r -> robotsAt.computeIfAbsent(r.getPosition(), p -> new ArrayList<>()).add(r));
    }

    Outcome play() {
        explodeTrappedBombs();
        for (int subStep = 1; subStep <= Rules.BOMB_SPEED; subStep++) {
            roll(subStep);
        }
        launchBombs();
        return new Outcome(launches, moves, blasts, hitRobotIds);
    }

    // ------------------------------------------------------------------ 1. trap

    /** A robot of the other team standing on a bomb (it arrived there this turn) sets it off. */
    private void explodeTrappedBombs() {
        for (Bomb bomb : List.copyOf(bombs)) {
            boolean enemyOnIt = robotsAt(bomb.getPosition()).stream().anyMatch(r -> r.getTeam() != bomb.getTeam());
            if (enemyOnIt) {
                explode(bomb, bomb.getPosition(), BEFORE_ROLLING, Explosion.Cause.ROBOT);
            }
        }
    }

    // ------------------------------------------------------------------ 2. rolling

    /**
     * Every bomb rolls one square, resolved in this order:
     *
     * <ol>
     * <li>a bomb whose next square is a wall or outside the board explodes on its current square;</li>
     * <li>two bombs crossing each other (each entering the other's square) both explode, each on its
     * current square;</li>
     * <li>a bomb entering the square of a bomb exploding in place, or the same square as another
     * bomb, explodes on that square;</li>
     * <li>the other bombs roll one square (a lit fuse burns one square); a bomb entering a portal
     * square is moved at once to the linked portal square, keeping its direction (still one square);</li>
     * <li>a bomb that entered a robot's square explodes there (whoever the robot belongs to);</li>
     * <li>a bomb whose fuse is spent explodes on its new square.</li>
     * </ol>
     */
    private void roll(int subStep) {
        List<Bomb> rolling = new ArrayList<>(bombs);
        Map<Bomb, BombRoll.Impact> impacts = BombRoll.collisions(board, portalExits, rolling);
        rolling.removeAll(impacts.keySet());

        for (Bomb bomb : rolling) {
            Point from = bomb.getPosition();
            Point entry = bomb.next();
            Point exit = BombRoll.destination(portalExits, bomb);
            bomb.roll(exit);
            moves.add(exit.equals(entry) ? new BombMove(bomb.getId(), subStep, from, exit)
                    : new BombMove(bomb.getId(), subStep, from, entry, exit));
        }
        impacts.forEach((bomb, impact) -> {
            if (!impact.at().equals(bomb.getPosition())) {
                Point entry = bomb.next();
                moves.add(entry.equals(impact.at()) ? new BombMove(bomb.getId(), subStep, bomb.getPosition(), impact.at())
                        : new BombMove(bomb.getId(), subStep, bomb.getPosition(), entry, impact.at()));
            }
            explode(bomb, impact.at(), subStep, impact.cause());
        });
        for (Bomb bomb : rolling) {
            if (!robotsAt(bomb.getPosition()).isEmpty()) {
                explode(bomb, bomb.getPosition(), subStep, Explosion.Cause.ROBOT);
            } else if (bomb.isFuseSpent()) {
                explode(bomb, bomb.getPosition(), subStep, Explosion.Cause.FUSE);
            }
        }
    }

    // ------------------------------------------------------------------ 3. launch

    /**
     * BOMB commands launch a bomb when the robot's bomb cooldown is over. A robot tackled this turn,
     * or hit by an explosion earlier in this phase, is knocked out and launches nothing.
     */
    private void launchBombs() {
        for (Robot robot : orders.robotsOrdering(ActionType.BOMB)) {
            if (robot.getBombCooldown() > 0 || hitRobotIds.contains(robot.getId())
                    || tackledIds.contains(robot.getId())) {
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
        List<Integer> hit = robotsAt(impact).stream().map(Robot::getId).collect(Collectors.toList());
        hitRobotIds.addAll(hit);
        blasts.add(new Blast(bomb, subStep, impact, bomb.getDirection(), cause,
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

    private List<Robot> robotsAt(Point p) {
        return robotsAt.getOrDefault(p, List.of());
    }
}
