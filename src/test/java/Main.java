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
 * Main [league] [seed] [bots]
 *   league  1..4 (default {@link #LEAGUE}); league 4 is played by 4 agents (2 vs 2)
 *   seed    map seed (default {@link #SEED}; "random" for a random one)
 *   bots    "boss" (default): the league boss config/levelN/Boss.java plays every seat
 *           "test": src/test/java Player1 and Player2 alternate seats
 * Run it from the IDE (test classpath), e.g. with the arguments "3 7", from the project root (the
 * bosses are compiled from config/).
 * System properties: -Dport=8888, -Dtalk=true (boss robots also send a short message, to check
 * how messages are displayed).
 * </pre>
 */
public class Main {

    static final int LEAGUE = 4;
    static final String SEED = "42";
    static final String BOTS = "boss";

    private static final String[] NAMES = {"Bob", "Alice", "Jules", "Ben"};

    public static void main(String[] args) throws Exception {
        int league = args.length > 0 ? Integer.parseInt(args[0]) : LEAGUE;
        String seed = args.length > 1 ? args[1] : SEED;
        String bots = args.length > 2 ? args[2] : BOTS;
        int port = Integer.getInteger("port", 8888);
        boolean talk = Boolean.getBoolean("talk");
        int players = league == 4 ? 4 : 2;

        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(league);
        if (!"random".equals(seed)) {
            runner.setSeed(Long.parseLong(seed));
        }
        if ("test".equals(bots)) {
            // separate processes: the in-process agents of the SDK break Player2's inner classes
            String testClasses = Paths.get(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toString();
            for (int i = 0; i < players; i++) {
                String bot = i % 2 == 0 ? Player1.class.getSimpleName() : Player2.class.getSimpleName();
                runner.addAgent(new String[]{"java", "-cp", testClasses, bot}, NAMES[i]);
            }
        } else {
            String classDir = compileBoss(league);
            for (int i = 0; i < players; i++) {
                String java = "java -cp '" + classDir + "' Player";
                String[] command = talk
                        ? new String[]{"sh", "-c", java + " | sed -u 's/$/ bot " + (i + 1) + " on it!/'"}
                        : new String[]{"java", "-cp", classDir, "Player"};
                runner.addAgent(command, NAMES[i] + " (boss)");
            }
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
