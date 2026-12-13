package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.model.Direction;
import com.codingame.game.model.Point;
import com.codingame.game.model.Robot;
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
import com.codingame.gameengine.module.entities.TextBasedEntity.TextAlign;

/**
 * Robot sprite on a disc of its player's colour, its shadow, stun stars and label, bomb
 * cooldown bar, id badge and message, grouped so they move together.
 */
final class RobotView {

    private static final String[] ROBOT_SPRITES = {"robot-01", "robot-08", "robot-01", "robot-08"};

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
    private final Text message;
    private final Group stunLabel;
    private final Text stunText;
    private final Rectangle cooldownFill;
    private final int cooldownWidth;
    private final Text bug;
    private Direction facing;
    private boolean starsShown;
    private double starRotation;
    private boolean tinted;
    private String shownMessage = "";
    private String shownStun = "";
    private int shownCooldownWidth = -1;
    private boolean messageBelow;
    private boolean removed;
    /** Frames since the crash (BUG text): 0 during the crash frame, -1 when there was no crash. */
    private int bugAge = -1;

    RobotView(BoardContext ctx, Effects effects, Robot robot, boolean bombsEnabled) {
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
                .setBaseWidth(tile * 9 / 10).setBaseHeight(tile * 9 / 10)
                .setAnchor(0.5);
        hitGlow = graphics.createSprite().setImage("glow.png")
                .setBaseWidth(tile * 2).setBaseHeight(tile * 2)
                .setAnchor(0.5).setAlpha(0).setBlendMode(BlendMode.ADD);
        stars = graphics.createSprite().setImage("stun.png")
                .setBaseWidth(tile * 6 / 5).setBaseHeight(tile * 6 / 5)
                .setAnchor(0.5).setY(-tile * 2 / 5).setAlpha(0);
        stunText = createStunText();
        stunLabel = createStunLabel(stunText);
        cooldownWidth = tile * 7 / 10;
        cooldownFill = createCooldownFill();
        message = createMessage();
        Group badge = createIdBadge();
        // children are drawn by zIndex, then creation order: layer them explicitly
        Entity<?> shadow = createShadow().setZIndex(0);
        Entity<?> disc = createDisc().setZIndex(1);
        sprite.setZIndex(2);
        hitGlow.setZIndex(3);
        stars.setZIndex(4);
        badge.setZIndex(5);
        stunLabel.setZIndex(6);
        Entity<?> track = createCooldownTrack().setZIndex(7);
        cooldownFill.setZIndex(8);
        message.setZIndex(9);
        group = graphics.createGroup(shadow, disc, hitGlow, sprite, stars, badge, stunLabel,
                track, cooldownFill, message)
                .setX(grid.centerX(robot.getPosition().getX()))
                .setY(grid.centerY(robot.getPosition().getY()))
                .setZIndex(ZOrder.ROBOT);
        ctx.add(group);
        bug = createBug();
        ctx.add(bug);

        ctx.toggles().displayOnToggleState(badge, Viewer.DEBUG_TOGGLE, true);
        ctx.toggles().displayOnToggleState(message, Viewer.MESSAGES_TOGGLE, true);
        refreshTooltip(false);
    }

    // ------------------------------------------------------------------ construction

    private Sprite createShadow() {
        int size = tile * 9 / 10;
        return graphics.createSprite().setImage("shadow.png")
                .setBaseWidth(size).setBaseHeight(size / 2)
                .setAnchor(0.5).setY(tile * 3 / 10).setAlpha(0.8);
    }

    /** A disc in the colour of the player, so that the two allies of a team are told apart. */
    private Group createDisc() {
        int owner = robot.getOwner();
        int ringWidth = Math.max(4, tile / 12);
        return graphics.createGroup(
                graphics.createCircle()
                        .setRadius(tile * 47 / 100)
                        .setFillColor(Palette.PLAYER[owner]).setAlpha(0.4)
                        .setLineColor(0xFFFFFF).setLineWidth(ringWidth + 4),
                graphics.createCircle()
                        .setRadius(tile * 47 / 100)
                        .setFillAlpha(0)
                        .setLineColor(Palette.PLAYER[owner]).setLineWidth(ringWidth));
    }

    /** The robot id in the top right corner (debug mode only). */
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
        return tile * 8 / 5;
    }

    private Text createStunText() {
        return graphics.createText("STUNNED")
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(stunLabelHeight() * 60 / 100)
                .setFillColor(Palette.STAR_YELLOW)
                .setStrokeColor(0x000000).setStrokeThickness(3)
                .setAnchor(0.5)
                .setY(tile * 13 / 50)
                .setMaxWidth(stunLabelWidth() - 8);
    }

    /** The "STUNNED xN" pill under the robot, hidden until the robot is hit. */
    private Group createStunLabel(Text text) {
        int height = stunLabelHeight();
        int width = stunLabelWidth();
        RoundedRectangle pill = graphics.createRoundedRectangle()
                .setWidth(width).setHeight(height).setRadius(height / 2)
                .setX(-width / 2).setY(tile * 13 / 50 - height / 2)
                .setFillColor(0x12141C).setAlpha(1).setZIndex(0)
                .setLineColor(Palette.STAR_YELLOW).setLineWidth(2);
        text.setZIndex(1);
        return graphics.createGroup(pill, text).setAlpha(0);
    }

    private int cooldownBarHeight() {
        return Math.max(5, tile / 14);
    }

    private int cooldownBarY() {
        return tile * 46 / 100 - cooldownBarHeight() / 2;
    }

    private Rectangle createCooldownTrack() {
        return graphics.createRectangle()
                .setX(-cooldownWidth / 2 - 1).setY(cooldownBarY() - 1)
                .setWidth(cooldownWidth + 2).setHeight(cooldownBarHeight() + 2)
                .setFillColor(0x05070B).setAlpha(bombsEnabled ? 0.85 : 0).setLineWidth(0);
    }

    private Rectangle createCooldownFill() {
        return graphics.createRectangle()
                .setX(-cooldownWidth / 2).setY(cooldownBarY())
                .setWidth(cooldownWidth).setHeight(cooldownBarHeight())
                .setFillColor(Palette.READY).setAlpha(bombsEnabled ? 1 : 0).setLineWidth(0);
    }

    /** The message of the player, above the robot. */
    private Text createMessage() {
        return graphics.createText("")
                .setFontFamily(Palette.FONT)
                .setFontSize(Math.max(16, Math.min(26, tile * 2 / 5)))
                .setFontWeight(FontWeight.BOLD)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(4)
                .setTextAlign(TextAlign.CENTER)
                .setAnchorX(0.5).setAnchorY(1)
                .setY(-tile / 2)
                .setMaxWidth(tile * 5);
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
                graphics.commitEntityState(time - 0.01, sprite);
            }
            sprite.setImage(spriteImage(facing));
            graphics.commitEntityState(time, sprite);
        }
    }

    void slideTo(Point p) {
        slideTo(p, MOVE_END);
    }

    /** Slides to the square, arriving at {@code time} (walk, dash, swap). */
    void slideTo(Point p, double time) {
        group.setX(grid.centerX(p.getX()), Curve.EASE_IN_AND_OUT)
                .setY(grid.centerY(p.getY()), Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(time, group);
    }

    /** The robot tries to move but bounces against the obstacle. */
    void bump(Point from, Direction direction) {
        int x = grid.centerX(from.getX());
        int y = grid.centerY(from.getY());
        group.setX(x + direction.getDx() * tile / 4, Curve.EASE_IN)
                .setY(y + direction.getDy() * tile / 4, Curve.EASE_IN);
        graphics.commitEntityState(MOVE_END * 0.45, group);
        group.setX(x, Curve.EASE_OUT).setY(y, Curve.EASE_OUT);
        graphics.commitEntityState(MOVE_END, group);
        // a little dizzy wobble
        graphics.commitEntityState(MOVE_END * 0.45, sprite);
        sprite.setRotation(direction.getDx() != 0 ? 0.2 : -0.2, Curve.EASE_OUT);
        graphics.commitEntityState(MOVE_END * 0.7, sprite);
        sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(MOVE_END, sprite);
    }

    /** Turns towards {@code direction} and lunges (throwing a bomb or kicking one). */
    void kick(Direction direction, double time) {
        face(direction, time);
        lunge(direction, time);
    }

    /** The robot lunges towards {@code direction} (throwing or kicking a bomb) and comes back. */
    void lunge(Direction direction, double time) {
        graphics.commitEntityState(time, sprite);
        sprite.setX(direction.getDx() * tile * 16 / 100, Curve.EASE_OUT)
                .setY(direction.getDy() * tile * 16 / 100, Curve.EASE_OUT);
        graphics.commitEntityState(time + 0.05, sprite);
        sprite.setX(0, Curve.EASE_IN_AND_OUT).setY(0, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(time + 0.14, sprite);
    }

    /** A painter robot squashes and stretches while it paints. */
    void paintPulse(double time) {
        graphics.commitEntityState(time, sprite);
        sprite.setScale(1.16, Curve.EASE_OUT);
        graphics.commitEntityState(time + 0.06, sprite);
        sprite.setScale(0.92, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(time + 0.12, sprite);
        sprite.setScale(1, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(time + 0.19, sprite);
    }

    /** Shrinks and spins into the entrance, then pops out of the exit portal. */
    void jump(PortalJump jump) {
        Point exit = jump.getExit();
        graphics.commitEntityState(PORTAL_IN, sprite);
        sprite.setScale(0.05, Curve.EASE_IN).setRotation(2 * Math.PI, Curve.EASE_IN);
        graphics.commitEntityState(PORTAL_OUT - 0.02, sprite);
        graphics.commitEntityState(PORTAL_OUT, group);
        group.setX(grid.centerX(exit.getX()), Curve.IMMEDIATE).setY(grid.centerY(exit.getY()), Curve.IMMEDIATE);
        graphics.commitEntityState(PORTAL_OUT + INSTANT, group);
        sprite.setRotation(0, Curve.IMMEDIATE);
        graphics.commitEntityState(PORTAL_OUT, sprite);
        sprite.setScale(1, Curve.ELASTIC);
        graphics.commitEntityState(PORTAL_END, sprite);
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
        graphics.commitEntityState(0, group, sprite);
        sprite.setTint(Palette.BUG_RED, Curve.LINEAR);
        for (int k = 1; k <= 4; k++) {
            group.setX(x + (k % 2 == 0 ? -shake : shake), Curve.LINEAR).setAlpha(k % 2 == 0 ? 1 : 0.5, Curve.LINEAR);
            graphics.commitEntityState(DISINTEGRATE_TIME * k / 5, group, sprite);
        }
        group.setX(x, Curve.LINEAR).setAlpha(0, Curve.IMMEDIATE);
        graphics.commitEntityState(DISINTEGRATE_TIME, group);

        Grid.Pixel at = new Grid.Pixel(x, y);
        effects.debris(at, tile * 9 / 10, robot.getOwner(), 31 * robot.getId() + 7, DISINTEGRATE_TIME);
        effects.flash(at, 0xFFE3E8, DISINTEGRATE_TIME, 1.8, 0.16);
        effects.ring(at, Palette.BUG_RED, DISINTEGRATE_TIME, DISINTEGRATE_TIME + 0.25, 0.4, 2.2);

        graphics.commitEntityState(DISINTEGRATE_TIME, bug);
        bug.setX(x, Curve.IMMEDIATE).setY(Math.max(y - tile * 7 / 10, bug.getFontSize()), Curve.IMMEDIATE)
                .setScale(0.2, Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE);
        graphics.commitEntityState(DISINTEGRATE_TIME + INSTANT, bug);
        bug.setScale(1.3, Curve.EASE_OUT);
        graphics.commitEntityState(DISINTEGRATE_TIME + 0.12, bug);
        bug.setScale(1, Curve.EASE_IN_AND_OUT).setRotation(-0.08, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(DISINTEGRATE_TIME + 0.2, bug);
        ctx.tooltips().removeTooltipText(sprite);
    }

    /** Start of a frame: the BUG of the previous frame fades out. */
    void startUpdate() {
        if (bugAge == 1) {
            graphics.commitEntityState(0.3, bug);
            bug.setAlpha(0, Curve.EASE_IN).setScale(1.4, Curve.EASE_IN);
            graphics.commitEntityState(0.55, bug);
            bugAge = 2;
        }
    }

    void endUpdate() {
        if (bugAge == 0) {
            bugAge = 1;
        }
    }

    /** Hit by an explosion: flash in the bomb owner's colour, wobble, stun stars and label. */
    void hit(int shooter, double time) {
        graphics.commitEntityState(time, hitGlow);
        hitGlow.setTint(Palette.PLAYER_LIGHT[shooter], Curve.IMMEDIATE).setAlpha(1, Curve.IMMEDIATE)
                .setScale(0.6, Curve.IMMEDIATE);
        graphics.commitEntityState(Math.min(1, time + INSTANT), hitGlow);
        hitGlow.setAlpha(0, Curve.EASE_IN).setScale(1.2, Curve.EASE_OUT);
        graphics.commitEntityState(Math.min(1, time + 0.25), hitGlow);
        graphics.commitEntityState(time, sprite);
        sprite.setRotation(0.4, Curve.EASE_OUT);
        graphics.commitEntityState(Math.min(1, time + 0.04), sprite);
        sprite.setRotation(-0.3, Curve.EASE_IN_AND_OUT).setTint(Palette.STUN_TINT, Curve.LINEAR);
        graphics.commitEntityState(Math.min(1, time + 0.1), sprite);
        sprite.setRotation(0, Curve.EASE_IN_AND_OUT);
        graphics.commitEntityState(Math.min(1, time + 0.16), sprite);
        tinted = true;
        if (!starsShown) {
            starsShown = true;
            graphics.commitEntityState(time, stars);
            stars.setAlpha(1, Curve.IMMEDIATE).setScale(0, Curve.IMMEDIATE);
            graphics.commitEntityState(Math.min(1, time + INSTANT), stars);
            stars.setScale(1, Curve.ELASTIC);
            graphics.commitEntityState(Math.min(1, time + 0.2), stars);
        }
        // the label pops up
        graphics.commitEntityState(time, stunLabel, stunText);
        shownStun = stunLabelText();
        stunText.setText(shownStun);
        stunLabel.setAlpha(1, Curve.IMMEDIATE).setScale(0.3, Curve.IMMEDIATE);
        graphics.commitEntityState(Math.min(1, time + INSTANT), stunLabel, stunText);
        stunLabel.setScale(1, Curve.ELASTIC);
        graphics.commitEntityState(Math.min(1, time + 0.2), stunLabel);
    }

    private String stunLabelText() {
        return "STUNNED ×" + robot.getStun();
    }

    /** End of turn state: stun, cooldown, message and tooltip. */
    /** @param stunnedAtStart the robot was stunned when the turn began, so its command was ignored */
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
            graphics.commitEntityState(WAKE, stars, sprite, stunLabel);
            stars.setAlpha(0, Curve.EASE_IN).setScale(0.3, Curve.EASE_IN);
            stunLabel.setAlpha(0, Curve.EASE_IN).setScale(0.5, Curve.EASE_IN);
            sprite.setTint(0xFFFFFF, Curve.LINEAR);
            tinted = false;
        } else if (tinted) {
            sprite.setTint(0xFFFFFF);
            tinted = false;
        }
        refreshCooldown();
        String text = stunnedAtStart ? null : robot.getAction().getMessage();
        text = text == null ? "" : text;
        if (!text.equals(shownMessage)) {
            shownMessage = text;
            message.setText(text);
        }
        // on the top row there is no room above the robot
        boolean below = robot.getPosition().getY() == 0;
        if (below != messageBelow) {
            messageBelow = below;
            message.setAnchorY(below ? 0 : 1).setY(below ? tile / 2 : -tile / 2);
        }
        refreshTooltip(stunnedAtStart);
    }

    /** The bar empties when a bomb is launched and fills up until the next one is available. */
    private void refreshCooldown() {
        if (!bombsEnabled) {
            return;
        }
        int cooldown = robot.getBombCooldown();
        int width = cooldownWidth * (Rules.BOMB_COOLDOWN - cooldown) / Rules.BOMB_COOLDOWN;
        if (width != shownCooldownWidth) {
            shownCooldownWidth = width;
            // one commit: the bar moves smoothly during the whole turn (saves replay size)
            cooldownFill.setWidth(width, Curve.EASE_OUT)
                    .setFillColor(cooldown == 0 ? Palette.READY : Palette.CHARGING, Curve.LINEAR);
            graphics.commitEntityState(BOMB_START + 0.12, cooldownFill);
        }
    }

    private String spriteImage(Direction direction) {
        return ROBOT_SPRITES[robot.getOwner()] + "-" + direction.getSpriteSuffix() + ".png";
    }

    /** Compact (the tooltip text of every robot is replayed every turn): 3 short lines, cooldowns for attackers. */
    private void refreshTooltip(boolean stunnedAtStart) {
        StringBuilder text = new StringBuilder("Robot ").append(robot.getId())
                .append(" (player ").append(robot.getOwner()).append(") at ").append(robot.getPosition());
        if (robot.isStunned()) {
            text.append("\nstunned: ").append(robot.getStun()).append(robot.getStun() > 1 ? " turns" : " turn");
        }
        text.append('\n').append(robot.getRole());
        if (!robot.isPainter()) {
            text.append(" dash ").append(robot.getDashCooldown());
            if (bombsEnabled) {
                text.append(" bomb ").append(robot.getBombCooldown()).append(" swap ").append(robot.getSwapCooldown());
            }
        }
        text.append(", action: ").append(stunnedAtStart ? "(stunned)" : robot.getAction().instruction());
        ctx.tooltips().setTooltipText(sprite, text.toString());
    }
}
