package dev.cat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads chat, decides if a picked friend gave an order, and carries it out. */
public final class Obeyer {
    /** Shown in the footer of the screen. */
    public static String last = "Nothing yet";

    private static long lastRun;
    /** Read by the mixins: true while the built-in sit / lay pose is active. */
    public static volatile boolean sitHold, layHold;
    private static boolean wasSneak;
    private static int signalT, signalTaps;
    private static int standTap;

    private Obeyer() {}

    // ---- chat in ----

    /** A normal player chat message (the sender is known for sure). */
    public static void onPlayerChat(String sender, String text) {
        if (sender == null || text == null) return;
        handle(sender, text);
    }

    /** A system line. Plugins format chat this way ("[VIP] Alex: sit"), so look for a picked friend's name. */
    public static void onGameLine(String line) {
        if (!ObeyConfig.enabled || !ObeyConfig.pluginChat || line == null) return;
        for (String friend : new ArrayList<>(ObeyConfig.friends)) {
            String msg = messageFrom(line, friend);
            if (msg != null) {
                handle(friend, msg);
                return;
            }
        }
    }

    /**
     * Returns what {@code name} said if the line looks like "name: text", "[Rank] name > text", "<name> text",
     * "name whispers: text" or "[name -> me] text". Anything between the start and the name must be a tag or
     * a symbol, so somebody else typing "Alex: sit" in their own message is not mistaken for Alex.
     */
    static String messageFrom(String line, String name) {
        String n = Pattern.quote(name);
        Pattern chat = Pattern.compile("^(?:(?:\\[[^\\]]{1,24}\\]|\\([^)]{1,24}\\)|[^\\w\\s]{1,3})\\s*)*" + n
                + "(?![A-Za-z0-9_])\\s*(?:>|:|\u00bb|\u203a|->|\\||whispers(?: to you)?\\s*:?)\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        Matcher m = chat.matcher(line);
        if (m.find()) return m.group(1);
        Pattern dm = Pattern.compile("^\\[\\s*" + n + "\\s*(?:->|\u2192|>)\\s*(?:me|you)\\s*\\]\\s*:?\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        m = dm.matcher(line);
        return m.find() ? m.group(1) : null;
    }

    private static void handle(String sender, String text) {
        Minecraft mc = Minecraft.getInstance();
        if (!ObeyConfig.enabled || mc.player == null || !ObeyConfig.isFriend(sender)) return;
        if (sender.equalsIgnoreCase(mc.player.getName().getString())) return;

        String t = text.trim();
        String prefix = ObeyConfig.prefix == null ? "" : ObeyConfig.prefix.trim();
        if (!prefix.isEmpty()) {
            if (!t.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) return;
            t = t.substring(prefix.length());
        }
        Rule rule = find(t);
        if (rule == null) return;

        long now = System.currentTimeMillis();
        if (now - lastRun < ObeyConfig.cooldownMs) return;
        lastRun = now;

        final Rule r = rule;
        mc.execute(() -> {
            run(r, sender);
            last = sender + " said \"" + r.phrase + "\" -> " + describe(r);
            if (ObeyConfig.notice && mc.player != null) {
                mc.player.displayClientMessage(Component.literal("Cat: " + sender + " said " + r.phrase + " (" + describe(r) + ")"), true);
            }
        });
    }

    private static String norm(String s) {
        return " " + s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
    }

    /** Longest matching phrase wins, so "stand up" beats "up". */
    private static Rule find(String text) {
        String n = norm(text);
        List<Rule> sorted = new ArrayList<>(ObeyConfig.rules);
        sorted.sort(Comparator.comparingInt((Rule r) -> -r.phrase.length()));
        for (Rule r : sorted) {
            if (!r.on || r.phrase.isBlank()) continue;
            if (n.contains(norm(r.phrase))) return r;
        }
        return null;
    }

    public static String describe(Rule r) {
        return switch (r.action) {
            case COMMAND -> "/" + stripSlash(r.arg);
            case POSE -> "pose " + r.arg;
            case SAY -> "say " + r.arg;
            default -> r.action.label.toLowerCase(Locale.ROOT);
        };
    }

    private static String stripSlash(String s) {
        s = s == null ? "" : s.trim();
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    // ---- doing it ----

    private static boolean send(LocalPlayer p, String cmd) {
        String c = stripSlash(cmd);
        if (c.isEmpty()) return false;
        p.connection.sendCommand(c);
        return true;
    }

    /** Used by the /sit, /lay and /stand commands the mod adds itself: always the built-in pose, never a server command. */
    public static void pose(Action a) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        switch (a) {
            case SIT -> startPose(Poses.get("sit"));
            case LAY -> startPose(Poses.get("lay"));
            default -> {
                stopPose(p);
                standTap = 3;
            }
        }
    }

    /** /pose <id>, or a "Pose" rule. Returns false if there is no pose with that name. */
    public static boolean poseById(String id) {
        PoseDef d = Poses.get(id == null ? "" : id.trim());
        if (d == null) return false;
        startPose(d);
        return true;
    }

    /** The Cat server plugin told us our own pose (it started it, ended it, or confirmed ours). */
    public static void fromServer(PoseDef def, boolean mounted) {
        Poses.selfMounted = mounted;
        if (def == null) {
            sitHold = false;
            layHold = false;
            Poses.selfDef = null;
        } else {
            sitHold = !def.lay;
            layHold = def.lay;
            Poses.selfDef = def;
        }
    }

    /** Forget everything locally (left the server). */
    public static void forgetPose() {
        sitHold = false;
        layHold = false;
        Poses.selfDef = null;
        Poses.selfMounted = false;
    }

    /** Runs a rule right now. The Test button uses this too. */
    public static void run(Rule r, String who) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        switch (r.action) {
            case SIT -> {
                stopPose(p);
                if (!send(p, ObeyConfig.sitCmd)) startPose(Poses.get("sit"));
            }
            case LAY -> {
                stopPose(p);
                if (!send(p, ObeyConfig.layCmd)) startPose(Poses.get("lay"));
            }
            case POSE -> {
                if (!poseById(r.arg)) mc.player.displayClientMessage(Component.literal("Cat: no pose called " + r.arg), true);
            }
            case STAND -> {
                stopPose(p);
                if (!send(p, ObeyConfig.standCmd)) standTap = 3; // a quick tap of sneak gets you up from plugin sits
            }
            case COMMAND -> send(p, r.arg);
            case SAY -> {
                String s = r.arg == null ? "" : r.arg.trim();
                if (s.startsWith("/")) p.connection.sendCommand(stripSlash(s));
                else if (!s.isEmpty()) p.connection.sendChat(s);
            }
        }
    }

    /**
     * Starts a pose. With the Cat plugin on the server the pose is sent to it and everyone with the mod sees it.
     * Without the plugin, the crouch-tap signal other Cat users read is used (1 tap = sit, 2 taps = lay).
     */
    private static void startPose(PoseDef d) {
        if (d == null) return;
        sitHold = !d.lay;
        layHold = d.lay;
        Poses.selfDef = d;
        Poses.selfMounted = false;
        signalTaps = d.lay ? 2 : 1;
        signalT = 0;
        PoseNet.sendPose(d);
    }

    private static boolean signalSneak() {
        int t = signalT++;
        if (t < 2) return false;
        int k = t - 2;
        if (k < signalTaps * 4) return (k % 4) < 2;
        return true;
    }

    private static void stopPose(LocalPlayer p) {
        boolean was = sitHold || layHold;
        sitHold = false;
        layHold = false;
        Poses.selfDef = null;
        Poses.selfMounted = false;
        if (was) PoseNet.sendPose(null);
    }

    /** Called at the start of every client tick: holds crouch for the built-in sit / lay poses. */
    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) {
            sitHold = layHold = wasSneak = false;
            Poses.selfDef = null;
            standTap = 0;
            return;
        }
        boolean sneak = false;
        if (sitHold || layHold) {
            // the pose ends when you press a movement key yourself
            if (mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown()
                    || mc.options.keyRight.isDown() || mc.options.keyJump.isDown()) {
                stopPose(p);
            } else {
                sneak = !PoseNet.active() && signalSneak();
            }
        }
        if (standTap > 0) {
            sneak = true;
            standTap--;
        }
        if (sneak || wasSneak) {
            mc.options.keyShift.setDown(sneak);
            wasSneak = sneak;
        }
    }
}
