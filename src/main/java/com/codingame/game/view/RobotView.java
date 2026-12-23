package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Role;
import com.codingame.game.model.Rules;
import com.codingame.game.model.event.PortalJump;
import com.codingame.gameengine.module.entities.BlendableEntity.BlendMode;
import com.codingame.gameengine.module.entities.Curve;
import com.codingame.gameengine.module.entities.Entity;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Rectangle;
import com.codingame.gameengine.module.entities.RoundedRectangle;
import com.codingame.gameengine.module.entities.Sprite;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.entities.Text;
import java.util.ArrayList;
import java.util.List;

/**
 * Robot sprite on a base of its player's colour, its shadow, stun stars and label, role badge,
 * cooldown bars (attackers), id badge and message, grouped so they move together.
 *
 * <p>The role is readable at a glance: painters stand on a round disc and carry a round brush
 * badge, attackers stand on a spiked ring and carry a hexagonal fist badge (with their cooldown
 * bars under their feet).
 */
final class RobotView {

    /** Part of the frame a robot that starts walking takes to reach its cruising speed. */
    private static final double WALK_ACCELERATION = 0.3;
    /** Scale of a robot that has vanished into a portal or a swap link. */
    private static final double VANISH_SCALE = 0.05;
    /** A bump reaches the obstacle at this part of the move phase, the dizzy wobble ends at the second one. */
    private static final double BUMP_IMPACT = 0.45;
    private static final double BUMP_WOBBLE_END = 0.7;
    /** A lunge moves the sprite out, then back, within these delays after its start. */
    private static final double LUNGE_OUT = 0.05;
    private static final double LUNGE_BACK = 0.14;
    /** Hit reaction: durations after the impact, as fractions of the frame. */
    private static final double HIT_GLOW_DURATION = 0.25;
    private static final double HIT_TILT_TIME = 0.04;
    private static final double HIT_COUNTER_TILT_TIME = 0.1;
    private static final double HIT_RECOVER_TIME = 0.16;
    private static final double HIT_POP_DURATION = 0.2;
    /** Layers of the robot group (drawn by zIndex, then creation order). */
    private static final int LAYER_SHADOW = 0;
    private static final int LAYER_BASE = 1;
    private static final int LAYER_SPRITE = 2;
    private static final int LAYER_HIT_GLOW = 3;
    private static final int LAYER_STARS = 4;
    private static final int LAYER_ID_BADGE = 5;
    private static final int LAYER_STUN_LABEL = 6;
    private static final int LAYER_MESSAGE = 9;

    private final BoardContext ctx;
    private final GraphicEntityModule graphics;
    private final Grid grid;
    private final int tile;
    private final Effects effects;
    private final boolean bombsEnabled;
    private final Robot robot;
    private final Group group;
    private final Sprite sprite;
    private final Sprite stars;
    private final Sprite hitGlow;
    private final MessageBubble message;
    private final Group stunLabel;
    private final Text stunText;
    /** Dash, bomb and swap bars of an attacker (empty for painters). */
    private final List<Rectangle> cooldownFills = new ArrayList<>();
    private final int[] shownCooldownWidths = {-1, -1, -1};
    private final int cooldownWidth;
    private final Text bug;
    private Direction facing;
    /** Direction in which the robot walked at constant speed until the end of the last turn, if it did. */
    private Direction cruising;
    private Direction cruisingNext;
    private boolean starsShown;
    private double starRotation;
    private boolean tinted;
    private String shownStun = "";
    private String shownTooltip = "";
    private boolean removed;
    /** Frames since the crash (BUG text): 0 during the crash frame, -1 when there was no crash. */
    private int bugAge = -1;

    /**
     * @param bombsEnabled bombs and swaps exist in this league (the attacker has the three bars)
     * @param idShown the id of the robot is always visible (otherwise: in debug mode only)
     */
    RobotView(BoardContext ctx, Effects effects, Robot robot, boolean bombsEnabled, boolean idShown) {
        this.ctx = ctx;
        this.graphics = ctx.graphics();
        this.grid = ctx.grid();
        this.tile = ctx.tile();
        this.effects = effects;
        this.bombsEnabled = bombsEnabled;
        this.robot = robot;
        this.facing = robot.getFacing();
        sprite = graphics.createSprite()
                .setImage(spriteImage(facing))
                .setBaseWidth(tile * 112 / 100).setBaseHeight(tile * 112 / 100)
                .setAnchor(0.5).setTint(Palette.ROBOT[robot.getOwner()]);
        hitGlow = graphics.createSprite().setImage("glow.png")
                .setBaseWidth(tile * 2).setBaseHeight(tile * 2)
                .setAnchor(0.5).setAlpha(0).setBlendMode(BlendMode.ADD);
        stars = graphics.createSprite().setImage("stun.png")
                .setBaseWidth(tile * 6 / 5).setBaseHeight(tile * 6 / 5)
                .setAnchor(0.5).setY(-tile * 2 / 5).setAlpha(0);
        stunText = createStunText();
        stunLabel = createStunLabel(stunText);
        cooldownWidth = tile * 82 / 100;
        message = new MessageBubble(graphics, grid, Palette.PLAYER[robot.getOwner()]);
        Group idBadge = createIdBadge();
        Entity<?> shadow = createShadow().setZIndex(LAYER_SHADOW);
        Entity<?> base = createBase().setZIndex(LAYER_BASE);
        sprite.setZIndex(LAYER_SPRITE);
        hitGlow.setZIndex(LAYER_HIT_GLOW);
        stars.setZIndex(LAYER_STARS);
        idBadge.setZIndex(LAYER_ID_BADGE);
        stunLabel.setZIndex(LAYER_STUN_LABEL);
        message.group().setZIndex(LAYER_MESSAGE);
        group = graphics.createGroup(shadow, base, hitGlow, sprite, stars, idBadge, stunLabel, message.group())
                .setX(grid.centerX(robot.getPosition().getX()))
                .setY(grid.centerY(robot.getPosition().getY()))
                .setZIndex(ZOrder.ROBOT);
        if (!robot.isPainter()) {
            createCooldownBars(bombsEnabled).forEach(group::add);
        }
        ctx.add(group);
        bug = createBug();
        ctx.add(bug);

        if (!idShown) {
            ctx.toggles().displayOnToggleState(idBadge, Viewer.DEBUG_TOGGLE, true);
        }
        ctx.toggles().displayOnToggleState(message.group(), Viewer.MESSAGES_TOGGLE, true);
        refreshTooltip(false);
    }

    // ------------------------------------------------------------------ construction

    private Sprite createShadow() {
        int size = tile * 9 / 10;
        return graphics.createSprite().setImage("shadow.png")
                .setBaseWidth(size).setBaseHeight(size / 2)
                .setAnchor(0.5).setY(tile * 3 / 10).setAlpha(0.8);
    }

    /**
     * The base of the robot, in the colour of the player so that the two allies of a team are told
     * apart: a round disc for a painter, a spiked ring around a disc for an attacker.
     */
    private Group createBase() {
        int owner = robot.getOwner();
        int ringWidth = Math.max(4, tile / 12);
        // dark halo, then a white outline: robots stand out of the paint of their own colour
        Group base = graphics.createGroup(graphics.createSprite().setImage("glow.png")
                .setBaseWidth(tile * 215 / 100).setBaseHeight(tile * 215 / 100)
                .setAnchor(0.5).setTint(0x000000).setAlpha(0.85));
        if (!robot.isPainter()) {
            base.add(graphics.createSprite().setImage("spikes.png")
                    .setBaseWidth(tile * 142 / 100).setBaseHeight(tile * 142 / 100)
                    .setAnchor(0.5));
        }
        base.add(
                graphics.createCircle()
                        .setRadius(tile * 47 / 100)
                        .setFillColor(Palette.PLAYER_DARK[owner]).setAlpha(0.85)
                        .setLineColor(0xFFFFFF).setLineWidth(ringWidth + 8),
                graphics.createCircle()
                        .setRadius(tile * 47 / 100)
                        .setFillAlpha(0)
                        .setLineColor(Palette.PLAYER[owner]).setLineWidth(ringWidth));
        if (!robot.isPainter()) {
            base.add(graphics.createSprite().setImage("spikes.png")
                    .setBaseWidth(tile * 126 / 100).setBaseHeight(tile * 126 / 100)
                    .setAnchor(0.5).setTint(Palette.PLAYER[owner]));
        }
        return base;
    }

    /** The robot id in the top right corner. */
    private Group createIdBadge() {
        int radius = Math.max(9, tile / 5);
        return graphics.createGroup(
                graphics.createCircle()
                        .setRadius(radius)
                        .setFillColor(Palette.PLAYER_DARK[robot.getOwner()])
                        .setLineColor(0xFFFFFF).setLineWidth(2),
                graphics.createText(String.valueOf(robot.getId()))
                        .setFontFamily(Palette.FONT)
                        .setFontSize(radius * 3 / 2)
                        .setFontWeight(FontWeight.BOLD)
                        .setFillColor(0xFFFFFF)
                        .setAnchor(0.5))
                .setX(tile / 2 - radius / 2).setY(-tile / 2 + radius / 2);
    }

    private int stunLabelHeight() {
        return Math.max(22, tile * 34 / 100);
    }

    private int stunLabelWidth() {
        return tile * 11 / 10;
    }

    /** Centre of the label, on the lower edge of the robot (the label is a bit narrower than a square). */
    private int stunLabelY() {
        return tile * 3 / 10;
    }

    private Text createStunText() {
        return graphics.createText("STUN")
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(stunLabelHeight() * 60 / 100)
                .setFillColor(Palette.STAR_YELLOW)
                .setStrokeColor(0x000000).setStrokeThickness(3)
                .setAnchor(0.5)
                .setY(stunLabelY())
                .setMaxWidth(stunLabelWidth() - 8);
    }

    /** The "STUNNED xN" pill under the robot, hidden until the robot is hit. */
    private Group createStunLabel(Text text) {
        int height = stunLabelHeight();
        int width = stunLabelWidth();
        RoundedRectangle pill = graphics.createRoundedRectangle()
                .setWidth(width).setHeight(height).setRadius(height / 2)
                .setX(-width / 2).setY(stunLabelY() - height / 2)
                .setFillColor(0x12141C).setAlpha(1).setZIndex(0)
                .setLineColor(Palette.STAR_YELLOW).setLineWidth(2);
        text.setZIndex(1);
        return graphics.createGroup(pill, text).setAlpha(0);
    }

    private int cooldownBarHeight() {
        return Math.max(5, tile / 14);
    }

    private int cooldownBarY() {
        return tile * 47 / 100 - cooldownBarHeight() / 2;
    }

    /**
     * Three mini bars under the attacker (dash, bomb, swap; league 1 only has the dash), each in its
     * own colour: full and bright when the action is ready, filling up while it recharges.
     */
    private List<Entity<?>> createCooldownBars(boolean all) {
        List<Entity<?>> entities = new ArrayList<>();
        int count = all ? 3 : 1;
        int gap = Math.max(2, tile / 30);
        int width = (cooldownWidth - gap * (count - 1)) / count;
        for (int k = 0; k < count; k++) {
            int x = -cooldownWidth / 2 + k * (width + gap);
            entities.add(graphics.createRectangle()
                    .setX(x - 1).setY(cooldownBarY() - 1)
                    .setWidth(width + 2).setHeight(cooldownBarHeight() + 2)
                    .setFillColor(0x05070B).setAlpha(0.9).setLineWidth(0).setZIndex(7));
            Rectangle fill = graphics.createRectangle()
                    .setX(x).setY(cooldownBarY())
                    .setWidth(width).setHeight(cooldownBarHeight())
                    .setFillColor(Palette.COOLDOWN[k]).setLineWidth(0).setZIndex(8);
            cooldownFills.add(fill);
            entities.add(fill);
        }
        return entities;
    }

    /** The BUG text of a crash; it lives on the board, not in the robot group (the robot vanishes). */
    private Text createBug() {
        return graphics.createText("BUG")
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(Math.max(36, tile * 6 / 10))
                .setFillColor(Palette.BUG_RED)
                .setStrokeColor(0xFFFFFF)
                .setStrokeThickness(Math.max(5, tile / 10))
                .setAnchor(0.5)
                .setRotation(-0.15)
                .setAlpha(0)
                .setZIndex(ZOrder.TEXT);
    }

    // ------------------------------------------------------------------ animations

    /** Turns the robot at {@code time}. */
    void face(Direction direction, double time) {
        if (direction != facing) {
            facing = direction;
            if (time > 0) {
                commit(graphics, time - 0.01, sprite);
            }
            sprite.setImage(spriteImage(facing));
            commit(graphics, time, sprite);
        }
    }

    Direction facing() {
        return facing;
    }

    /**
     * Walks to the square. A robot that does nothing else this turn ({@code free}) walks until the
     * end of the frame: at constant speed when it already walked this way last turn, otherwise it
     * speeds up during {@link #WALK_ACCELERATION} of the frame, then goes on at constant speed. Another robot
     * walks during the move phase only, easing in and out.
     */
    void slideTo(Point from, Point to, Direction direction, boolean free) {
        if (!free) {
            group.setX(grid.centerX(to.getX()), Curve.EASE_IN_AND_OUT)
                    .setY(grid.centerY(to.getY()), Curve.EASE_IN_AND_OUT);
            commit(graphics, MOVE_END, group);
            return;
        }
        if (cruising != direction) {
            // constant speed afterwards is the speed reached at the end of the acceleration:
            // (1 - done) / (WALK_END - a) = 2 * done / a  with a = WALK_ACCELERATION
            double a = WALK_ACCELERATION;
            double done = a / (2 * (WALK_END - a) + a);
            group.setX(grid.centerX(from.getX()) + (int) Math.round(done * (grid.centerX(to.getX()) - grid.centerX(from.getX()))),
                    Curve.EASE_IN)
                    .setY(grid.centerY(from.getY()) + (int) Math.round(done * (grid.centerY(to.getY()) - grid.centerY(from.getY()))),
                            Curve.EASE_IN);
            commit(graphics, a, group);
        }
        group.setX(grid.centerX(to.getX()), Curve.LINEAR).setY(grid.centerY(to.getY()), Curve.LINEAR);
        commit(graphics, WALK_END, group);
        cruisingNext = direction;
    }

    /** A dash: a fast slide (accelerating hard, then braking) from {@code start} to {@code end}, the robot leans forward. */
    void dashTo(Point p, double start, double end) {
        commit(graphics, start, group);
        group.setX(grid.centerX(p.getX()), Curve.EASE_OUT)
                .setY(grid.centerY(p.getY()), Curve.EASE_OUT);
        commit(graphics, end, group);
    }

    /** A painter's dash over a wall: the robot grows while it is above the wall, then lands. */
    void jumpTo(Point p, double start, double end) {
        double mid = (start + end) / 2;
        dashTo(p, start, end);
        commit(graphics, start, sprite);
        sprite.setScale(1.5, Curve.EASE_OUT);
        commit(graphics, mid, sprite);
        sprite.setScale(1, Curve.EASE_IN);
        commit(graphics, end, sprite);
    }

    /**
     * A swap: the robot shrinks and spins into the link, reappears on the other square
     * ({@code to}) and pops back to its size.
     */
    void swapTo(Point to, double start, double end) {
        double mid = start + (end - start) * SWAP_VANISH_SHARE;
        commit(graphics, start, sprite);
        sprite.setScale(VANISH_SCALE, Curve.EASE_IN).setRotation(2 * Math.PI, Curve.EASE_IN);
        commit(graphics, mid - INSTANT, sprite);
        commit(graphics, mid, group);
        group.setX(grid.centerX(to.getX()), Curve.IMMEDIATE).setY(grid.centerY(to.getY()), Curve.IMMEDIATE);
        commit(graphics, mid + INSTANT, group);
        sprite.setRotation(0, Curve.IMMEDIATE);
        commit(graphics, mid, sprite);
        sprite.setScale(1, Curve.ELASTIC);
        commit(graphics, end, sprite);
    }

    /** The robot tries to move but bounces against the obstacle. */
    void bump(Point from, Direction direction) {
        int x = grid.centerX(from.getX());
        int y = grid.centerY(from.getY());
        group.setX(x + direction.getDx() * tile / 4, Curve.EASE_IN)
                .setY(y + direction.getDy() * tile / 4, Curve.EASE_IN);
        commit(graphics, MOVE_END * BUMP_IMPACT, group);
        group.setX(x, Curve.EASE_OUT).setY(y, Curve.EASE_OUT);
        commit(graphics, MOVE_END, group);
        // a little dizzy wobble
        commit(graphics, MOVE_END * BUMP_IMPACT, sprite);
        sprite.setRotation(direction.getDx() != 0 ? 0.2 : -0.2, Curve.EASE_OUT);
        commit(graphics, MOVE_END * BUMP_WOBBLE_END, sprite);
        sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
        commit(graphics, MOVE_END, sprite);
    }

    /** Turns towards {@code direction} and lunges (throwing a bomb or kicking one). */
    void kick(Direction direction, double time) {
        face(direction, time);
        lunge(direction, time);
    }

    /** The robot lunges towards {@code direction} (throwing or kicking a bomb) and comes back. */
    void lunge(Direction direction, double time) {
        commit(graphics, time, sprite);
        sprite.setX(direction.getDx() * tile * 16 / 100, Curve.EASE_OUT)
                .setY(direction.getDy() * tile * 16 / 100, Curve.EASE_OUT);
        commit(graphics, time + LUNGE_OUT, sprite);
        sprite.setX(0, Curve.EASE_IN_AND_OUT).setY(0, Curve.EASE_IN_AND_OUT);
        commit(graphics, time + LUNGE_BACK, sprite);
    }

    /** A painter robot squashes and stretches while it paints. */
    void paintPulse(double time) {
        commit(graphics, time, sprite);
        sprite.setScale(1.16, Curve.EASE_OUT);
        commit(graphics, time + 0.06, sprite);
        sprite.setScale(0.92, Curve.EASE_IN_AND_OUT);
        commit(graphics, time + 0.12, sprite);
        sprite.setScale(1, Curve.EASE_IN_AND_OUT);
        commit(graphics, time + 0.19, sprite);
    }

    /** Shrinks and spins into the entrance, then pops out of the exit portal. */
    void jump(PortalJump jump) {
        Point exit = jump.getExit();
        commit(graphics, PORTAL_IN, sprite);
        sprite.setScale(VANISH_SCALE, Curve.EASE_IN).setRotation(2 * Math.PI, Curve.EASE_IN);
        commit(graphics, PORTAL_OUT - 0.02, sprite);
        commit(graphics, PORTAL_OUT, group);
        group.setX(grid.centerX(exit.getX()), Curve.IMMEDIATE).setY(grid.centerY(exit.getY()), Curve.IMMEDIATE);
        commit(graphics, PORTAL_OUT + INSTANT, group);
        sprite.setRotation(0, Curve.IMMEDIATE);
        commit(graphics, PORTAL_OUT, sprite);
        sprite.setScale(1, Curve.ELASTIC);
        commit(graphics, PORTAL_END, sprite);
        int color = Palette.PLAYER_LIGHT[robot.getOwner()];
        Point in = jump.getEntrance();
        effects.ring(grid.center(in), color, PORTAL_IN + 0.08, PORTAL_OUT + 0.05, 1.6, 0.3);
        effects.ring(grid.center(exit), color, PORTAL_OUT, PORTAL_END + 0.1, 0.3, 1.8);
    }

    /**
     * The robot of a crashed player glitches, breaks into pixels (its paint stays) and a big
     * BUG pops up above it.
     */
    void disintegrate() {
        if (removed) {
            return;
        }
        removed = true;
        bugAge = 0;
        int x = group.getX();
        int y = group.getY();
        int shake = Math.max(3, tile / 14);
        commit(graphics, 0, group, sprite);
        sprite.setTint(Palette.BUG_RED, Curve.LINEAR);
        for (int k = 1; k <= 4; k++) {
            group.setX(x + (k % 2 == 0 ? -shake : shake), Curve.LINEAR).setAlpha(k % 2 == 0 ? 1 : 0.5, Curve.LINEAR);
            commit(graphics, DISINTEGRATE_TIME * k / 5, group, sprite);
        }
        group.setX(x, Curve.LINEAR).setAlpha(0, Curve.IMMEDIATE);
        commit(graphics, DISINTEGRATE_TIME, group);

        Grid.Pixel at = new Grid.Pixel(x, y);
        effects.debris(at, tile * 9 / 10, robot.getOwner(), 31 * robot.getId() + 7, DISINTEGRATE_TIME);
        effects.flash(at, 0xFFE3E8, DISINTEGRATE_TIME, 1.8, 0.16);
        effects.ring(at, Palette.BUG_RED, DISINTEGRATE_TIME, DISINTEGRATE_TIME + 0.25, 0.4, 2.2);

        commit(graphics, DISINTEGRATE_TIME, bug);
        bug.setX(x, Curve.IMMEDIATE).setY(Math.max(y - tile * 7 / 10, bug.getFontSize()), Curve.IMMEDIATE)
                .setScale(0.2, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
        commit(graphics, DISINTEGRATE_TIME + INSTANT, bug);
        bug.setScale(1.3, Curve.EASE_OUT);
        commit(graphics, DISINTEGRATE_TIME + 0.12, bug);
        bug.setScale(1, Curve.EASE_IN_AND_OUT).setRotation(-0.08, Curve.EASE_IN_AND_OUT);
        commit(graphics, DISINTEGRATE_TIME + 0.2, bug);
        ctx.tooltips().removeTooltipText(sprite);
    }

    /** Start of a frame: the BUG of the previous frame fades out. */
    void startUpdate() {
        if (bugAge == 1) {
            commit(graphics, 0.3, bug);
            bug.setAlpha(0, Curve.EASE_IN).setScale(1.4, Curve.EASE_IN);
            commit(graphics, 0.55, bug);
            bugAge = 2;
        }
    }

    void endUpdate() {
        // a robot cruises (keeps its speed) only if it walked all the frame, in the same direction
        cruising = cruisingNext;
        cruisingNext = null;
        if (bugAge == 0) {
            bugAge = 1;
        }
    }

    /**
     * Hit by an explosion or tackled: flash in the attacker's colour, wobble (pushed one step back
     * in {@code push} when tackled), stun stars and label.
     */
    void hit(int attackerPlayer, double time, Direction push) {
        hitGlow.setTint(Palette.PLAYER_LIGHT[attackerPlayer], Curve.NONE).setAlpha(1, Curve.NONE)
                .setScale(0.6, Curve.NONE);
        commit(graphics, Math.min(1, Math.max(time, INSTANT)), hitGlow);
        hitGlow.setAlpha(0, Curve.EASE_IN).setScale(1.2, Curve.EASE_OUT);
        commit(graphics, Math.min(1, time + HIT_GLOW_DURATION), hitGlow);
        commit(graphics, time, sprite);
        sprite.setRotation(0.4, Curve.EASE_OUT);
        if (push != null) {
            sprite.setX(push.getDx() * tile * 3 / 10, Curve.EASE_OUT).setY(push.getDy() * tile * 3 / 10, Curve.EASE_OUT);
        }
        commit(graphics, Math.min(1, time + HIT_TILT_TIME), sprite);
        sprite.setRotation(-0.3, Curve.EASE_IN_AND_OUT).setTint(Palette.STUN_TINT, Curve.LINEAR);
        commit(graphics, Math.min(1, time + HIT_COUNTER_TILT_TIME), sprite);
        sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
        if (push != null) {
            sprite.setX(0, Curve.EASE_IN_AND_OUT).setY(0, Curve.EASE_IN_AND_OUT);
        }
        commit(graphics, Math.min(1, time + HIT_RECOVER_TIME), sprite);
        tinted = true;
        if (!starsShown) {
            starsShown = true;
            stars.setAlpha(1, Curve.NONE).setScale(0, Curve.NONE);
            commit(graphics, Math.min(1, Math.max(time, INSTANT)), stars);
            stars.setScale(1, Curve.ELASTIC);
            commit(graphics, Math.min(1, time + HIT_POP_DURATION), stars);
        }
        // the label pops up
        shownStun = stunLabelText();
        stunText.setText(shownStun);
        stunLabel.setAlpha(1, Curve.NONE).setScale(0.3, Curve.NONE);
        commit(graphics, Math.min(1, Math.max(time, INSTANT)), stunLabel, stunText);
        stunLabel.setScale(1, Curve.ELASTIC);
        commit(graphics, Math.min(1, time + HIT_POP_DURATION), stunLabel);
    }

    private String stunLabelText() {
        return "STUN ×" + robot.getStun();
    }

    /** End of turn state: stun, cooldown, message and tooltip.
     *
     * @param stunnedAtStart the robot was stunned when the turn began, so its command was ignored */
    void refresh(boolean stunnedAtStart) {
        if (removed) {
            return;
        }
        if (robot.isStunned()) {
            // the stars keep spinning while the robot is stunned
            starRotation += Math.PI;
            stars.setRotation(starRotation, Curve.LINEAR);
            String text = stunLabelText();
            if (!text.equals(shownStun)) {
                shownStun = text;
                stunText.setText(text);
            }
            stunLabel.setAlpha(1);
        } else if (starsShown) {
            starsShown = false;
            commit(graphics, STUN_END, stars, sprite, stunLabel);
            stars.setAlpha(0, Curve.EASE_IN).setScale(0.3, Curve.EASE_IN);
            stunLabel.setAlpha(0, Curve.EASE_IN).setScale(0.5, Curve.EASE_IN);
            sprite.setTint(Palette.ROBOT[robot.getOwner()], Curve.LINEAR);
            tinted = false;
        } else if (tinted) {
            sprite.setTint(Palette.ROBOT[robot.getOwner()]);
            tinted = false;
        }
        if (!cooldownFills.isEmpty()) {
            refreshCooldown();
        }
        String text = stunnedAtStart ? null : robot.getAction().getMessage();
        message.show(text == null ? "" : text, robot.getPosition().getX(), robot.getPosition().getY());
        refreshTooltip(stunnedAtStart);
    }

    /** Each bar empties when its action is used and fills up until it is available again. */
    private void refreshCooldown() {
        int[] cooldowns = {robot.getDashCooldown(), robot.getBombCooldown(), robot.getSwapCooldown()};
        int[] durations = {Rules.DASH_COOLDOWN, Rules.BOMB_COOLDOWN, Rules.SWAP_COOLDOWN};
        double[] times = {DASH_END, BOMB_START + 0.12, SWAP_END};
        int count = cooldownFills.size();
        int gap = Math.max(2, tile / 30);
        int full = (cooldownWidth - gap * (count - 1)) / count;
        for (int k = 0; k < count; k++) {
            int width = full * (durations[k] - cooldowns[k]) / durations[k];
            if (width != shownCooldownWidths[k]) {
                shownCooldownWidths[k] = width;
                // one commit: the bar moves smoothly (saves replay size)
                cooldownFills.get(k).setWidth(width, Curve.EASE_OUT)
                        .setFillColor(cooldowns[k] == 0 ? Palette.COOLDOWN[k] : Palette.COOLDOWN_DIM[k], Curve.LINEAR);
                commit(graphics, Math.min(1, times[k]), cooldownFills.get(k));
            }
        }
    }

    /** Sprite of a role (white and grey art, tinted with the colour of the player) facing {@code direction}. */
    static String robotSprite(boolean painter, Direction direction) {
        return (painter ? "robot-painter-" : "robot-attacker-") + direction.getSpriteSuffix() + ".png";
    }

    private String spriteImage(Direction direction) {
        return robotSprite(robot.getRole() == Role.PAINTER, direction);
    }

    /** "(x, y)" of a square. */
    static String square(Point p) {
        return "(" + p.getX() + ", " + p.getY() + ")";
    }

    /**
     * Tooltip of the robot: id, owner and square, stun, role with its cooldowns (turns before the
     * action can be used again), last command. It is only sent again when it changes (the viewer keeps it).
     *
     * @param stunnedAtStart the robot was stunned when the turn began: its command was ignored
     */
    private void refreshTooltip(boolean stunnedAtStart) {
        StringBuilder text = new StringBuilder("Robot ").append(robot.getId())
                .append(" (player ").append(robot.getOwner()).append(") at ").append(square(robot.getPosition()));
        if (robot.isStunned()) {
            text.append("\nstunned: ").append(robot.getStun()).append(robot.getStun() > 1 ? " turns" : " turn");
        }
        text.append('\n').append(robot.getRole());
        if (robot.isPainter() && bombsEnabled) {
            text.append(", cooldowns: dash ").append(robot.getDashCooldown());
        } else if (!robot.isPainter()) {
            text.append(", cooldowns: dash ").append(robot.getDashCooldown());
            if (bombsEnabled) {
                text.append(", bomb ").append(robot.getBombCooldown()).append(", swap ").append(robot.getSwapCooldown());
            }
        }
        if (stunnedAtStart) {
            text.append("\ncommand ignored (stunned)");
        } else {
            text.append("\ncommand: ").append(robot.getAction().instruction());
            if (robot.isStunned()) {
                text.append(" (then knocked out)");
            }
        }
        String tooltip = text.toString();
        if (!tooltip.equals(shownTooltip)) {
            shownTooltip = tooltip;
            ctx.tooltips().setTooltipText(sprite, tooltip);
        }
    }
}
