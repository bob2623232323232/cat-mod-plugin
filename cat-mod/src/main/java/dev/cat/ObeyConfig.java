package dev.cat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved to .minecraft/config/cat.json. */
public final class ObeyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static boolean enabled = true;
    public static boolean pluginChat = true;   // also read chat lines formatted by server plugins
    public static boolean notice = true;       // action bar message when you obey
    public static int cooldownMs = 1500;
    public static int theme = 1;
    public static String prefix = "";          // optional: only obey messages that start with this
    // optional server commands (e.g. "sit", "lay", "stand" from GSit). Empty = use the built-in crouch pose.
    public static String sitCmd = "", layCmd = "", standCmd = "";
    public static List<String> friends = new ArrayList<>();
    public static List<Rule> rules = defaultRules();

    private static class Data {
        boolean enabled = true, pluginChat = true, notice = true;
        int cooldownMs = 1500, theme = 1;
        String prefix = "", sitCmd = "", layCmd = "", standCmd = "";
        List<String> friends = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
    }

    private ObeyConfig() {}

    public static List<Rule> defaultRules() {
        List<Rule> r = new ArrayList<>();
        r.add(new Rule("sit down", Action.SIT, ""));
        r.add(new Rule("sit", Action.SIT, ""));
        r.add(new Rule("lay down", Action.LAY, ""));
        r.add(new Rule("lie down", Action.LAY, ""));
        r.add(new Rule("lay", Action.LAY, ""));
        r.add(new Rule("stand up", Action.STAND, ""));
        r.add(new Rule("get up", Action.STAND, ""));
        r.add(new Rule("stand", Action.STAND, ""));
        return r;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("cat.json");
    }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            Data d = GSON.fromJson(Files.readString(f), Data.class);
            if (d == null) return;
            enabled = d.enabled;
            pluginChat = d.pluginChat;
            notice = d.notice;
            cooldownMs = Math.max(0, d.cooldownMs);
            theme = d.theme;
            prefix = d.prefix == null ? "" : d.prefix;
            sitCmd = d.sitCmd == null ? "" : d.sitCmd;
            layCmd = d.layCmd == null ? "" : d.layCmd;
            standCmd = d.standCmd == null ? "" : d.standCmd;
            friends = d.friends == null ? new ArrayList<>() : d.friends;
            rules = d.rules == null || d.rules.isEmpty() ? defaultRules() : d.rules;
            rules.removeIf(x -> x == null || x.phrase == null || x.action == null);
            // older versions ran /sit and /lay as rules; those are now the built-in Sit / Lay actions
            for (Rule x : rules) {
                if (x.action == Action.COMMAND && x.arg != null) {
                    if (x.arg.equalsIgnoreCase("sit")) { x.action = Action.SIT; x.arg = ""; }
                    else if (x.arg.equalsIgnoreCase("lay")) { x.action = Action.LAY; x.arg = ""; }
                }
            }
        } catch (Exception e) {
            System.err.println("[cat] could not read cat.json: " + e);
        }
    }

    public static void save() {
        try {
            Data d = new Data();
            d.enabled = enabled;
            d.pluginChat = pluginChat;
            d.notice = notice;
            d.cooldownMs = cooldownMs;
            d.theme = theme;
            d.prefix = prefix;
            d.sitCmd = sitCmd;
            d.layCmd = layCmd;
            d.standCmd = standCmd;
            d.friends = friends;
            d.rules = rules;
            Files.writeString(file(), GSON.toJson(d));
        } catch (Exception e) {
            System.err.println("[cat] could not save cat.json: " + e);
        }
    }

    public static boolean isFriend(String name) {
        if (name == null) return false;
        for (String f : friends) if (f.equalsIgnoreCase(name)) return true;
        return false;
    }

    public static void addFriend(String name) {
        name = name.trim();
        if (name.isEmpty() || isFriend(name)) return;
        friends.add(name);
        save();
    }

    public static void removeFriend(String name) {
        friends.removeIf(f -> f.equalsIgnoreCase(name));
        save();
    }
}
