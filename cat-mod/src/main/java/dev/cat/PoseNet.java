package dev.cat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Talks to the Cat server plugin over the plugin channel "cat:pose". Messages are small JSON texts.
 *
 * Server -> you: {"t":"hello","poses":[...]}   the poses this server offers (sent once, when you join)
 *                {"t":"set","uuid":"..","pose":"sit","def":{..},"mounted":true}   a player sits / lies / stands ("pose":"" = stands)
 * You -> server: {"t":"pose","pose":"sit","def":{..}}   you sit (def is included for your own custom poses)
 *                {"t":"pose","pose":""}                 you stand
 */
public final class PoseNet {
    public record PosePayload(byte[] data) implements CustomPacketPayload {
        public static final Type<PosePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("cat", "pose"));
        public static final StreamCodec<FriendlyByteBuf, PosePayload> CODEC = new StreamCodec<>() {
            @Override
            public PosePayload decode(FriendlyByteBuf buf) {
                byte[] b = new byte[buf.readableBytes()];
                buf.readBytes(b);
                return new PosePayload(b);
            }

            @Override
            public void encode(FriendlyByteBuf buf, PosePayload p) {
                buf.writeBytes(p.data);
            }
        };

        @Override
        public Type<PosePayload> type() {
            return TYPE;
        }
    }

    /** True once the server's Cat plugin has said hello. */
    private static volatile boolean serverHasPlugin;

    private PoseNet() {}

    public static boolean active() {
        return serverHasPlugin;
    }

    public static void init() {
        PayloadTypeRegistry.playC2S().register(PosePayload.TYPE, PosePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PosePayload.TYPE, PosePayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(PosePayload.TYPE, (payload, context) -> {
            String text = new String(payload.data(), StandardCharsets.UTF_8);
            context.client().execute(() -> {
                try {
                    handle(JsonParser.parseString(text).getAsJsonObject());
                } catch (Exception e) {
                    System.err.println("[cat] bad pose message: " + e);
                }
            });
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            serverHasPlugin = false;
            Poses.clearServer();
            Obeyer.forgetPose();
        });
    }

    // ---- incoming ----

    private static void handle(JsonObject m) {
        String t = m.has("t") ? m.get("t").getAsString() : "";
        switch (t) {
            case "hello" -> {
                serverHasPlugin = true;
                List<PoseDef> defs = new ArrayList<>();
                if (m.has("poses")) {
                    for (JsonElement e : m.getAsJsonArray("poses")) defs.add(Poses.gson().fromJson(e, PoseDef.class));
                }
                Poses.setServerPoses(defs);
            }
            case "set" -> {
                UUID who = UUID.fromString(m.get("uuid").getAsString());
                String id = m.has("pose") ? m.get("pose").getAsString() : "";
                boolean mounted = m.has("mounted") && m.get("mounted").getAsBoolean();
                PoseDef def = null;
                if (!id.isEmpty()) {
                    if (m.has("def") && m.get("def").isJsonObject()) {
                        def = Poses.gson().fromJson(m.get("def"), PoseDef.class).sanitized();
                        if (def.id.isEmpty()) def.id = id;
                    } else {
                        def = Poses.get(id);
                    }
                }
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && who.equals(mc.player.getUUID())) {
                    Obeyer.fromServer(def, mounted);
                } else {
                    Poses.setRemote(who, def, mounted);
                }
            }
            default -> {
            }
        }
    }

    // ---- outgoing ----

    /** Tells the server how you are posing (null = you stand up). */
    public static void sendPose(PoseDef def) {
        if (!serverHasPlugin || !ClientPlayNetworking.canSend(PosePayload.TYPE)) return;
        JsonObject o = new JsonObject();
        o.addProperty("t", "pose");
        o.addProperty("pose", def == null ? "" : def.id);
        if (def != null && !Poses.isServerPose(def.id)) {
            o.add("def", Poses.gson().toJsonTree(def.sanitized()));
        }
        ClientPlayNetworking.send(new PosePayload(o.toString().getBytes(StandardCharsets.UTF_8)));
    }
}
