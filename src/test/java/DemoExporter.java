import com.codingame.gameengine.runner.MultiplayerGameRunner;
import com.codingame.gameengine.runner.simulate.AgentData;
import com.codingame.gameengine.runner.simulate.GameResult;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.tools.ToolProvider;

/**
 * Regenerates src/main/resources/view/demo.js, the replay displayed on the game page, from a game
 * between league bosses (2 vs 2).
 *
 * <pre>
 * Usage: DemoExporter [league] [seed] [noise] [noiseSeed] [out]
 * (default: league 2, seed 7, noise 0.12, noiseSeed 3: a close game with dashes, tackles, bombs,
 * swaps and portal jumps; noise 0 gives the mirror game of the plain bosses). With noise > 0 every seat gets its own random stream (noiseSeed * 10 +
 * seat) and plays a random step instead of its plan with that probability, so the demo is not a mirror image.
 * </pre>
 */
public class DemoExporter {

    public static void main(String[] args) throws Exception {
        int league = args.length > 0 ? Integer.parseInt(args[0]) : 2;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 7L;
        double noise = args.length > 2 ? Double.parseDouble(args[2]) : 0.12;
        long noiseSeed = args.length > 3 ? Long.parseLong(args[3]) : 3L;
        Path out = args.length > 4 ? Paths.get(args[4]) : Paths.get("src", "main", "resources", "view", "demo.js");

        Path bossDir = Paths.get("target", "bosses", "level" + league);
        Files.createDirectories(bossDir);
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", bossDir.toString(),
                Paths.get("config", "level" + league, "Boss.java").toString());
        if (status != 0) {
            throw new IllegalStateException("Boss does not compile");
        }
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        String[] names = {"Picasso", "Monet", "Matisse", "Turner"};

        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(league);
        runner.setSeed(seed);
        for (int seat = 0; seat < names.length; seat++) {
            runner.addAgent(new String[]{java, "-Dpainted.noise=" + noise, "-Dpainted.seed=" + (noiseSeed * 10 + seat),
                    "-cp", bossDir.toString(), "Player"}, names[seat]);
        }
        GameResult result = runner.simulate();
        if (result.failCause != null) {
            throw new IllegalStateException(result.failCause);
        }

        JsonObject demo = new JsonObject();
        JsonArray views = new JsonArray();
        result.views.forEach(views::add);
        demo.add("views", views);
        JsonArray agents = new JsonArray();
        for (AgentData agent : result.agents) {
            JsonObject a = new JsonObject();
            a.addProperty("index", agent.index);
            a.addProperty("name", agent.name);
            a.addProperty("avatar", agent.avatarUrl);
            a.addProperty("agentId", agent.index);
            agents.add(a);
        }
        demo.add("agents", agents);

        Files.writeString(out, "export const demo = " + new Gson().toJson(demo) + ";\n");
        long tackles = result.summaries.stream().filter(l -> l.contains("tackled")).count();
        long stuns = result.summaries.stream().filter(l -> l.contains("stunned")).count();
        long[] used = new long[3];
        String[] verbs = {"DASH", "BOMB", "SWAP"};
        result.outputs.values().forEach(lines -> lines.stream().filter(l -> l != null).forEach(l -> {
            for (String line : l.split("\\n")) {
                for (int i = 0; i < verbs.length; i++) {
                    if (line.startsWith(verbs[i])) {
                        used[i]++;
                    }
                }
            }
        }));
        System.out.println("tackles " + tackles + ", bomb stuns " + stuns + ", dashes/bombs/swaps "
                + used[0] + "/" + used[1] + "/" + used[2]);
        System.out.println("Wrote " + out + " (" + Files.size(out) / 1024 + " KB), scores " + result.scores);
    }
}
