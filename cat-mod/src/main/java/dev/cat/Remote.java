package dev.cat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lets everyone who has the mod see each other sit and lay, on any server.
 *
 * The server only passes on whether a player is crouching, so the mod sends a tiny signal with it:
 * a short crouch-tap pattern before the pose (1 tap + hold = sit, 2 taps + hold = lay). Other players who have the mod watch
 * the crouch state of everyone nearby, spot that pattern, and draw that player sitting or lying while they stay still.
 * Players without the mod just see a normal crouch.
 */
public final class Remote {
    public enum Kind { NONE, SIT, LAY }

    private static final class Track {
        boolean crouching, seen;
        int onStart, lastFall = -100, rises;
        double ax, az;
        Kind kind = Kind.NONE;
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    private static int now;

    private Remote() {}

    public static Kind of(Entity e) {
        Track t = TRACKS.get(e.getUUID());
        return t == null ? Kind.NONE : t.kind;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            TRACKS.clear();
            return;
        }
        now++;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p == mc.player) continue;
            Track t = TRACKS.computeIfAbsent(p.getUUID(), k -> new Track());
            t.seen = true;
            update(t, p);
        }
        TRACKS.values().removeIf(t -> {
            boolean keep = t.seen;
            t.seen = false;
            return !keep;
        });
    }

    private static void update(Track t, AbstractClientPlayer p) {
        boolean c = p.isCrouching();
        if (c && !t.crouching) {
            // crouch pressed: part of a tap pattern if the last release was just a moment ago
            t.rises = (now - t.lastFall <= 4) ? t.rises + 1 : 1;
            t.onStart = now;
            t.ax = p.getX();
            t.az = p.getZ();
        } else if (!c && t.crouching) {
            if (t.kind != Kind.NONE) {
                t.kind = Kind.NONE;
                t.rises = 0;
            } else if (now - t.onStart > 3) {
                t.rises = 0; // a long press is not a tap
            }
            t.lastFall = now;
        }
        t.crouching = c;
        if (!c) return;

        double dx = p.getX() - t.ax, dz = p.getZ() - t.az;
        double d2 = dx * dx + dz * dz;
        if (t.kind == Kind.NONE) {
            if (d2 > 0.04) {
                t.rises = 0;
                t.ax = p.getX();
                t.az = p.getZ();
            } else if (now - t.onStart >= 6 && (t.rises == 2 || t.rises == 3)) {
                t.kind = t.rises == 2 ? Kind.SIT : Kind.LAY;
            }
        } else if (d2 > 0.25) {
            t.kind = Kind.NONE;
            t.rises = 0;
        }
    }
}
