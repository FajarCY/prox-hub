package com.prox.hub;

import com.prox.hub.gui.SnipSlotCalculator;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.gui.ProxEconomyScreen;
import com.prox.hub.gui.ProxLockScreen;
import com.prox.hub.hud.BossTimerHud;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class ProxHubClient implements ClientModInitializer {
    private static final int POLL_INTERVAL_TICKS = 200; // 10 seconds
    private static final KeyBinding.Category KEY_CATEGORY =
        KeyBinding.Category.create(Identifier.of("prox-hub", "general"));

    private KeyBinding openHubKey;
    private KeyBinding toggleHudKey;
    private int tickCounter = 0;

    @Override
    public void onInitializeClient() {
        SnipSlotCalculator.register();
        ProxConfigManager.load();
        ProxConfigManager.ProxConfig initCfg = ProxConfigManager.get();
        if (ProxConfigManager.isPinSessionValid() && !initCfg.memberUsername.isBlank()) {
            String role = (initCfg.verifiedRole == null || initCfg.verifiedRole.isBlank()) ? "MEMBER" : initCfg.verifiedRole;
            ProxDataState.get().setAccountAuthState(
                true,
                initCfg.memberUsername,
                role,
                "Sesi aktif (" + ProxConfigManager.getRemainingSessionText() + ")"
            );
        }

        openHubKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.prox-hub.open",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_P,
            KEY_CATEGORY
        ));
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.prox-hub.toggle_hud",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            KEY_CATEGORY
        ));

        BossTimerHud.register();
        registerTickHandler();
        registerCommands();
        registerChatListener();

        // Initial pull on startup
        ProxFirebaseClient.pullRoomAsync();
        ProxFirebaseClient.pullEconomyAsync();
    }

    private void registerTickHandler() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openHubKey.wasPressed()) {
                if (client.currentScreen == null) {
                    if (ProxConfigManager.get().autoConnectFirebase && !ProxConfigManager.isPinSessionValid()) {
                        client.setScreen(new ProxLockScreen());
                    } else {
                        client.setScreen(new ProxEconomyScreen());
                    }
                }
            }

            while (toggleHudKey.wasPressed()) {
                if (client.currentScreen == null) {
                    ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
                    cfg.showHud = !cfg.showHud;
                    ProxConfigManager.save();
                    if (client.player != null) {
                        client.player.sendMessage(
                            Text.literal("§7[PROX] Boss Timer HUD: " + (cfg.showHud ? "§aON" : "§cOFF")),
                            true
                        );
                    }
                }
            }

            BossTimerHud.tickAlerts();

            tickCounter++;
            if (tickCounter >= POLL_INTERVAL_TICKS) {
                tickCounter = 0;
                ProxFirebaseClient.pullRoomAsync();
                ProxFirebaseClient.pullEconomyAsync();
            }
        });
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("prox")
                .then(ClientCommandManager.literal("hud")
                    .executes(ctx -> {
                        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
                        cfg.showHud = !cfg.showHud;
                        ProxConfigManager.save();
                        ctx.getSource().sendFeedback(Text.literal("[PROX] Boss Timer HUD: " + (cfg.showHud ? "VISIBLE" : "HIDDEN")));
                        return 1;
                    }))
                .then(ClientCommandManager.literal("sync")
                    .executes(ctx -> {
                        ctx.getSource().sendFeedback(Text.literal("[PROX] Syncing room " + ProxConfigManager.get().roomCode + "..."));
                        ProxFirebaseClient.pullRoomAsync();
                        ProxFirebaseClient.pullEconomyAsync();
                        return 1;
                    }))
                .then(ClientCommandManager.literal("lock")
                    .executes(ctx -> {
                        ProxConfigManager.clearPinSession();
                        ctx.getSource().sendFeedback(Text.literal("[PROX] Sesi PIN dikunci. Tekan P untuk login ulang."));
                        return 1;
                    }))
                .then(ClientCommandManager.literal("reset")
                    .then(ClientCommandManager.argument("boss", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            builder.suggest("spider");
                            builder.suggest("skeleton");
                            builder.suggest("piglin");
                            builder.suggest("blaze");
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            String arg = StringArgumentType.getString(ctx, "boss");
                            String bossKey = ProxDataState.resolveBossKey(arg);
                            if (bossKey == null) {
                                ctx.getSource().sendError(Text.literal("[PROX] Unknown boss. Use: spider, skeleton, piglin, or blaze."));
                                return 0;
                            }
                            String actor = getActorName();
                            ProxFirebaseClient.pushBossResetAsync(bossKey, actor);
                            ctx.getSource().sendFeedback(Text.literal("[PROX] Reset timer for " + bossKey + " (1h cooldown)."));
                            return 1;
                        })))
            )
        );
    }

    private void registerChatListener() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || message == null) {
                return;
            }
            String lower = message.getString().toLowerCase(Locale.ROOT);
            boolean hasTriggerWord = lower.contains("defeated")
                || lower.contains("slain")
                || lower.contains("dikalahkan")
                || lower.contains("mengalahkan");
            if (!hasTriggerWord) {
                return;
            }

            String matchedBossKey = ProxDataState.resolveBossKey(lower);
            if (matchedBossKey != null) {
                ProxFirebaseClient.pushBossResetAsync(matchedBossKey, getActorName());
            }
        });
    }

    private static String getActorName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null) {
            return client.getSession().getUsername();
        }
        return "Player";
    }
}