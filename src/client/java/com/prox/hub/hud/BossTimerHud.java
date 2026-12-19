package com.prox.hub.hud;

import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.model.ProxDataState;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BossTimerHud {
    private static final int BASE_HUD_WIDTH = 166;
    private static final int BASE_HUD_HEIGHT = 76;

    private static final int ACCENT_CRIMSON = 0xFFDC2626;
    private static final int BORDER_SUBTLE = 0xFF262B38;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_MUTED = 0xFF9CA3AF;
    private static final int TEXT_GREEN = 0xFF22C55E;
    private static final int TEXT_AMBER = 0xFFF59E0B;
    private static final int TEXT_RED = 0xFFEF4444;

    private static final Set<String> alertedBossKeys = new HashSet<>();

    private BossTimerHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.options.hudHidden) {
                return;
            }
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            if (!cfg.showHud) {
                return;
            }
            renderAt(context, cfg.hudX, cfg.hudY);
        });
    }

    public static int getHudWidth() {
        return Math.round(BASE_HUD_WIDTH * ProxConfigManager.get().hudScale);
    }

    public static int getHudHeight() {
        return Math.round(BASE_HUD_HEIGHT * ProxConfigManager.get().hudScale);
    }

    public static void playBellSound() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSoundManager() != null) {
            client.getSoundManager().play(
                PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 1.2f, 0.85f)
            );
        }
    }

    public static void tickAlerts() {
        long now = System.currentTimeMillis();
        List<ProxDataState.BossTimer> timers = ProxDataState.get().getAllBossTimers();
        for (ProxDataState.BossTimer timer : timers) {
            if (timer.spawnAt == null) {
                alertedBossKeys.remove(timer.key);
                continue;
            }
            if (timer.isReady(now)) {
                if (!alertedBossKeys.contains(timer.key)) {
                    alertedBossKeys.add(timer.key);
                    playBellSound();
                }
            } else {
                alertedBossKeys.remove(timer.key);
            }
        }
    }

    public static void renderAt(DrawContext context, int x, int y) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.textRenderer == null) {
            return;
        }
        TextRenderer tr = client.textRenderer;
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        float scale = Math.max(0.6f, Math.min(2.0f, cfg.hudScale));

        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((float) x, (float) y);
        matrices.scale(scale, scale);

        int hudBgColor = cfg.transparentHud ? 0x660E1015 : 0xE60E1015;
        int rowBgColor = cfg.transparentHud ? 0x44151821 : 0xAA151821;

        context.fill(0, 0, BASE_HUD_WIDTH, BASE_HUD_HEIGHT, hudBgColor);
        context.fill(0, 0, BASE_HUD_WIDTH, 1, BORDER_SUBTLE);
        context.fill(0, BASE_HUD_HEIGHT - 1, BASE_HUD_WIDTH, BASE_HUD_HEIGHT, BORDER_SUBTLE);
        context.fill(0, 0, 1, BASE_HUD_HEIGHT, BORDER_SUBTLE);
        context.fill(BASE_HUD_WIDTH - 1, 0, BASE_HUD_WIDTH, BASE_HUD_HEIGHT, BORDER_SUBTLE);

        context.fill(0, 0, 2, 15, ACCENT_CRIMSON);
        context.drawText(tr, "PROX BOSS TIMER", 6, 4, TEXT_WHITE, true);

        String roomTag = cfg.roomCode;
        if (roomTag != null && !roomTag.isBlank()) {
            if (roomTag.length() > 8) roomTag = roomTag.substring(0, 8);
            int rw = tr.getWidth(roomTag);
            context.drawText(tr, roomTag, BASE_HUD_WIDTH - rw - 5, 4, TEXT_AMBER, false);
        }

        context.fill(4, 15, BASE_HUD_WIDTH - 4, 16, BORDER_SUBTLE);

        long now = System.currentTimeMillis();
        List<ProxDataState.BossTimer> timers = ProxDataState.get().getAllBossTimers();
        int rowY = 19;
        int rowH = 13;

        for (int i = 0; i < timers.size(); i++) {
            ProxDataState.BossTimer timer = timers.get(i);
            int ry = rowY + i * rowH;

            context.fill(4, ry, BASE_HUD_WIDTH - 4, ry + rowH - 1, rowBgColor);
            context.drawText(tr, timer.displayName, 7, ry + 2, TEXT_WHITE, false);

            String statusText;
            int statusColor;
            if (timer.spawnAt == null) {
                statusText = "--:--";
                statusColor = TEXT_MUTED;
            } else {
                long rem = timer.getRemainingMs(now);
                if (rem <= 0L) {
                    statusText = "SPAWN!";
                    statusColor = TEXT_RED;
                } else {
                    long totalSec = rem / 1000L;
                    statusText = String.format("%02d:%02d", totalSec / 60L, totalSec % 60L);
                    statusColor = rem < 300_000L ? TEXT_AMBER : TEXT_GREEN;
                }
            }

            int sw = tr.getWidth(statusText);
            context.drawText(tr, statusText, BASE_HUD_WIDTH - sw - 7, ry + 2, statusColor, true);
        }

        matrices.popMatrix();
    }
}