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
import com.codingame.game.model.event.BombRelay;
import com.codingame.game.model.event.Crash;
import com.codingame.game.model.event.Explosion;
import com.codingame.game.model.event.MoveEvent;
import com.codingame.game.model.event.PaintEvent;
import com.codingame.game.model.event.SquareChange;
import com.codingame.game.model.event.WakeUp;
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
 *   0.42        PAINT: the robot squashes, the square splashes and pops in the robot's colour; allies painting side by side
 *               are linked and the squares of the line of 4 pop one after the other
 *   0.45 - 0.85  bombs: sub-step 0 is an instant at 0.45 (trap: a bomb under an enemy robot explodes;
 *                bombs launched this turn drop on their launcher's square and stay there), then two
 *                rolling sub-steps of 0.2 (1 = 0.45-0.65, 2 = 0.65-0.85): bombs on the board roll one
 *                square per sub-step; a relayed bomb stops on the relayer (kick, new colour and arrow);
 *                exploding bombs paint their T cone from the impact outwards and robots hit get stun
 *                stars
 *   0.86 - 1.00  wake-up of stunned robots next to an active ally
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
        state.getRobots().forEach(r -> robotViews.put(r.getId(), new RobotView(boardContext, effects, r, bombsEnabled)));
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
        animatePaints(result.getPaints(), schedule);
        animateBombs(result, schedule);
        for (SquareChange change : result.getChanges()) {
            Point p = change.getPoint();
            floor.paint(p, change.getAfter(), schedule.timeOf(p, PAINT_TIME), schedule.isElastic(p));
        }
        animateWakeUps(result.getWakeUps());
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

    /**
     * PAINT: the robot squashes and splashes its square. Allies painting side by side are linked by a glowing
     * beam and the two extra squares of the line of 4 pop right after the first two.
     */
    private void animatePaints(List<PaintEvent> paints, PaintSchedule schedule) {
        Set<RobotPair> linked = new HashSet<>();
        for (PaintEvent paint : paints) {
            Point p = paint.getPoint();
            RobotView view = robotViews.get(paint.getRobotId());
            double time = PAINT_TIME;
            if (paint.isDuo()) {
                time += DUO_STAGGER;
                schedule.paintElasticAt(p, time);
                if (linked.add(RobotPair.of(paint.getRobotId(), paint.getPartnerRobotId()))) {
                    Grid.Pixel a = grid.center(state.getRobot(paint.getRobotId()).getPosition());
                    Grid.Pixel b = grid.center(state.getRobot(paint.getPartnerRobotId()).getPosition());
                    effects.link(a, b, Palette.PLAYER_LIGHT[paint.getPlayer()], PAINT_TIME - 0.05, PAINT_TIME + 0.3);
                    Grid.Pixel middle = new Grid.Pixel((a.x() + b.x()) / 2, (a.y() + b.y()) / 2);
                    effects.flash(middle, Palette.PLAYER_LIGHT[paint.getPlayer()], PAINT_TIME, 1.6, 0.18);
                    effects.popText(middle, "DUO!", Palette.TEAM_LIGHT[Rules.team(paint.getPlayer())], PAINT_TIME,
                            PAINT_TIME + 0.4);
                }
            } else {
                schedule.paintAt(p, time);
                view.paintPulse(PAINT_TIME);
            }
            if (paint.isPainted()) {
                effects.robotSplash(p, paint.getPlayer(), time);
            }
        }
    }

    // ------------------------------------------------------------------ bombs

    /**
     * Bombs of the turn, in chronological order: new bombs drop on their launcher's square, then
     * sub-step after sub-step (0 = trap, 1 and 2 = rolling) bombs roll, are relayed or explode.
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
            for (BombRelay relay : result.getRelays()) {
                if (relay.getSubStep() == subStep) {
                    relay(relay);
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

    /** The bomb is kicked in a new direction by a robot of its team: it stops there with its colour. */
    private void relay(BombRelay relay) {
        double time = bombTime(relay.getSubStep());
        robotViews.get(relay.getRobotId()).kick(relay.getDirection(), time);
        BombView view = bombsById.get(relay.getBombId());
        if (view != null) {
            view.relay(relay);
        }
        Grid.Pixel at = grid.center(relay.getAt());
        int owner = relay.getNewOwner();
        effects.ring(at, Palette.PLAYER[owner], time, time + 0.2, 0.3, 1.8);
        effects.flash(at, Palette.PLAYER_LIGHT[owner], time, 1.5, 0.16);
        effects.popText(at, "RELAY!", Palette.PLAYER_LIGHT[owner], time, Math.min(1, time + 0.3));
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

    /** Two robots, whatever the order. */
    private record RobotPair(int low, int high) {

        static RobotPair of(int a, int b) {
            return new RobotPair(Math.min(a, b), Math.max(a, b));
        }
    }

    // ---------------------------------------------------------------- wake-up

    /** An active ally next to a stunned robot helps it: green beam, flash and rising "+". */
    private void animateWakeUps(List<WakeUp> wakeUps) {
        for (WakeUp wake : wakeUps) {
            Grid.Pixel helper = grid.center(state.getRobot(wake.getHelperRobotId()).getPosition());
            Grid.Pixel target = grid.center(state.getRobot(wake.getRobotId()).getPosition());
            effects.link(helper, target, Palette.HEAL_GREEN, WAKE, WAKE + 0.14);
            effects.flash(target, Palette.HEAL_GREEN, WAKE, 1.4, 0.14, 0.6);
            effects.ring(target, Palette.HEAL_GREEN, WAKE, WAKE + 0.14, 0.4, 1.6);
            effects.plus(helper, target, Palette.HEAL_GREEN, WAKE, 1);
            effects.popText(target, "WAKE UP!", Palette.HEAL_GREEN, WAKE, 1);
        }
    }

    // ================================================================ helpers

    private static int distance(Point a, Point b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY());
    }
}
