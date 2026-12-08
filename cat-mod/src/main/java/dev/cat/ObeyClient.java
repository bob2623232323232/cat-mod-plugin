package dev.cat;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Obey: pick friends, and when they say sit / lay down / jump ... in chat, you do it. Open the panel with O. */
public class ObeyClient implements ClientModInitializer {
    public static KeyMapping OPEN;

    @Override
    public void onInitializeClient() {
        ObeyConfig.load();
        Theme.apply(ObeyConfig.theme);
        Poses.loadLocal();
        PoseNet.init();

        OPEN = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.cat.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyMapping.Category.MISC));

        // Normal chat: the sender is known for sure.
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> {
            String text = signed != null ? signed.signedContent() : message.getString();
            if (sender != null) {
                Obeyer.onPlayerChat(sender.name(), text);
            } else {
                Obeyer.onGameLine(message.getString());
            }
            return true;
        });

        // Chat formatted by server plugins arrives as a system line.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay) Obeyer.onGameLine(message.getString());
            return true;
        });

        // /sit, /lay and /stand work on any server, because the mod handles them itself.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("sit").executes(ctx -> {
                Obeyer.pose(Action.SIT);
                return 1;
            }));
            dispatcher.register(ClientCommandManager.literal("lay").executes(ctx -> {
                Obeyer.pose(Action.LAY);
                return 1;
            }));
            dispatcher.register(ClientCommandManager.literal("stand").executes(ctx -> {
                Obeyer.pose(Action.STAND);
                return 1;
            }));
            // /cat config opens the pose editor
            dispatcher.register(ClientCommandManager.literal("cat")
                    .executes(ctx -> {
                        openPoseScreen();
                        return 1;
                    })
                    .then(ClientCommandManager.literal("config").executes(ctx -> {
                        openPoseScreen();
                        return 1;
                    })));
            // /pose <name> | /pose list | /pose reload
            dispatcher.register(ClientCommandManager.literal("pose")
                    .executes(ctx -> {
                        ctx.getSource().sendFeedback(Component.literal("Cat poses: " + String.join(", ", Poses.ids())));
                        return 1;
                    })
                    .then(ClientCommandManager.literal("reload").executes(ctx -> {
                        Poses.loadLocal();
                        ctx.getSource().sendFeedback(Component.literal("Cat: reloaded cat-poses.json"));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("list").executes(ctx -> {
                        ctx.getSource().sendFeedback(Component.literal("Cat poses: " + String.join(", ", Poses.ids())));
                        return 1;
                    }))
                    .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Poses.ids(), b))
                            .executes(ctx -> {
                                String n = StringArgumentType.getString(ctx, "name");
                                if (!Obeyer.poseById(n)) {
                                    ctx.getSource().sendFeedback(Component.literal("Cat: no pose called " + n + " (try /pose list)"));
                                }
                                return 1;
                            })));
        });

        ClientTickEvents.START_CLIENT_TICK.register(Obeyer::tick);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Remote.tick(mc);
            while (OPEN.consumeClick()) {
                mc.setScreen(new ObeyScreen(mc.screen));
            }
        });
    }

    /** Opens the pose editor on the next frame (the chat screen is still closing when a command runs). */
    private static void openPoseScreen() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new PoseScreen(null)));
    }
}
