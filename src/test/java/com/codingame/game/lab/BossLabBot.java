package com.codingame.game.lab;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Runs a generated boss (config/levelN/Boss.java, class Player) in-process: compiled once, then one class
 * loader per bot so that every bot has its own static state. Lab names: boss1, boss2, boss3.
 */
final class BossLabBot implements LabBot {

    private static final Map<Integer, Path> COMPILED = new HashMap<>();

    private final Class<?> player;
    private final Method init, turn;

    BossLabBot(int bossLevel) {
        try {
            Path dir;
            synchronized (COMPILED) {
                dir = COMPILED.get(bossLevel);
                if (dir == null) {
                    dir = Files.createTempDirectory("labboss" + bossLevel);
                    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
                    Path source = Paths.get("config", "level" + bossLevel, "Boss.java");
                    if (compiler.run(null, null, null, "-proc:none", "-d", dir.toString(), source.toString()) != 0) {
                        throw new IllegalStateException(source + " does not compile");
                    }
                    COMPILED.put(bossLevel, dir);
                }
            }
            URLClassLoader loader = new URLClassLoader(new URL[] {dir.toUri().toURL()}, BossLabBot.class.getClassLoader());
            player = loader.loadClass("Player");
            init = player.getDeclaredMethod("init", Scanner.class);
            turn = player.getDeclaredMethod("turn", Scanner.class);
            init.setAccessible(true);
            turn.setAccessible(true);
        } catch (IOException | ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void init(List<String> lines) {
        try {
            init.invoke(null, new Scanner(String.join("\n", lines)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<String> turn(List<String> lines) {
        try {
            String out = (String) turn.invoke(null, new Scanner(String.join("\n", lines)));
            return new ArrayList<>(Arrays.asList(out.split("\n")));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
