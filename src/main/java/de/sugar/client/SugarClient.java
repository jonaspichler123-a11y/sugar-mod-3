package de.sugar.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SugarClient implements ClientModInitializer {
    public static final String ID = "sugarclient";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    public static Config config;

    @Override
    public void onInitializeClient() {
        config = Config.load();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        KeyMapping open = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.sugarclient.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        boolean[] intro = {false};
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) ->
                intro[0] = !config.introSeen && !mc.hasSingleplayerServer());
        KeyMapping next = key("next", category);
        KeyMapping previous = key("previous", category);
        KeyMapping pause = key("pause", category);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (next.consumeClick()) Lyrics.control("TrySkipNextAsync");
            while (previous.consumeClick()) Lyrics.control("TrySkipPreviousAsync");
            while (pause.consumeClick()) Lyrics.control("TryTogglePlayPauseAsync");
            // Warten, bis Ladebildschirm weg ist
            if (intro[0] && mc.player != null && mc.screen == null) {
                intro[0] = false;
                config.introSeen = true;
                config.save();
                mc.setScreen(new IntroScreen());
            }
            while (open.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new SugarScreen());
            }
        });

        ClientSendMessageEvents.COMMAND.register(command -> {
            Chats.sent(command);
            Scanner.command(command);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof SugarScreen || screen instanceof IntroScreen) return;
            int[] ticks = {0};
            ScreenEvents.afterTick(screen).register(s -> {
                if (++ticks[0] % 10 == 0) Scanner.scan(s);
            });
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) Chats.receive(message.getString());
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) ->
                Chats.receive(message.getString()));

        FabricLoader.getInstance().getModContainer(ID).ifPresent(mod ->
                ResourceManagerHelper.registerBuiltinResourcePack(
                        Identifier.fromNamespaceAndPath(ID, "antileak"), mod,
                        Component.literal("Sugar Anti-Leak"), ResourcePackActivationType.NORMAL));

        Hud.register();
        Lyrics.start();
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && entity instanceof Player) Lyrics.attack(entity);
            return InteractionResult.PASS;
        });
    }

    private static KeyMapping key(String name, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.sugarclient." + name,
                InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
    }
}
