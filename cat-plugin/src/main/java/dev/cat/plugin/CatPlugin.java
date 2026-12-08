package dev.cat.plugin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CatPlugin: players who have the Cat mod see how everyone sits, lays and poses.
 *
 * Talks to the mod over the plugin channel "cat:pose" (small JSON messages, see the mod's PoseNet class).
 * Poses are defined in config.yml and sent to every mod user when they join, so adding a pose here needs no mod update.
 * Optionally also seats the player on an invisible seat, so players without the mod see a normal sitting player.
 */
public final class CatPlugin extends JavaPlugin implements Listener, PluginMessageListener, TabExecutor {
    static final String CHANNEL = "cat:pose";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String[] PARTS = {"head", "body", "right-arm", "left-arm", "right-leg", "left-leg"};
    private static final String[] PART_KEYS = {"head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};

    /** Pose definitions from config.yml, already in the JSON shape the mod reads. */
    private final Map<String, JsonObject> poses = new LinkedHashMap<>();
    private final Map<String, String> permissions = new HashMap<>();
    /** Players who have the mod (they registered the channel). */
    private final Set<UUID> modUsers = ConcurrentHashMap.newKeySet();
    /** Who is posing right now. Main thread only. */
    private final Map<UUID, State> states = new LinkedHashMap<>();
    private final Map<UUID, Long> lastRequest = new HashMap<>();

    private static final class State {
        String id;
        JsonObject inlineDef;   // set for poses the player made themselves (not in config.yml)
        boolean lay;
        ArmorStand seat;
        Location anchor;
    }

    // ---- lifecycle ----

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadPoses();
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
        getServer().getPluginManager().registerEvents(this, this);
        for (String c : new String[]{"sit", "lay", "stand", "pose"}) {
            var cmd = getCommand(c);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }
        getServer().getScheduler().runTaskTimer(this, this::checkStates, 5L, 5L);
        // players already online when the plugin loads (e.g. /reload): they registered the channel earlier
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.getListeningPluginChannels().contains(CHANNEL)) welcome(p);
        }
    }

    @Override
    public void onDisable() {
        for (State s : states.values()) {
            if (s.seat != null) s.seat.remove();
        }
        states.clear();
    }

    private void loadPoses() {
        reloadConfig();
        poses.clear();
        permissions.clear();
        ConfigurationSection sec = getConfig().getConfigurationSection("poses");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            String id = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
            if (id.isEmpty()) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("name", s.getString("name", id));
            o.addProperty("lay", s.getBoolean("lay", false));
            o.addProperty("y", s.getDouble("y", 0));
            for (int i = 0; i < PARTS.length; i++) {
                List<Double> l = s.getDoubleList(PARTS[i]);
                if (l.size() >= 3) {
                    JsonArray a = new JsonArray();
                    for (int k = 0; k < 3; k++) a.add(l.get(k));
                    o.add(PART_KEYS[i], a);
                }
            }
            poses.put(id, o);
            String perm = s.getString("permission", "");
            if (perm != null && !perm.isBlank()) permissions.put(id, perm);
        }
    }

    // ---- talking to the mod ----

    private void send(Player p, JsonObject o) {
        if (!p.isOnline()) return;
        try {
            p.sendPluginMessage(this, CHANNEL, o.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            getLogger().fine("could not send to " + p.getName() + ": " + e);
        }
    }

    private JsonObject hello() {
        JsonObject o = new JsonObject();
        o.addProperty("t", "hello");
        JsonArray a = new JsonArray();
        for (JsonObject d : poses.values()) a.add(d);
        o.add("poses", a);
        return o;
    }

    private JsonObject setMsg(UUID who, State s) {
        JsonObject o = new JsonObject();
        o.addProperty("t", "set");
        o.addProperty("uuid", who.toString());
        o.addProperty("pose", s == null ? "" : s.id);
        o.addProperty("mounted", s != null && s.seat != null);
        if (s != null && s.inlineDef != null) o.add("def", s.inlineDef);
        return o;
    }

    private void broadcast(UUID who, State s) {
        JsonObject msg = setMsg(who, s);
        for (UUID u : modUsers) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) send(p, msg);
        }
    }

    /** A player with the mod joined: give them the pose list and show them who is already posing. */
    private void welcome(Player p) {
        modUsers.add(p.getUniqueId());
        send(p, hello());
        for (Map.Entry<UUID, State> e : states.entrySet()) send(p, setMsg(e.getKey(), e.getValue()));
    }

    @EventHandler
    public void onRegister(PlayerRegisterChannelEvent e) {
        if (CHANNEL.equals(e.getChannel())) welcome(e.getPlayer());
    }

    @EventHandler
    public void onUnregister(PlayerUnregisterChannelEvent e) {
        if (CHANNEL.equals(e.getChannel())) modUsers.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        modUsers.remove(id);
        lastRequest.remove(id);
        clear(e.getPlayer(), true);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel) || message.length > 4096) return;
        final String text = new String(message, StandardCharsets.UTF_8);
        getServer().getScheduler().runTask(this, () -> {
            try {
                long now = System.currentTimeMillis();
                Long last = lastRequest.put(player.getUniqueId(), now);
                if (last != null && now - last < 100) return; // simple flood guard
                JsonObject m = JsonParser.parseString(text).getAsJsonObject();
                if (!m.has("t") || !"pose".equals(m.get("t").getAsString())) return;
                String id = m.has("pose") ? m.get("pose").getAsString() : "";
                if (id.isEmpty()) {
                    clear(player, true);
                } else {
                    JsonObject def = m.has("def") && m.get("def").isJsonObject() ? m.getAsJsonObject("def") : null;
                    request(player, id, def);
                }
            } catch (Exception ex) {
                getLogger().fine("bad pose message from " + player.getName() + ": " + ex);
            }
        });
    }

    // ---- poses ----

    private void request(Player p, String rawId, JsonObject clientDef) {
        if (!p.hasPermission("cat.use")) return;
        String id = rawId.toLowerCase(Locale.ROOT);
        JsonObject def = poses.get(id);
        JsonObject inline = null;
        if (def == null && clientDef != null && getConfig().getBoolean("allow-client-poses", true) && p.hasPermission("cat.custom")) {
            inline = clean(clientDef, id);
            def = inline;
        }
        if (def == null) {
            msg(p, "no-pose", "{pose}", rawId);
            clear(p, true);
            return;
        }
        String perm = permissions.get(id);
        if (perm != null && !p.hasPermission(perm)) {
            msg(p, "no-permission");
            clear(p, true);
            return;
        }
        clear(p, false);
        State s = new State();
        s.id = id;
        s.inlineDef = inline;
        s.lay = def.has("lay") && def.get("lay").getAsBoolean();
        s.anchor = p.getLocation().clone();
        if (!s.lay && getConfig().getBoolean("real-seat", true)) seat(p, s);
        states.put(p.getUniqueId(), s);
        broadcast(p.getUniqueId(), s);
        if (s.lay && !modUsers.contains(p.getUniqueId())) msg(p, "lay-hint");
    }

    private void seat(Player p, State s) {
        if (!p.isOnGround() || p.isInsideVehicle()) return;
        try {
            Location loc = p.getLocation().clone();
            loc.setY(loc.getY() + getConfig().getDouble("seat-y-offset", 0.05));
            ArmorStand as = p.getWorld().spawn(loc, ArmorStand.class, a -> {
                a.setInvisible(true);
                a.setMarker(true);
                a.setGravity(false);
                a.setInvulnerable(true);
                a.setSilent(true);
                a.setPersistent(false);
                a.setBasePlate(false);
            });
            if (as.addPassenger(p)) s.seat = as;
            else as.remove();
        } catch (Exception e) {
            getLogger().warning("could not seat " + p.getName() + ": " + e);
        }
    }

    /** Ends a player's pose. {@code notify} tells every mod user (and the player) that they stand again. */
    private void clear(Player p, boolean notify) {
        State s = states.remove(p.getUniqueId());
        if (s == null) {
            if (notify) send(p, setMsg(p.getUniqueId(), null)); // makes the mod drop a pose the server did not accept
            return;
        }
        if (s.seat != null) {
            s.seat.removePassenger(p);
            s.seat.remove();
        }
        if (notify) broadcast(p.getUniqueId(), null);
    }

    private void clearOffline(UUID id) {
        State s = states.remove(id);
        if (s == null) return;
        if (s.seat != null) s.seat.remove();
        broadcast(id, null);
    }

    /** Every few ticks: end poses of players who left, died, got off the seat or walked away. */
    private void checkStates() {
        if (states.isEmpty()) return;
        double max = getConfig().getDouble("stand-up-distance", 0.8);
        for (UUID id : new ArrayList<>(states.keySet())) {
            State s = states.get(id);
            Player p = Bukkit.getPlayer(id);
            if (s == null) continue;
            if (p == null || !p.isOnline() || p.isDead()) {
                clearOffline(id);
                continue;
            }
            boolean over;
            if (s.seat != null) {
                over = !s.seat.isValid() || p.getVehicle() != s.seat;
            } else {
                Location n = p.getLocation();
                over = n.getWorld() != s.anchor.getWorld() || n.distanceSquared(s.anchor) > max * max;
            }
            if (over) clear(p, true);
        }
    }

    /** Copies only what the mod understands from a pose a player sent, with sane limits. */
    private JsonObject clean(JsonObject in, String id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        String name = id;
        if (in.has("name") && in.get("name").isJsonPrimitive()) name = in.get("name").getAsString();
        o.addProperty("name", name.length() > 32 ? name.substring(0, 32) : name);
        o.addProperty("lay", in.has("lay") && in.get("lay").isJsonPrimitive() && in.get("lay").getAsBoolean());
        double y = in.has("y") && in.get("y").isJsonPrimitive() ? in.get("y").getAsDouble() : 0;
        o.addProperty("y", Double.isFinite(y) ? Math.max(-16, Math.min(16, y)) : 0);
        for (String k : PART_KEYS) {
            if (!in.has(k) || !in.get(k).isJsonArray()) continue;
            JsonArray src = in.getAsJsonArray(k);
            if (src.size() < 3) continue;
            JsonArray a = new JsonArray();
            for (int i = 0; i < 3; i++) {
                JsonElement e = src.get(i);
                double v = e.isJsonPrimitive() ? e.getAsDouble() : 0;
                a.add(Double.isFinite(v) ? Math.max(-360, Math.min(360, v)) : 0);
            }
            o.add(k, a);
        }
        return o;
    }

    // ---- commands ----

    private void msg(CommandSender to, String key, String... replace) {
        String m = getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < replace.length; i += 2) m = m.replace(replace[i], replace[i + 1]);
        Component c = LEGACY.deserialize(m);
        to.sendMessage(c);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("pose") && args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("cat.admin")) return true;
            loadPoses();
            JsonObject h = hello();
            for (UUID u : modUsers) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) send(p, h);
            }
            msg(sender, "reloaded");
            return true;
        }
        if (name.equals("pose") && (args.length == 0 || args[0].equalsIgnoreCase("list"))) {
            msg(sender, "list", "{poses}", String.join(", ", poses.keySet()));
            return true;
        }
        if (!(sender instanceof Player p)) {
            msg(sender, "players-only");
            return true;
        }
        if (!p.hasPermission("cat.use")) return true;
        switch (name) {
            case "sit" -> request(p, args.length > 0 ? args[0] : getConfig().getString("default-sit", "sit"), null);
            case "lay" -> request(p, "lay", null);
            case "stand" -> clear(p, true);
            default -> request(p, args[0], null);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName().toLowerCase(Locale.ROOT);
        if (args.length != 1 || !(n.equals("pose") || n.equals("sit"))) return out;
        String start = args[0].toLowerCase(Locale.ROOT);
        List<String> all = new ArrayList<>(poses.keySet());
        if (n.equals("pose")) {
            all.add("list");
            if (sender.hasPermission("cat.admin")) all.add("reload");
        }
        for (String s : all) if (s.startsWith(start)) out.add(s);
        return out;
    }
}
