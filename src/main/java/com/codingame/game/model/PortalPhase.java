package com.codingame.game.model;

import com.codingame.game.model.event.PortalJump;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step 3 of the turn: a robot that walked into a portal square is transported to the linked
 * portal, unless a robot stands there or another robot is transported to the same exit (then it
 * stays on the entrance). Arriving through a portal never triggers another jump. Rolling bombs
 * use portals in the bomb phase ({@link BombPhase}).
 */
final class PortalPhase {

    private final Map<Point, Portal> portalsByEntrance = new HashMap<>();

    PortalPhase(List<Portal> portals) {
        portals.forEach(portal -> portalsByEntrance.put(portal.getPosition(), portal));
    }

    /** @param walked robots that walked to another square this turn */
    List<PortalJump> play(Set<Robot> walked, List<Robot> robots) {
        Map<Robot, Portal> travellers = new LinkedHashMap<>();
        for (Robot robot : walked) {
            Portal portal = portalsByEntrance.get(robot.getPosition());
            if (portal != null) {
                travellers.put(robot, portal);
            }
        }
        Map<Point, Long> arrivals = travellers.values().stream()
                .collect(Collectors.groupingBy(Portal::getExit, Collectors.counting()));
        Set<Point> occupied = robots.stream().map(Robot::getPosition).collect(Collectors.toSet());
        List<PortalJump> jumps = new ArrayList<>();
        travellers.forEach((robot, portal) -> {
            Point exit = portal.getExit();
            if (arrivals.get(exit) == 1 && !occupied.contains(exit)) {
                jumps.add(new PortalJump(robot.getId(), portal.getPosition(), exit));
                robot.setPosition(exit);
            }
        });
        return jumps;
    }
}
