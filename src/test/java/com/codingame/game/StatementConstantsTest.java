package com.codingame.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codingame.game.map.MapGenerator;
import com.codingame.game.model.Rules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The cooldowns written in the statements (tools/statements/gen.py) are the ones of {@link Rules}. */
class StatementConstantsTest {

    private static int genConstant(String source, String name) {
        Matcher m = Pattern.compile("(?m)^" + name + " = (\\d+)").matcher(source);
        assertTrue(m.find(), name + " not found in gen.py");
        return Integer.parseInt(m.group(1));
    }

    @Test
    void cooldownsMatchTheRules() throws IOException {
        String gen = new String(Files.readAllBytes(Paths.get("tools", "statements", "gen.py")), StandardCharsets.UTF_8);
        assertEquals(Rules.DASH_COOLDOWN, genConstant(gen, "DASH_COOLDOWN"));
        assertEquals(Rules.BOMB_COOLDOWN, genConstant(gen, "BOMB_COOLDOWN"));
        assertEquals(Rules.PAINTER_DASH_COOLDOWN, genConstant(gen, "PAINTER_DASH_COOLDOWN"));
        assertEquals(Rules.PAINTER_DASH_RANGE, genConstant(gen, "PAINTER_DASH_RANGE"));
    }

    @Test
    void statementsShowTheCooldowns() throws IOException {
        for (int level = 1; level <= 3; level++) {
            String html = new String(Files.readAllBytes(Paths.get("config", "level" + level, "statement_en.html")),
                    StandardCharsets.UTF_8);
            assertTrue(html.contains("Cooldown: <const>" + Rules.DASH_COOLDOWN + "</const> turns."), "level " + level);
            if (level >= 2) {
                assertTrue(html.contains("Cooldown: <const>" + Rules.BOMB_COOLDOWN + "</const> turns."), "level " + level);
                assertTrue(html.contains("Cooldown: <const>" + Rules.PAINTER_DASH_COOLDOWN + "</const> turns."),
                        "level " + level);
            }
        }
    }

    @Test
    void portalCountHasTheValuesOfTheStatement() throws IOException {
        for (int level = 1; level <= 3; level++) {
            League league = League.of(level);
            Set<Integer> counts = new TreeSet<>();
            for (int seed = 0; seed < 300; seed++) {
                counts.add(2 * MapGenerator.generate(new Random(seed), league.getMapSpec()).getPortalPairs().size());
            }
            assertEquals(level == 1 ? Set.of(0) : Set.of(0, 2, 4), counts, "level " + level);
            String html = new String(Files.readAllBytes(Paths.get("config", "level" + level, "statement_en.html")),
                    StandardCharsets.UTF_8);
            assertEquals(level > 1, html.contains("<var>portalCount</var> is <const>0</const>, <const>2</const> or "
                    + "<const>4</const>."), "level " + level);
        }
    }
}
