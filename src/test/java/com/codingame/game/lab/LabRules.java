package com.codingame.game.lab;

import com.codingame.game.model.RuleOptions;
import com.codingame.game.model.Rules;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Rule helpers the lab bots share, following the engine (cone of docs/DESIGN.md section 3). */
final class LabRules {

    /** Cone variant read from -Dtweak.cone (0 = the T of the rules, 1 = T plus the two squares beside the impact). */
    static final int CONE = Integer.getInteger("tweak.cone", 0);

    /**
     * Amplifier variant (exp3), from -Damp=v1|v2 (default: off = rules of the game), -Damp.shape=plus|square,
     * -Damp.stack=true (a second pass charges again), -Damp.cooldown=N (bomb cooldown, also without -Damp).
     */
    static final String AMP_MODE = System.getProperty("amp", "off");
    static final boolean AMP = !AMP_MODE.equals("off");
    static final boolean MANUAL_RELAY = !AMP || AMP_MODE.equals("v2");
    static final boolean SQUARE = System.getProperty("amp.shape", "plus").equals("square");
    static final boolean STACK = Boolean.getBoolean("amp.stack");
    static final int MAX_CHARGE = STACK ? 2 : 1;
    static final int COOLDOWN = Integer.getInteger("amp.cooldown", Rules.BOMB_COOLDOWN);

    /**
     * Roles variant (exp4): -Droles=pa|pb (painter auto-paints; pa: not while stunned, pb: even stunned),
     * -Dkit=dash,barrier,swap (attacker kit, default all; "none"), -Dattpaint=true (A1: attackers may PAINT),
     * -Dcd.dash=5 -Dcd.barrier=8 -Dcd.swap=10 -Dbarrier.turns=5 -Ddash.range=3 -Ddash.stun=1.
     */
    static final String ROLES = System.getProperty("roles", "off");
    static final boolean ROLES_ON = !ROLES.equals("off");
    static final String KIT = System.getProperty("kit", "dash,barrier,swap");
    static final boolean ATT_PAINT = Boolean.getBoolean("attpaint");

    /** Crates variant (exp5): -Dcrates=N crates at the start (symmetric pairs), -Dcrate.hp=3, -Dcrate.push=false to disable pushes. */
    static final int CRATES = Integer.getInteger("crates", 0);
    static final int CRATE_HP = Integer.getInteger("crate.hp", 3);
    /** Share of the free squares that must stay reachable from the spawns when crates are placed (1 = no pocket sealed). */
    static final double CRATE_CONNECTED = Double.parseDouble(System.getProperty("crate.connected", "1"));
    /** A crate must lengthen the spawn-to-spawn walk by this much (or seal a pocket) to be placed. */
    static final int CRATE_DETOUR = Integer.getInteger("crate.detour", 0);
    static final boolean CRATE_MOUTH = !"false".equals(System.getProperty("crate.mouth"));
    static final boolean CRATE_PUSH = !"false".equals(System.getProperty("crate.push"));

    static RuleOptions.Roles roles() {
        if (!ROLES_ON) {
            return RuleOptions.Roles.OFF;
        }
        return new RuleOptions.Roles(true, ROLES.equals("pb"), ATT_PAINT, KIT.contains("dash"), KIT.contains("barrier"),
                KIT.contains("swap"), Integer.getInteger("cd.dash", 5), Integer.getInteger("cd.barrier", 8),
                Integer.getInteger("cd.swap", 10), Integer.getInteger("barrier.turns", 5),
                Integer.getInteger("dash.range", 3), Integer.getInteger("dash.stun", 1), Boolean.getBoolean("dash.cancel"),
                new RuleOptions.Roles.Crates(CRATES > 0, CRATE_HP, CRATE_PUSH));
    }

    static final RuleOptions.Roles ROLE_OPTS = roles();

    static RuleOptions options() {
        return new RuleOptions(AMP, MANUAL_RELAY, SQUARE ? RuleOptions.ChargedShape.SQUARE : RuleOptions.ChargedShape.PLUS,
                STACK, COOLDOWN, ROLE_OPTS);
    }

    static String describe() {
        if (ROLES_ON) {
            return "roles " + ROLES + (ATT_PAINT ? "/A1" : "/A2") + " kit=" + KIT + " cdB" + COOLDOWN + " cdD"
                    + Integer.getInteger("cd.dash", 5) + " cdBar" + Integer.getInteger("cd.barrier", 8) + " cdS"
                    + Integer.getInteger("cd.swap", 10) + " barT" + Integer.getInteger("barrier.turns", 5) + " stunD"
                    + Integer.getInteger("dash.stun", 1)
                    + (Boolean.getBoolean("dash.cancel") ? " cancel" : "")
                    + (CRATES > 0 ? " crates" + CRATES + "/hp" + CRATE_HP + (CRATE_PUSH ? "" : "/nopush") + (CRATE_CONNECTED < 1 ? "/conn" + CRATE_CONNECTED : "") : "");
        }
        return AMP ? AMP_MODE + (SQUARE ? " square" : " plus") + (STACK ? " stack" : "") + " cd" + COOLDOWN
                : "rules cd" + COOLDOWN;
    }

    private LabRules() {
    }

    static List<Integer> cone(int p, int d, int width, int height, boolean[] wall) {
        List<Integer> list = new ArrayList<>(6);
        int x = p % width, y = p / width;
        int bx = x - View.DX[d], by = y - View.DY[d];
        add(list, x, y, width, height, wall);
        add(list, bx, by, width, height, wall);
        add(list, bx + View.DY[d], by + View.DX[d], width, height, wall);
        add(list, bx - View.DY[d], by - View.DX[d], width, height, wall);
        if (CONE == 1) {
            add(list, x + View.DY[d], y + View.DX[d], width, height, wall);
            add(list, x - View.DY[d], y - View.DX[d], width, height, wall);
        }
        return list;
    }

    /** Cone of a bomb with the given charge (amplifier variant, same shapes as BombPhase.cone). */
    static List<Integer> cone(int p, int d, int charge, int width, int height, boolean[] wall) {
        if (charge <= 0) {
            return cone(p, d, width, height, wall);
        }
        int x = p % width, y = p / width;
        int dx = View.DX[d], dy = View.DY[d];
        int sx = dy, sy = dx; // perpendicular
        List<int[]> pts = new ArrayList<>();
        if (!SQUARE) {
            pts.add(new int[] {x, y});
            pts.add(new int[] {x - dx, y - dy});
            pts.add(new int[] {x - dx + sx, y - dy + sy});
            pts.add(new int[] {x - dx - sx, y - dy - sy});
            pts.add(new int[] {x + sx, y + sy});
            pts.add(new int[] {x - sx, y - sy});
            pts.add(new int[] {x - 2 * dx, y - 2 * dy});
            if (charge >= 2) {
                pts.add(new int[] {x - 2 * dx + sx, y - 2 * dy + sy});
                pts.add(new int[] {x - 2 * dx - sx, y - 2 * dy - sy});
                pts.add(new int[] {x - 3 * dx, y - 3 * dy});
            }
        } else {
            for (int k = 1; k >= -1; k--) {
                pts.add(new int[] {x + k * dx, y + k * dy});
                pts.add(new int[] {x + k * dx + sx, y + k * dy + sy});
                pts.add(new int[] {x + k * dx - sx, y + k * dy - sy});
            }
            if (charge >= 2) {
                pts.add(new int[] {x - 2 * dx, y - 2 * dy});
                pts.add(new int[] {x - 2 * dx + sx, y - 2 * dy + sy});
                pts.add(new int[] {x - 2 * dx - sx, y - 2 * dy - sy});
                pts.add(new int[] {x - 3 * dx, y - 3 * dy});
            }
        }
        Set<Integer> set = new LinkedHashSet<>();
        for (int[] q : pts) {
            if (q[0] >= 0 && q[1] >= 0 && q[0] < width && q[1] < height && !wall[q[1] * width + q[0]]) {
                set.add(q[1] * width + q[0]);
            }
        }
        return new ArrayList<>(set);
    }

    private static void add(List<Integer> list, int x, int y, int width, int height, boolean[] wall) {
        if (x >= 0 && y >= 0 && x < width && y < height && !wall[y * width + x]) {
            list.add(y * width + x);
        }
    }
}
