import com.codingame.gameengine.runner.MultiplayerGameRunner;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Local launcher: runs one game and serves the viewer on http://localhost:PORT/test.html
 *
 * <pre>
 * Main [league] [seed]
 *   league  1..3 (default {@link #LEAGUE})
 *   seed    map seed (default {@link #SEED}; "random" for a random one)
 * The league boss config/levelN/Boss.java plays the 4 seats (2 vs 2).
 * Run it from the IDE (test classpath), e.g. with the arguments "3 7", from the project root (the
 * bosses are compiled from config/).
 * System properties: -Dport=8888, -Dtalk=true (boss robots also send a short message, to check
 * how messages are displayed), -Dnoise=0.12 -DnoiseSeed=2 (the demo mode of DemoExporter: every seat plays
 * its own random steps, so the game is not a mirror image).
 * </pre>
 */
public class Main {

    static final int LEAGUE = 3;
    static final String SEED = "42";

    private static final String[] NAMES = {"Bob", "Alice", "Carol", "Dave"};

    public static void main(String[] args) throws Exception {
        int league = args.length > 0 ? Integer.parseInt(args[0]) : LEAGUE;
        String seed = args.length > 1 ? args[1] : SEED;
        int port = Integer.getInteger("port", 8888);
        boolean talk = Boolean.getBoolean("talk");
        String noise = System.getProperty("noise", "0");
        long noiseSeed = Long.getLong("noiseSeed", 0L);

        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(league);
        if (!"random".equals(seed)) {
            runner.setSeed(Long.parseLong(seed));
        }
        String classDir = compileBoss(league);
        for (int i = 0; i < NAMES.length; i++) {
            String flags = "-Dpainted.noise=" + noise + " -Dpainted.seed=" + (noiseSeed * 10 + i);
            String java = "java " + flags + " -cp '" + classDir + "' Player";
            String[] command = talk
                    ? new String[]{"sh", "-c", java + " | sed -u 's/$/ bot " + (i + 1) + " on it!/'"}
                    : new String[]{"java", "-Dpainted.noise=" + noise, "-Dpainted.seed=" + (noiseSeed * 10 + i),
                            "-cp", classDir, "Player"};
            runner.addAgent(command, NAMES[i] + " (boss)");
        }
        runner.start(port);
    }

    /** Compiles config/levelN/Boss.java into target/bosses/levelN (the boss class is named Player). */
    private static String compileBoss(int league) throws Exception {
        Path source = Paths.get("config", "level" + league, "Boss.java");
        Path out = Paths.get("target", "bosses", "level" + league).toAbsolutePath();
        Files.createDirectories(out);
        File compiled = out.resolve("Player.class").toFile();
        if (!compiled.exists() || compiled.lastModified() < source.toFile().lastModified()) {
            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            if (compiler.run(null, null, null, "-d", out.toString(), source.toString()) != 0) {
                throw new IllegalStateException("Could not compile " + source);
            }
        }
        return out.toString();
    }
}
