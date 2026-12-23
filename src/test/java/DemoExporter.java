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
 * between league bosses (2 vs 2, 2 robots per player in league 3).
 *
 * <pre>
 * Usage: DemoExporter [league] [seed] [noise] [noiseSeed] [out]
 * (default: league 3, seed 23, noise 0.12, noiseSeed 5: a close game with dashes, tackles,
 * bombs, swaps and portal jumps; noise 0 gives the mirror game of the plain bosses). With noise > 0 every seat
 * gets its own random stream (noiseSeed * 10 + seat) and plays a random step instead of its plan with that
 * probability, so the demo is not a mirror image.
 * To keep the file small and the replay clean, the exported views drop the tooltip module data (hover
 * texts) and the scores of the end screen of the last frame (full-screen title and ranking), see {@link #strip}.
 * </pre>
 */
public class DemoExporter {

    /**
     * Removes the data the demo does not need from a view frame: the tooltip module data and, on the last
     * frame, the scores of the end screen. A frame is a header line ("KEY_FRAME n") followed by a JSON object.
     */
    static String strip(String view, boolean last) {
        Gson gson = new com.google.gson.GsonBuilder().disableHtmlEscaping().create();
        String[] lines = view.split("\\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("{")) {
                JsonObject o = gson.fromJson(line, JsonObject.class);
                o.remove("tooltips");
                if (last) {
                    // no scores: the end screen never shows, but its module still finds its title image
                    JsonArray title = new JsonArray();
                    title.add(com.google.gson.JsonNull.INSTANCE);
                    title.add("title.png");
                    o.add("endScreen", title);
                }
                line = gson.toJson(o);
            }
            sb.append(i > 0 ? "\n" : "").append(line);
        }
        return sb.toString();
    }

    public static void main(String[] args) throws Exception {
        int league = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 23L;
        double noise = args.length > 2 ? Double.parseDouble(args[2]) : 0.12;
        long noiseSeed = args.length > 3 ? Long.parseLong(args[3]) : 5L;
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
        for (int i = 0; i < result.views.size(); i++) {
            views.add(strip(result.views.get(i), i == result.views.size() - 1));
        }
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

        Files.writeString(out, "export const demo = " + new com.google.gson.GsonBuilder().disableHtmlEscaping().create().toJson(demo) + ";\n");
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
