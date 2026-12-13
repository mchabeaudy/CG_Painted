package com.codingame.game.view;

import static com.codingame.game.view.Timeline.*;

import com.codingame.game.League;
import com.codingame.game.Player;
import com.codingame.game.map.MapStyle;
import com.codingame.game.model.Board;
import com.codingame.game.model.Bomb;
import com.codingame.game.model.GameState;
import com.codingame.game.model.Point;
import com.codingame.game.model.Portal;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the game. It only reads the {@link GameState} and the {@link TurnResult} events: all the
 * rules live in the model.
 *
 * <p>Timeline of a turn (fractions of the frame):
 * <pre>
 *   0.00 - 0.20  robots of crashed players glitch, break into pixels and a BUG pops up
 *   0.00 - 0.40  robots walk (or bump)
 *   0.25 - 0.56  portal: shrink and spin into the entrance, pop out of the exit
 *   0.42        painters: the robot squashes, the square splashes and pops in the robot's colour
 *   0.00 - 0.44  dashes and swaps slide the robots (placeholder), a tackled robot flashes
 *   0.45 - 0.85  bombs: sub-step 0 is an instant at 0.45 (trap: a bomb under an enemy robot explodes;
 *                bombs launched this turn drop on their launcher's square and stay there), then two
 *                rolling sub-steps of 0.2 (1 = 0.45-0.65, 2 = 0.65-0.85): bombs on the board roll one
 *                square per sub-step; exploding bombs paint their T cone from the impact outwards and robots hit get stun
 *                stars
 *   0.86 - 1.00  stun stars of robots no longer stunned fade out
 * </pre>
 * No entity is created after {@link #init}: effects use pre-created pools.
 */
public class Viewer {

    static final String DEBUG_TOGGLE = "debug";
    static final String MESSAGES_TOGGLE = "messages";

    private static final int MARGIN = 10;
    /**
     * Size of the bomb sprite pool per robot. A robot launches at most one bomb every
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
        floor = new Floor(boardContext, board);
        floor.create();
        initPortals();
        // painters never bomb: no cooldown bar
        state.getRobots().forEach(r -> robotViews.put(r.getId(),
                new RobotView(boardContext, effects, r, bombsEnabled && !r.isPainter())));
        initPools();
        initDebugOverlay();
        initHud(boardX, boardY + grid.height() + MARGIN);
    }

    private void initPortals() {
        List<Portal> portals = state.getPortals();
        for (int i = 0; i < portals.size(); i++) {
            // the two portals of a pair share their sprite
            portalViews.add(new PortalView(boardContext, portals.get(i), (i / 2) % PortalView.SPRITE_COUNT));
        }
    }

    /** Effect pools and bombs: no entity is created after init. */
    private void initPools() {
        effects.createPools();
        if (bombsEnabled) {
            for (int i = 0; i < BOMB_POOL_PER_ROBOT * state.getRobots().size(); i++) {
                bombViews.add(new BombView(boardContext));
            }
        }
    }

    private void initHud(int x, int y) {
        hud = new Hud(graphics, layout, board.paintableCount());
        hud.initPlayers(players);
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
        PaintSchedule schedule = new PaintSchedule();

        robotViews.values().forEach(RobotView::startUpdate);
        showCrashes(result.getCrashes());
        animateMoves(result.getMoves());
        result.getPortalJumps().forEach(jump -> robotViews.get(jump.getRobotId()).jump(jump));
        animateDashes(result.getDashes());
        animateSwaps(result.getSwaps());
        animatePaints(result.getPaints(), schedule);
        animateBombs(result, schedule);
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, PAINT_TIME), schedule.isElastic(p));
        }
        portalViews.forEach(PortalView::idle);
        effects.applyShakes();
        Set<Integer> stunned = Set.copyOf(result.getStunnedRobotIds());
        robotViews.forEach((id, view) -> view.refresh(stunned.contains(id)));
        hud.update(result.getTurn(), scores(), BOMB_START);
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

    private int[] scores() {
        return new int[] {state.teamScore(0), state.teamScore(1)};
    }

    private void animateMoves(List<MoveEvent> moves) {
        for (MoveEvent move : moves) {
            RobotView view = robotViews.get(move.getRobotId());
            view.face(move.getDirection(), 0);
            if (move.isBlocked()) {
                view.bump(move.getFrom(), move.getDirection());
            } else {
                view.slideTo(move.getTo());
            }
        }
    }

    // ------------------------------------------------------------------ paint

    /** Painters: the robot squashes and splashes its square. */
    private void animatePaints(List<PaintEvent> paints, PaintSchedule schedule) {
        for (PaintEvent paint : paints) {
            Point p = paint.getPoint();
            schedule.paintAt(p, PAINT_TIME);
            robotViews.get(paint.getRobotId()).paintPulse(PAINT_TIME);
            if (paint.isPainted()) {
                effects.robotSplash(p, paint.getPlayer(), PAINT_TIME);
            }
        }
    }

    // ------------------------------------------------------------------ attacker kit (placeholder visuals)

    /** The dasher slides to its last square; a tackled robot is hit. */
    private void animateDashes(List<DashEvent> dashes) {
        for (DashEvent dash : dashes) {
            RobotView view = robotViews.get(dash.getRobotId());
            view.face(dash.getDirection(), 0);
            if (dash.getLength() > 0) {
                view.slideTo(dash.getTo(), KIT_END);
            } else {
                view.lunge(dash.getDirection(), MOVE_END);
            }
            if (dash.isTackle()) {
                robotViews.get(dash.getTackledRobotId()).hit(state.getRobot(dash.getRobotId()).getOwner(), KIT_END);
            }
        }
    }

    /** The attacker and its painter slide to each other's square. */
    private void animateSwaps(List<SwapEvent> swaps) {
        for (SwapEvent swap : swaps) {
            robotViews.get(swap.getAttackerRobotId()).slideTo(swap.getPainterFrom(), KIT_END);
            robotViews.get(swap.getPainterRobotId()).slideTo(swap.getAttackerFrom(), KIT_END);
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
        for (int subStep = 0; subStep <= Rules.BOMB_SPEED; subStep++) {
            for (BombMove move : result.getBombMoves(subStep)) {
                BombView view = bombsById.get(move.getBombId());
                if (view != null) {
                    view.roll(move);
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
            double paintTime = Math.min(0.99, time + CONE_STAGGER * distance(p, impact));
            schedule.paintAt(p, paintTime);
        }
        for (int id : explosion.getStunnedRobotIds()) {
            robotViews.get(id).hit(explosion.getPlayer(), time);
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
