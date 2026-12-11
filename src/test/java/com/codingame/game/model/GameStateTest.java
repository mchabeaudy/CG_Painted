package com.codingame.game.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.action.Action;
import com.codingame.game.action.InvalidAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class GameStateTest {

    /**
     * Builds a state from an ascii map: '.' empty, 'x' wall, '1'/'2' painted, 'B' box, 'T' teleport
     * (linked two by two in reading order), 'a'..'d' robots of team 1, 'A'..'D' robots of team 2.
     */
    private static GameState state(String... rows) {
        Cell[][] cells = new Cell[rows.length][rows[0].length()];
        List<Robot> robots = new ArrayList<>();
        List<Box> boxes = new ArrayList<>();
        List<Teleport> teleports = new ArrayList<>();
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                char c = rows[y].charAt(x);
                Point p = Point.of(x, y);
                cells[y][x] = c == 'x' ? Cell.WALL : c == '1' ? Cell.TEAM1 : c == '2' ? Cell.TEAM2 : Cell.NEUTRAL;
                if (c == 'B') {
                    boxes.add(new Box(boxes.size() + 1, p));
                } else if (c == 'T') {
                    Teleport tp = new Teleport(p, teleports.size() / 2 + 1);
                    if (teleports.size() % 2 == 1) {
                        Teleport.link(teleports.get(teleports.size() - 1), tp);
                    }
                    teleports.add(tp);
                } else if (c >= 'a' && c <= 'd') {
                    robots.add(new Robot(c - 'a' + 1, 1, 0, robots.size() + 1, p, Direction.RIGHT));
                } else if (c >= 'A' && c <= 'D') {
                    robots.add(new Robot(c - 'A' + 5, 2, 1, robots.size() + 1, p, Direction.LEFT));
                }
            }
        }
        return new GameState(cells, robots, boxes, teleports);
    }

    private static Robot robot(GameState state, int id) {
        return state.getRobots().stream().filter(r -> r.getId() == id).findFirst().orElseThrow();
    }

    private static Outcome play(GameState state, int robotId, String instruction) throws InvalidAction {
        Robot robot = robot(state, robotId);
        robot.setAction(Action.fromInput(instruction));
        return state.resolve(robot);
    }

    @Test
    void moveToAFreeSquare() throws InvalidAction {
        GameState state = state("a..");
        Outcome outcome = play(state, 1, "MOVE RIGHT");
        assertEquals(Outcome.Type.MOVED, outcome.getType());
        assertEquals(Point.of(1, 0), robot(state, 1).getPosition());
    }

    @Test
    void moveIsBlockedByWallsEdgesRobotsAndBoxes() throws InvalidAction {
        GameState state = state("axB", "A..");
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "MOVE RIGHT").getType());
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "MOVE UP").getType());
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "MOVE DOWN").getType());
        assertEquals(Point.of(0, 0), robot(state, 1).getPosition());
        // the robot still turns towards the obstacle
        assertEquals(Direction.DOWN, robot(state, 1).getFacing());
    }

    @Test
    void moveToCoordinatesFollowsAShortestPath() throws InvalidAction {
        GameState state = state(
                "a.x..",
                ".xx..",
                ".....");
        play(state, 1, "MOVE 4 0");
        assertEquals(Point.of(0, 1), robot(state, 1).getPosition());
        // shortest path: 2 down, 4 right, 2 up
        for (int i = 0; i < 7; i++) {
            play(state, 1, "MOVE 4 0");
        }
        assertEquals(Point.of(4, 0), robot(state, 1).getPosition());
    }

    @Test
    void moveToCoordinatesExploresLeftRightUpDown() {
        GameState state = state(
                "...",
                ".a.",
                "...");
        // every direction is a shortest path to (0,0)... LEFT comes first
        assertEquals(Direction.LEFT, state.firstStepTowards(Point.of(1, 1), Point.of(0, 0)));
        assertEquals(Direction.RIGHT, state.firstStepTowards(Point.of(1, 1), Point.of(2, 2)));
    }

    @Test
    void moveToUnreachableOrOccupiedTargetDoesNothing() throws InvalidAction {
        GameState state = state("a.x.", "..xA");
        assertEquals(Outcome.Type.IDLE, play(state, 1, "MOVE 3 0").getType());
        assertEquals(Outcome.Type.IDLE, play(state, 1, "MOVE 3 1").getType());
        assertEquals(Outcome.Type.IDLE, play(state, 1, "MOVE 0 0").getType());
        assertEquals(Outcome.Type.IDLE, play(state, 1, "MOVE 50 50").getType());
        assertNull(state.firstStepTowards(Point.of(0, 0), Point.of(2, 0)));
    }

    @Test
    void pushMovesTheBoxAndTheRobot() throws InvalidAction {
        GameState state = state("aB..");
        Outcome outcome = play(state, 1, "PUSH RIGHT");
        assertEquals(Outcome.Type.PUSHED, outcome.getType());
        assertEquals(Point.of(1, 0), robot(state, 1).getPosition());
        assertEquals(Point.of(2, 0), state.getBoxes().get(0).getPosition());
    }

    @Test
    void pushNeedsRoomBehindTheBox() throws InvalidAction {
        GameState state = state("aBx", "aBB");
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "PUSH RIGHT").getType());
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "PUSH UP").getType());
        assertEquals(Point.of(1, 0), state.getBoxes().get(0).getPosition());
    }

    @Test
    void pullDragsTheBoxBehindTheRobot() throws InvalidAction {
        GameState state = state("Ba..");
        Outcome outcome = play(state, 1, "PULL RIGHT");
        assertEquals(Outcome.Type.PULLED, outcome.getType());
        assertEquals(Point.of(2, 0), robot(state, 1).getPosition());
        assertEquals(Point.of(1, 0), state.getBoxes().get(0).getPosition());
        // the robot faces the box it drags
        assertEquals(Direction.LEFT, robot(state, 1).getFacing());
    }

    @Test
    void pullNeedsABoxOnTheOppositeSideAndRoom() throws InvalidAction {
        GameState state = state("Bax", "...");
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "PULL RIGHT").getType());
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "PULL LEFT").getType());
        assertEquals(Point.of(0, 0), state.getBoxes().get(0).getPosition());
    }

    @Test
    void teleportToThePairedPortal() throws InvalidAction {
        GameState state = new GameState(new Cell[][]{{Cell.NEUTRAL, Cell.NEUTRAL, Cell.NEUTRAL}},
                new ArrayList<>(Arrays.asList(new Robot(1, 1, 0, 1, Point.of(0, 0), Direction.RIGHT))),
                new ArrayList<>(), new ArrayList<>(Arrays.asList(new Teleport(Point.of(0, 0), 1),
                        new Teleport(Point.of(2, 0), 1))));
        Teleport.link(state.getTeleports().get(0), state.getTeleports().get(1));
        assertEquals(Outcome.Type.TELEPORTED, play(state, 1, "TELEPORT").getType());
        assertEquals(Point.of(2, 0), robot(state, 1).getPosition());
        assertEquals(Outcome.Type.TELEPORTED, play(state, 1, "TELEPORT").getType());
        assertEquals(Point.of(0, 0), robot(state, 1).getPosition());
    }

    @Test
    void teleportFailsWhenNotOnAPortalOrExitObstructed() throws InvalidAction {
        GameState state = state("a..");
        assertEquals(Outcome.Type.BLOCKED, play(state, 1, "TELEPORT").getType());

        GameState obstructed = new GameState(new Cell[][]{{Cell.NEUTRAL, Cell.NEUTRAL, Cell.NEUTRAL}},
                new ArrayList<>(Arrays.asList(new Robot(1, 1, 0, 1, Point.of(0, 0), Direction.RIGHT))),
                new ArrayList<>(Arrays.asList(new Box(1, Point.of(2, 0)))),
                new ArrayList<>(Arrays.asList(new Teleport(Point.of(0, 0), 1), new Teleport(Point.of(2, 0), 1))));
        Teleport.link(obstructed.getTeleports().get(0), obstructed.getTeleports().get(1));
        assertEquals(Outcome.Type.BLOCKED, play(obstructed, 1, "TELEPORT").getType());
        assertEquals(Point.of(0, 0), robot(obstructed, 1).getPosition());
    }

    @Test
    void robotsPaintTheirSquareAndOverwriteTheOtherTeam() throws InvalidAction {
        GameState state = state("a2A.");
        assertEquals(2, state.paint().size());
        assertEquals(1, state.score(1));
        assertEquals(2, state.score(2));
        play(state, 1, "MOVE RIGHT");
        List<Point> changed = state.paint();
        assertEquals(Arrays.asList(Point.of(1, 0)), changed);
        assertEquals(2, state.score(1));
        assertEquals(1, state.score(2));
        assertTrue(state.paint().isEmpty());
    }

    @Test
    void inputLinesMatchTheProtocol() {
        GameState state = state("a1x", ".2B");
        assertEquals(".1x", state.rowString(0));
        assertEquals(".2.", state.rowString(1));
        assertEquals("1 0 0 0 1 1", robot(state, 1).toInputLine());
        assertEquals("2 1", state.getBoxes().get(0).toInputLine());
        assertEquals(5, state.paintableCount());
    }

    @Test
    void initiativeCyclesFromOneToRobotCount() {
        Robot robot = new Robot(1, 1, 0, 3, Point.of(0, 0), Direction.UP);
        robot.rotateInitiative(4);
        assertEquals(4, robot.getInitiative());
        robot.rotateInitiative(4);
        assertEquals(1, robot.getInitiative());
    }
}
