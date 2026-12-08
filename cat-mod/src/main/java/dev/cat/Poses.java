package dev.cat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every pose the mod knows: built in, your own (config/cat-poses.json) and the ones a server with the Cat plugin sends.
 * Also remembers which pose each player is in when the plugin tells us.
 */
public final class Poses {
    /** A player's current pose as told by the server. */
    public record Active(PoseDef def, boolean mounted) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<String, PoseDef> BUILT_IN = new LinkedHashMap<>();
    private static final Map<String, PoseDef> LOCAL = new LinkedHashMap<>();
    private static final Map<String, PoseDef> SERVER = new LinkedHashMap<>();
    /** Poses of other players, set by the plugin. */
    private static final Map<UUID, Active> REMOTE = new ConcurrentHashMap<>();
    /** Render states that should be drawn in a pose (weak, so they vanish after the frame). */
    private static final Map<Object, Active> MARKED = Collections.synchronizedMap(new WeakHashMap<>());

    /** Your own current pose (null = standing). */
    public static volatile PoseDef selfDef;
    public static volatile boolean selfMounted;

    private Poses() {}

    static {
        BUILT_IN.put("sit", build("sit", "Sit", 10f, null, null, v(-36, 0, 0), v(-36, 0, 0), v(-81, 18, 4.5f), v(-81, -18, -4.5f)));
        BUILT_IN.put("lay", lay());
        BUILT_IN.put("cross", build("cross", "Cross-legged", 10f, null, null, v(-25, 15, 5), v(-25, -15, -5), v(-80, 58, 0), v(-80, -58, 0)));
        BUILT_IN.put("knees", build("knees", "Hug knees", 10f, v(12, 0, 0), v(8, 0, 0), v(-85, -25, 0), v(-85, 25, 0), v(-90, 8, 0), v(-90, -8, 0)));
        BUILT_IN.put("relax", build("relax", "Lean back", 10f, v(-8, 0, 0), v(-14, 0, 0), v(15, 0, 40), v(15, 0, -40), v(-70, 22, 0), v(-70, -22, 0)));
    }

    private static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }

    private static PoseDef build(String id, String name, float y, float[] head, float[] body,
                                 float[] ra, float[] la, float[] rl, float[] ll) {
        PoseDef d = new PoseDef(id, name);
        d.y = y;
        d.head = head;
        d.body = body;
        d.rightArm = ra;
        d.leftArm = la;
        d.rightLeg = rl;
        d.leftLeg = ll;
        return d;
    }

    private static PoseDef lay() {
        PoseDef d = new PoseDef("lay", "Lay down");
        d.lay = true;
        return d;
    }

    // ---- lookup ----

    public static PoseDef get(String id) {
        if (id == null) return null;
        String k = id.toLowerCase(Locale.ROOT);
        PoseDef d = SERVER.get(k);
        if (d == null) d = LOCAL.get(k);
        if (d == null) d = BUILT_IN.get(k);
        return d;
    }

    public static boolean isServerPose(String id) {
        return id != null && SERVER.containsKey(id.toLowerCase(Locale.ROOT));
    }

    public static List<String> ids() {
        java.util.TreeSet<String> s = new java.util.TreeSet<>();
        s.addAll(BUILT_IN.keySet());
        s.addAll(LOCAL.keySet());
        s.addAll(SERVER.keySet());
        return new ArrayList<>(s);
    }

    public static void setServerPoses(List<PoseDef> defs) {
        SERVER.clear();
        for (PoseDef d : defs) {
            PoseDef c = d.sanitized();
            if (!c.id.isEmpty()) SERVER.put(c.id, c);
        }
    }

    public static void clearServer() {
        SERVER.clear();
        REMOTE.clear();
        selfDef = null;
        selfMounted = false;
    }

    // ---- editing (used by the /cat config screen) ----

    public static boolean isBuiltIn(String id) {
        return id != null && BUILT_IN.containsKey(id.toLowerCase(Locale.ROOT));
    }

    public static boolean isLocal(String id) {
        return id != null && LOCAL.containsKey(id.toLowerCase(Locale.ROOT));
    }

    /** A copy you can edit without touching the real pose. */
    public static PoseDef copyOf(PoseDef d) {
        return GSON.fromJson(GSON.toJson(d), PoseDef.class);
    }

    /** Saves a pose of your own. Same id as a built-in pose = it replaces that one (until the server sends its own). */
    public static void putLocal(PoseDef d) {
        PoseDef c = d.sanitized();
        if (!c.id.isEmpty()) LOCAL.put(c.id, c);
    }

    /** Removes your own version. A built-in pose with that id comes back. */
    public static void removeLocal(String id) {
        if (id != null) LOCAL.remove(id.toLowerCase(Locale.ROOT));
    }

    public static void saveLocal() {
        try {
            FileData d = new FileData();
            d.poses.addAll(LOCAL.values());
            Files.writeString(file(), GSON.toJson(d));
        } catch (Exception e) {
            System.err.println("[cat] could not write cat-poses.json: " + e);
        }
    }

    // ---- other players ----

    public static void setRemote(UUID id, PoseDef def, boolean mounted) {
        if (def == null) REMOTE.remove(id);
        else REMOTE.put(id, new Active(def, mounted));
    }

    /** What pose should this entity be drawn in right now? Null = normal. */
    public static Active of(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && e == mc.player) {
            PoseDef d = selfDef;
            return d == null ? null : new Active(d, selfMounted);
        }
        Active a = REMOTE.get(e.getUUID());
        if (a != null) return a;
        // no plugin signal: fall back to the crouch-tap signal other Cat users send
        Remote.Kind k = Remote.of(e);
        if (k == Remote.Kind.SIT) return new Active(BUILT_IN.get("sit"), false);
        if (k == Remote.Kind.LAY) return new Active(BUILT_IN.get("lay"), false);
        return null;
    }

    public static void mark(Object renderState, Active a) {
        MARKED.put(renderState, a);
    }

    public static Active marked(Object renderState) {
        return MARKED.get(renderState);
    }

    // ---- your own poses (config/cat-poses.json) ----

    private static class FileData {
        List<PoseDef> poses = new ArrayList<>();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("cat-poses.json");
    }

    public static void loadLocal() {
        LOCAL.clear();
        try {
            Path f = file();
            if (!Files.exists(f)) {
                FileData d = new FileData();
                PoseDef ex = build("lounge", "Lounge", 10f, v(-10, 0, 0), v(-12, 0, 0), v(-60, 15, 0), v(-60, -15, 0), v(-60, 12, 0), v(-60, -12, 0));
                d.poses.add(ex);
                Files.writeString(f, GSON.toJson(d));
            }
            FileData d = GSON.fromJson(Files.readString(f), FileData.class);
            if (d == null || d.poses == null) return;
            for (PoseDef p : d.poses) {
                if (p == null) continue;
                PoseDef c = p.sanitized();
                if (!c.id.isEmpty()) LOCAL.put(c.id, c);
            }
        } catch (Exception e) {
            System.err.println("[cat] could not read cat-poses.json: " + e);
        }
    }

    public static String toJson(PoseDef d) {
        return GSON.toJson(d);
    }

    public static PoseDef fromJson(String json) {
        return GSON.fromJson(json, PoseDef.class);
    }

    public static Gson gson() {
        return GSON;
    }

    /** Used so other classes can see who is currently posing (debug / future UI). */
    public static Set<UUID> remotePlayers() {
        return REMOTE.keySet();
    }
}
