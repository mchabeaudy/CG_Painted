package com.codingame.game.model;

import com.codingame.game.action.Action;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Pure game model: board, robots, boxes and teleports, plus every rule of the game. It has no
 * dependency on the CodinGame engine so it can be unit tested.
 */
public class GameState {

    /** Neighbour exploration order of the MOVE x y path finding (kept for backward compatibility). */
    private static final Direction[] BFS_ORDER = {Direction.LEFT, Direction.RIGHT, Direction.UP, Direction.DOWN};

    private final int width;
    private final int height;
    private final Cell[][] cells;
    private final List<Robot> robots;
    private final List<Box> boxes;
    private final List<Teleport> teleports;

    public GameState(Cell[][] cells, List<Robot> robots, List<Box> boxes, List<Teleport> teleports) {
        this.height = cells.length;
        this.width = cells[0].length;
        this.cells = cells;
        this.robots = robots;
        this.boxes = boxes;
        this.teleports = teleports;
    }

    // ------------------------------------------------------------------ queries

    public boolean inBounds(Point p) {
        return p.getX() >= 0 && p.getY() >= 0 && p.getX() < width && p.getY() < height;
    }

    public Cell getCell(Point p) {
        return cells[p.getY()][p.getX()];
    }

    public boolean isWall(Point p) {
        return !inBounds(p) || getCell(p) == Cell.WALL;
    }

    /** A square is free when it is inside the board and contains no wall, robot or box. */
    public boolean isFree(Point p) {
        return !isWall(p) && !boxAt(p).isPresent() && !robotAt(p).isPresent();
    }

    public Optional<Box> boxAt(Point p) {
        return boxes.stream().filter(b -> b.getPosition().equals(p)).findFirst();
    }

    public Optional<Robot> robotAt(Point p) {
        return robots.stream().filter(r -> r.getPosition().equals(p)).findFirst();
    }

    public Optional<Teleport> teleportAt(Point p) {
        return teleports.stream().filter(t -> t.getPosition().equals(p)).findFirst();
    }

    public int score(int team) {
        int score = 0;
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                if (cell.getTeam() == team) {
                    score++;
                }
            }
        }
        return score;
    }

    public int paintableCount() {
        int count = 0;
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                if (cell.isPaintable()) {
                    count++;
                }
            }
        }
        return count;
    }

    /** One line of the board as sent to the players. */
    public String rowString(int y) {
        StringBuilder sb = new StringBuilder(width);
        for (Cell cell : cells[y]) {
            sb.append(cell.getDisplay());
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ rules

    /** Applies the robot's current action and reports what happened. */
    public Outcome resolve(Robot robot) {
        Action action = robot.getAction();
        switch (action.getType()) {
            case MOVE:
                return resolveMove(robot, action);
            case PUSH:
                return resolvePush(robot, action.getDirection());
            case PULL:
                return resolvePull(robot, action.getDirection());
            case TELEPORT:
                return resolveTeleport(robot);
            case WAIT:
            default:
                return Outcome.idle(robot);
        }
    }

    private Outcome resolveMove(Robot robot, Action action) {
        Direction direction = action.getDirection();
        if (direction == null) {
            direction = firstStepTowards(robot.getPosition(), action.getTarget());
            if (direction == null) {
                return Outcome.idle(robot);
            }
        }
        robot.setFacing(direction);
        Point from = robot.getPosition();
        Point next = from.add(direction);
        if (!isFree(next)) {
            return Outcome.blocked(robot, direction, describeObstacle(next));
        }
        robot.setPosition(next);
        return Outcome.moved(robot, from, direction);
    }

    private Outcome resolvePush(Robot robot, Direction direction) {
        robot.setFacing(direction);
        Point from = robot.getPosition();
        Point boxPoint = from.add(direction);
        Optional<Box> box = boxAt(boxPoint);
        if (!box.isPresent()) {
            return Outcome.blocked(robot, direction, "no box to push");
        }
        Point behind = boxPoint.add(direction);
        if (!isFree(behind)) {
            return Outcome.blocked(robot, direction, "box is stuck: " + describeObstacle(behind));
        }
        box.get().setPosition(behind);
        robot.setPosition(boxPoint);
        return Outcome.pushed(robot, from, direction, box.get(), boxPoint);
    }

    private Outcome resolvePull(Robot robot, Direction direction) {
        // the robot faces the box it is dragging
        robot.setFacing(direction.opposite());
        Point from = robot.getPosition();
        Point boxPoint = from.add(direction.opposite());
        Optional<Box> box = boxAt(boxPoint);
        if (!box.isPresent()) {
            return Outcome.blocked(robot, direction, "no box to pull");
        }
        Point destination = from.add(direction);
        if (!isFree(destination)) {
            return Outcome.blocked(robot, direction, describeObstacle(destination));
        }
        robot.setPosition(destination);
        box.get().setPosition(from);
        return Outcome.pulled(robot, from, direction, box.get(), boxPoint);
    }

    private Outcome resolveTeleport(Robot robot) {
        Optional<Teleport> teleport = teleportAt(robot.getPosition());
        if (!teleport.isPresent()) {
            return Outcome.blocked(robot, null, "not on a teleport");
        }
        Point exit = teleport.get().getPaired().getPosition();
        if (!isFree(exit)) {
            return Outcome.blocked(robot, null, "teleport exit is obstructed");
        }
        Point from = robot.getPosition();
        robot.setPosition(exit);
        return Outcome.teleported(robot, from);
    }

    private String describeObstacle(Point p) {
        if (!inBounds(p)) {
            return "edge of the board";
        }
        if (getCell(p) == Cell.WALL) {
            return "wall";
        }
        if (boxAt(p).isPresent()) {
            return "box";
        }
        return robotAt(p).map(r -> "robot " + r.getId()).orElse("obstacle");
    }

    /**
     * Breadth first search through free squares. Returns the direction of the first step of a
     * shortest path, or null when the target is the start, is not free or cannot be reached.
     */
    public Direction firstStepTowards(Point start, Point target) {
        if (target == null || start.equals(target) || !isFree(target)) {
            return null;
        }
        Direction[][] firstStep = new Direction[height][width];
        boolean[][] visited = new boolean[height][width];
        visited[start.getY()][start.getX()] = true;
        Deque<Point> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            Point current = queue.poll();
            for (Direction d : BFS_ORDER) {
                Point next = current.add(d);
                if (!inBounds(next) || visited[next.getY()][next.getX()] || !isFree(next)) {
                    continue;
                }
                visited[next.getY()][next.getX()] = true;
                Direction first = current.equals(start) ? d : firstStep[current.getY()][current.getX()];
                if (next.equals(target)) {
                    return first;
                }
                firstStep[next.getY()][next.getX()] = first;
                queue.add(next);
            }
        }
        return null;
    }

    /**
     * Every robot paints the square it stands on. Returns the squares whose colour changed.
     */
    public List<Point> paint() {
        List<Point> changed = new ArrayList<>();
        for (Robot robot : robots) {
            Point p = robot.getPosition();
            Cell newCell = Cell.ofTeam(robot.getTeam());
            if (cells[p.getY()][p.getX()] != newCell) {
                cells[p.getY()][p.getX()] = newCell;
                changed.add(p);
            }
        }
        return changed;
    }

    // ------------------------------------------------------------------ accessors

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public List<Robot> getRobots() {
        return Collections.unmodifiableList(robots);
    }

    public List<Box> getBoxes() {
        return Collections.unmodifiableList(boxes);
    }

    public List<Teleport> getTeleports() {
        return Collections.unmodifiableList(teleports);
    }
}
