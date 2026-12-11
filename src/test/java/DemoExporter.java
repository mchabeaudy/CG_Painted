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
 * between league bosses.
 *
 * <pre>
 * Usage: DemoExporter [league] [seed]     (default: league 4, seed 3)
 * </pre>
 */
public class DemoExporter {

    public static void main(String[] args) throws Exception {
        int league = args.length > 0 ? Integer.parseInt(args[0]) : 4;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 3L;
        int players = league == 4 ? 4 : 2;

        Path bossDir = Paths.get("target", "bosses", "level" + league);
        Files.createDirectories(bossDir);
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", bossDir.toString(),
                Paths.get("config", "level" + league, "Boss.java").toString());
        if (status != 0) {
            throw new IllegalStateException("Boss does not compile");
        }
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        String[] names = {"Picasso", "Monet", "Dali", "Kahlo"};

        MultiplayerGameRunner runner = new MultiplayerGameRunner();
        runner.setLeagueLevel(league);
        runner.setSeed(seed);
        for (int i = 0; i < players; i++) {
            runner.addAgent(new String[]{java, "-cp", bossDir.toString(), "Player"}, names[i]);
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

        Path out = Paths.get("src", "main", "resources", "view", "demo.js");
        Files.writeString(out, "export const demo = " + new Gson().toJson(demo) + ";\n");
        System.out.println("Wrote " + out + " (" + Files.size(out) / 1024 + " KB), scores " + result.scores);
    }
}
