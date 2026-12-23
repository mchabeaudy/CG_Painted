package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.League;
import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Board;
import com.codingame.game.model.Bomb;
import com.codingame.game.model.Cell;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
import com.codingame.game.model.Robot;
import com.codingame.game.model.Rules;
import com.codingame.game.model.TurnResult;
import com.codingame.game.model.event.BombLaunch;
import com.codingame.game.model.event.BombMove;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.DashEvent;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.SwapEvent;
import com.codingame.gameengine.module.entities.GraphicEntityModule;
import com.codingame.gameengine.module.entities.Group;
import com.codingame.gameengine.module.entities.Text;
import com.codingame.gameengine.module.entities.Text.FontWeight;
import com.codingame.gameengine.module.toggle.ToggleModule;
import com.codingame.gameengine.module.tooltip.TooltipModule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the game. It only reads the {@link GameState} and the {@link TurnResult} events: all the
 * rules live in the model.
 *
 * <p>A turn plays its phases one after the other, in the order of the rules (the moments are
 * computed by {@link Timeline#plan}, fractions of the frame; a phase without event takes no time):
 * <pre>
 *   crashes   robots of crashed players glitch, break into pixels and a BUG pops up
 *   moves     robots walk (or bump)
 *   portals   shrink and spin into the entrance, pop out of the exit
 *   dashes    the dasher slides, a tackled robot flashes and is knocked back
 *   swaps     both robots vanish into a link and reappear on each other's square
 *   bombs     sub-step 0 is an instant (a bomb under an enemy robot explodes; bombs launched this
 *             turn drop on their launcher's square and stay there), then {@link Rules#BOMB_SPEED}
 *             rolling sub-steps: bombs on the board roll one square per sub-step; exploding bombs
 *             paint their T cone from the impact outwards and robots hit get stun stars
 *   painters  the robot squashes, the square splashes and pops in the robot's colour
 *   end       stun stars of robots no longer stunned fade out
 * </pre>
 * Exceptions for continuous motion (see {@link Timeline}): a robot that only walks walks until the end
 * of the frame, and a bomb already rolling rolls at constant speed over the whole frame.
 * No entity is created after {@link #init}: effects use pre-created pools.
 */
public class Viewer {

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
    /** A square of a bomb cone is painted before the end of the frame at the latest. */
    private static final double LAST_PAINT_TIME = 0.99;
    /** The "NO PAINT" text of a knocked out painter stays this long (fraction of the frame). */
    private static final double NO_PAINT_DURATION = 0.3;
    /** Dash start effect: a ring around the starting square. */
    private static final double DASH_RING_DURATION = 0.18;
    /**
     * Size of the bomb sprite pool per attacker. A robot launches at most one bomb every
     * {@link Rules#BOMB_COOLDOWN} + 1 turns and a bomb rolls {@link Rules#BOMB_SPEED} squares per turn
     * before it hits a wall, a robot or another bomb, so 3 bombs per robot cover a flight of 36 squares
     * (more than the arenas are wide). Should the pool still run out, the oldest bomb's sprite is
     * reused (see {@link #freeBombView}) instead of drawing nothing.
     */
    private static final int BOMB_POOL_PER_ROBOT = 3;

    private final GraphicEntityModule graphics;
    private final TooltipModule tooltips;
    private final ToggleModule toggles;
    private final GameState state;
    private final Board board;
    private final MapStyle style;
    private final Layout layout;
    private final boolean bombsEnabled;

    private int tile;
    private BoardContext boardContext;
    private Grid grid;
    private Group boardGroup;
    private Floor floor;
    private Effects effects;
    private Hud hud;
    private List<Player> players;
    /** True between the first event of a frame (crash or turn) and the end of {@link #update}. */
    private boolean frameOpen;

    private final Map<Integer, RobotView> robotViews = new HashMap<>();
    private final List<PortalView> portalViews = new ArrayList<>();
    private final Map<Point, PortalView> portalsBySquare = new HashMap<>();
    /** Portals used this turn and when. */
    private final Map<PortalView, Double> flares = new LinkedHashMap<>();
    private final List<BombView> bombViews = new ArrayList<>();
    private final Map<Integer, BombView> bombsById = new HashMap<>();

    public Viewer(GraphicEntityModule graphics, TooltipModule tooltips, ToggleModule toggles, League league,
            GameState state, MapStyle style) {
        this.graphics = graphics;
        this.tooltips = tooltips;
        this.toggles = toggles;
        this.state = state;
        this.board = state.getBoard();
        this.style = style;
        this.layout = Layout.standard();
        this.bombsEnabled = league.hasBombs();
    }

    // =================================================================== init

    public void init(List<Player> players) {
        this.players = players;
        graphics.createSprite().setImage(layout.background)
                .setBaseWidth(graphics.getWorld().getWidth())
                .setBaseHeight(graphics.getWorld().getHeight());

        Layout.Rect frame = layout.frame;
        graphics.createRectangle()
                .setX(frame.x).setY(frame.y).setWidth(frame.width).setHeight(frame.height)
                .setFillColor(Palette.BACKDROP).setLineWidth(0);

        tile = Math.min((frame.width - 2 * MARGIN) / board.getWidth(),
                (frame.height - Hud.HEIGHT - 3 * MARGIN) / board.getHeight());
        grid = new Grid(tile, board.getWidth(), board.getHeight());
        int blockHeight = grid.height() + MARGIN + Hud.HEIGHT;
        int boardX = frame.x + (frame.width - grid.width()) / 2;
        int boardY = frame.y + (frame.height - blockHeight) / 2;

        boardGroup = graphics.createGroup().setX(boardX).setY(boardY).setZIndex(ZOrder.BOARD);
        boardContext = new BoardContext(graphics, tooltips, toggles, boardGroup, boardX, boardY, grid);
        effects = new Effects(boardContext);
        // the entities that change all the time are created first: their ids are the shortest, and every
        // update of the replay starts with the id (the layers do not depend on the creation order, see ZOrder)
        effects.createPools();
        // painters are created last, so they are drawn over the attackers (their STUN labels stay readable
        // when an attacker tackles them)
        state.getRobots().stream().sorted(Comparator.comparing(Robot::isPainter)).forEach(r -> robotViews.put(r.getId(),
                new RobotView(boardContext, effects, r, bombsEnabled,
                        state.getRobots().size() > Rules.PLAYER_COUNT)));
        initBombs();
        floor = new Floor(boardContext, board);
        floor.create();
        initPortals();
        initDebugOverlay();
        initHud(boardX, boardY + grid.height() + MARGIN);
    }

    private void initPortals() {
        List<Portal> portals = state.getPortals();
        for (int i = 0; i < portals.size(); i++) {
            // the two portals of a pair share their colour
            PortalView view = new PortalView(boardContext, portals.get(i), (i / 2) % PortalView.COLOR_COUNT);
            portalViews.add(view);
            portalsBySquare.put(portals.get(i).getPosition(), view);
        }
    }

    /** Bombs: no entity is created after init. */
    private void initBombs() {
        if (bombsEnabled) {
            // only the attackers launch bombs
            long launchers = state.getRobots().stream().filter(robot -> !robot.isPainter()).count();
            for (int i = 0; i < BOMB_POOL_PER_ROBOT * launchers; i++) {
                bombViews.add(new BombView(boardContext));
            }
        }
    }

    private void initHud(int x, int y) {
        hud = new Hud(graphics, layout, board.paintableCount());
        hud.initPlayers(players, state.getRobots(), bombsEnabled);
        hud.initBar(x, y, grid.width(), style, board.getWidth(), board.getHeight(), ZOrder.HUD);
        hud.update(0, scores(), 0);
    }

    /** Coordinates along the top and left borders, only displayed in debug mode. */
    private void initDebugOverlay() {
        Group debug = graphics.createGroup().setZIndex(ZOrder.DEBUG);
        int fontSize = Math.max(14, tile * 3 / 10);
        for (int x = 0; x < board.getWidth(); x++) {
            debug.add(debugLabel(String.valueOf(x), x * tile + 3, 1, fontSize));
        }
        for (int y = 1; y < board.getHeight(); y++) {
            debug.add(debugLabel(String.valueOf(y), 3, y * tile + 1, fontSize));
        }
        boardGroup.add(debug);
        toggles.displayOnToggleState(debug, DEBUG_TOGGLE, true);
    }

    private Text debugLabel(String text, int x, int y, int fontSize) {
        return graphics.createText(text)
                .setFontFamily(Palette.FONT)
                .setFontWeight(FontWeight.BOLD)
                .setFontSize(fontSize)
                .setFillColor(0xFFFFFF)
                .setStrokeColor(0x000000)
                .setStrokeThickness(3)
                .setX(x).setY(y);
    }

    // ================================================================= update

    /** Recycles the effect pools once per frame (a crash and the turn that follows share a frame). */
    private void openFrame() {
        if (!frameOpen) {
            frameOpen = true;
            effects.startTurn();
        }
    }

    /** Animates one turn from its events. */
    public void update(TurnResult result) {
        openFrame();
        Timeline.plan(result);
        PaintSchedule schedule = new PaintSchedule();

        robotViews.values().forEach(RobotView::startUpdate);
        showCrashes(result.getCrashes());
        animateMoves(result);
        result.getPortalJumps().forEach(jump -> {
            robotViews.get(jump.getRobotId()).jump(jump);
            flare(jump.getEntrance(), jump.getExit(), PORTAL_IN);
        });
        animateDashes(result.getDashes());
        animateSwaps(result.getSwaps());
        animatePaints(result, schedule);
        animateBombs(result, schedule);
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, PAINT_TIME));
        }
        flares.forEach((view, time) -> view.flare(time));
        flares.clear();
        portalViews.forEach(PortalView::idle);
        effects.applyShakes();
        Set<Integer> stunned = Set.copyOf(result.getStunnedRobotIds());
        robotViews.forEach((id, view) -> view.refresh(stunned.contains(id)));
        double firstPaint = PAINT_TIME;
        for (SquareChange change : result.getChanges()) {
            firstPaint = Math.min(firstPaint, schedule.timeOf(change.getPoint(), PAINT_TIME));
        }
        hud.update(result.getTurn(), scores(), firstPaint);
        robotViews.values().forEach(RobotView::endUpdate);
        frameOpen = false;
    }

    /** The robots of crashed players disintegrate and a BUG pops up, their card is greyed out. */
    public void showCrashes(List<Crash> crashes) {
        for (Crash crash : crashes) {
            openFrame();
            hud.greyOut(crash.getPlayer());
            for (int id : crash.getRobotIds()) {
                RobotView view = robotViews.get(id);
                if (view != null) {
                    view.disintegrate();
                }
            }
        }
    }

    /** Both portals flare once per turn, at the first passage. */
    private void flare(Point entrance, Point exit, double time) {
        flares.merge(portalsBySquare.get(entrance), time, Math::min);
        flares.merge(portalsBySquare.get(exit), time, Math::min);
    }

    private int[] scores() {
        return new int[] {state.teamScore(0), state.teamScore(1)};
    }

    /**
     * Walks. A robot that does nothing else with its position this turn walks until the end of the
     * frame (continuous motion from turn to turn); the others walk first, then the phases that
     * involve them follow.
     */
    private void animateMoves(TurnResult result) {
        Set<Integer> busy = new HashSet<>(result.getTackledRobotIds());
        result.getPortalJumps().forEach(j -> busy.add(j.getRobotId()));
        result.getDashes().forEach(d -> busy.add(d.getRobotId()));
        result.getSwaps().forEach(s -> {
            busy.add(s.getAttackerRobotId());
            busy.add(s.getPainterRobotId());
        });
        result.getExplosions().forEach(e -> busy.addAll(e.getStunnedRobotIds()));
        for (MoveEvent move : result.getMoves()) {
            RobotView view = robotViews.get(move.getRobotId());
            view.face(move.getDirection(), 0);
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getFrom(), move.getTo(), move.getDirection(), !busy.contains(move.getRobotId()));
            }
        }
    }

    // ------------------------------------------------------------------ paint

    /**
     * Painters: the robot squashes, a brush stroke wipes across the square in the direction it
     * walks and the square splashes. A painter knocked out this turn (tackled or hit by a bomb)
     * does not paint and says so.
     */
    private void animatePaints(TurnResult result, PaintSchedule schedule) {
        for (PaintEvent paint : result.getPaints()) {
            Point p = paint.getPoint();
            schedule.paintAt(p, PAINT_TIME);
            RobotView view = robotViews.get(paint.getRobotId());
            view.paintPulse(PAINT_TIME);
            if (paint.isPainted()) {
                effects.brushStroke(p, view.facing(), paint.getPlayer(), PAINT_TIME);
                effects.robotSplash(p, paint.getPlayer(), PAINT_TIME + 0.03);
            }
        }
        Set<Integer> knockedOut = new HashSet<>(result.getTackledRobotIds());
        result.getExplosions().forEach(e -> knockedOut.addAll(e.getStunnedRobotIds()));
        for (int id : knockedOut) {
            Robot robot = state.getRobot(id);
            if (robot.isPainter() && robotViews.containsKey(id)) {
                effects.noPaint(grid.center(robot.getPosition()), PAINT_TIME, Math.min(1, PAINT_TIME + NO_PAINT_DURATION));
            }
        }
    }

    // ------------------------------------------------------------------ attacker kit

    /**
     * A dash: puff at the start, fast slide with a motion trail; the robot it stops against is
     * tackled (impact burst, knock back, 1 turn stun).
     */
    private void animateDashes(List<DashEvent> dashes) {
        for (DashEvent dash : dashes) {
            RobotView view = robotViews.get(dash.getRobotId());
            int owner = state.getRobot(dash.getRobotId()).getOwner();
            view.face(dash.getDirection(), 0);
            if (dash.getLength() > 0) {
                boolean jump = board.get(dash.getFrom().add(dash.getDirection())) == Cell.WALL;
                if (jump) {
                    view.jumpTo(dash.getTo(), DASH_START, DASH_END);
                } else {
                    view.dashTo(dash.getTo(), DASH_START, DASH_END);
                }
                effects.streak(grid.center(dash.getFrom()), grid.center(dash.getTo()), owner, DASH_START, DASH_END);
                effects.ring(grid.center(dash.getFrom()), Palette.PLAYER_LIGHT[owner], DASH_START,
                        DASH_START + DASH_RING_DURATION, 0.2, 1.2);
            } else {
                view.lunge(dash.getDirection(), DASH_START);
            }
            if (dash.isTackle()) {
                Point victim = new Point(dash.getTo().getX() + dash.getDirection().getDx(),
                        dash.getTo().getY() + dash.getDirection().getDy());
                robotViews.get(dash.getTackledRobotId()).hit(owner, DASH_END, dash.getDirection());
                effects.tackle(victim, owner, DASH_END);
            }
        }
    }

    /** Both robots dissolve into a glowing link between their squares and reappear on each other's square. */
    private void animateSwaps(List<SwapEvent> swaps) {
        for (SwapEvent swap : swaps) {
            int owner = state.getRobot(swap.getAttackerRobotId()).getOwner();
            int color = Palette.PLAYER_LIGHT[owner];
            Grid.Pixel a = grid.center(swap.getAttackerFrom());
            Grid.Pixel b = grid.center(swap.getPainterFrom());
            double mid = SWAP_START + (SWAP_END - SWAP_START) * SWAP_VANISH_SHARE;
            robotViews.get(swap.getAttackerRobotId()).swapTo(swap.getPainterFrom(), SWAP_START, SWAP_END);
            robotViews.get(swap.getPainterRobotId()).swapTo(swap.getAttackerFrom(), SWAP_START, SWAP_END);
            effects.link(a, b, color, SWAP_START, SWAP_END);
            for (Grid.Pixel end : List.of(a, b)) {
                effects.ring(end, color, SWAP_START, mid, 1.5, 0.2);
                effects.ring(end, color, mid, SWAP_END, 0.2, 1.6);
                effects.flash(end, 0xFFFFFF, mid, 1.6, 0.16, 0.8);
            }
        }
    }

    // ------------------------------------------------------------------ bombs

    /**
     * Bombs of the turn, in chronological order: new bombs drop on their launcher's square, then
     * sub-step after sub-step (0 = trap, 1 and 2 = rolling) bombs roll or explode.
     * Sub-steps are played one after the other so that the commits of every entity stay in order.
     */
    private void animateBombs(TurnResult result, PaintSchedule schedule) {
        result.getLaunches().forEach(this::launch);
        Map<Integer, Integer> explosionSubSteps = new HashMap<>();
        result.getExplosions().forEach(e -> explosionSubSteps.put(e.getBombId(), e.getSubStep()));
        Map<Integer, Integer> rollCounts = new HashMap<>();
        for (int subStep = 1; subStep <= Rules.BOMB_SPEED; subStep++) {
            result.getBombMoves(subStep).forEach(move -> rollCounts.merge(move.getBombId(), 1, Integer::sum));
        }
        Map<Integer, Integer> rolled = new HashMap<>();
        for (int subStep = 0; subStep <= Rules.BOMB_SPEED; subStep++) {
            for (BombMove move : result.getBombMoves(subStep)) {
                BombView view = bombsById.get(move.getBombId());
                if (view != null) {
                    int id = move.getBombId();
                    int number = rolled.merge(id, 1, Integer::sum);
                    int explosion = explosionSubSteps.getOrDefault(id, -1);
                    double start = rollStart(number, rollCounts.get(id), explosion);
                    view.roll(move, start,
                            rollEnd(number, rollCounts.get(id), explosion));
                    if (move.isPortalJump()) {
                        flare(move.getEntry(), move.getTo(), start);
                    }
                }
            }
            for (Explosion explosion : result.getExplosions()) {
                if (explosion.getSubStep() == subStep) {
                    explode(explosion, schedule);
                }
            }
        }
        // bombs still on the board rest where they are: show their final state
        for (Bomb bomb : state.getBombs()) {
            BombView view = bombsById.get(bomb.getId());
            if (view != null) {
                view.refresh(bomb);
            }
        }
    }

    /** The robot throws the bomb: it drops on its square, where it stays until the next turn. */
    private void launch(BombLaunch launch) {
        robotViews.get(launch.getRobotId()).kick(launch.getDirection(), BOMB_START);
        BombView view = freeBombView();
        if (view == null) {
            return;
        }
        bombsById.put(launch.getBombId(), view);
        view.launch(launch, BOMB_START);
        effects.ring(grid.center(launch.getFrom()), Palette.PLAYER[launch.getPlayer()], BOMB_START + 0.04,
                BOMB_START + 0.2, 0.3, 1.1);
    }

    private void explode(Explosion explosion, PaintSchedule schedule) {
        double time = bombTime(explosion.getSubStep());
        BombView view = bombsById.remove(explosion.getBombId());
        if (view != null) {
            view.burst(time);
        }
        Point impact = explosion.getImpact();
        effects.explosion(impact, explosion.getPlayer(), time, explosion.getCause() == Explosion.Cause.BOMB);
        // the T cone is painted from the impact outwards
        for (Point p : explosion.getCone()) {
            double paintTime = Math.min(LAST_PAINT_TIME, time + CONE_STAGGER * distance(p, impact));
            schedule.paintAt(p, paintTime);
        }
        for (int id : explosion.getStunnedRobotIds()) {
            robotViews.get(id).hit(explosion.getPlayer(), time, null);
        }
    }

    /** A sprite that shows no bomb; when the pool is exhausted, the oldest bomb gives up its sprite. */
    private BombView freeBombView() {
        for (BombView view : bombViews) {
            if (!bombsById.containsValue(view)) {
                return view;
            }
        }
        return bombsById.keySet().stream().min(Integer::compare).map(bombsById::remove).orElse(null);
    }

    // ================================================================ helpers

    private static int distance(Point a, Point b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY());
    }
}
