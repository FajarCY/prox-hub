package com.prox.hub.gui;

import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.hud.BossTimerHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.Locale;

public class HudDragScreen extends Screen {
    private final Screen parent;
    private boolean dragging = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public HudDragScreen(Screen parent) {
        super(Text.literal("Atur Posisi & Ukuran HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        int centerX = this.width / 2;
        int bottomY = this.height - 32;

        addDrawableChild(ButtonWidget.builder(Text.literal("- Perkecil"), btn -> adjustScale(-0.1f))
            .dimensions(centerX - 188, bottomY, 64, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("1.0x"), btn -> {
            ProxConfigManager.get().hudScale = 1.0f;
            clampHudPosition();
            ProxConfigManager.save();
        }).dimensions(centerX - 120, bottomY, 44, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("+ Perbesar"), btn -> adjustScale(0.1f))
            .dimensions(centerX - 72, bottomY, 66, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Reset Posisi"), btn -> {
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            cfg.hudX = 8;
            cfg.hudY = 8;
            cfg.hudScale = 1.0f;
            ProxConfigManager.save();
        }).dimensions(centerX - 2, bottomY, 88, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Selesai & Simpan"), btn -> close())
            .dimensions(centerX + 90, bottomY, 102, 20).build());
    }

    private void adjustScale(float delta) {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        float next = Math.round((cfg.hudScale + delta) * 10f) / 10f;
        cfg.hudScale = Math.max(0.6f, Math.min(2.0f, next));
        clampHudPosition();
        ProxConfigManager.save();
    }

    private void clampHudPosition() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        int maxX = Math.max(0, this.width - BossTimerHud.getHudWidth());
        int maxY = Math.max(0, this.height - BossTimerHud.getHudHeight());
        cfg.hudX = Math.max(0, Math.min(maxX, cfg.hudX));
        cfg.hudY = Math.max(0, Math.min(maxY, cfg.hudY));
    }

    @Override
    public void close() {
        ProxConfigManager.save();
        MinecraftClient.getInstance().setScreen(this.parent);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        if (click.button() == 0) {
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            int w = BossTimerHud.getHudWidth();
            int h = BossTimerHud.getHudHeight();
            if (mouseX >= cfg.hudX && mouseX <= cfg.hudX + w
                && mouseY >= cfg.hudY && mouseY <= cfg.hudY + h) {
                this.dragging = true;
                this.dragOffsetX = (int) mouseX - cfg.hudX;
                this.dragOffsetY = (int) mouseY - cfg.hudY;
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (this.dragging && click.button() == 0) {
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            int maxX = Math.max(0, this.width - BossTimerHud.getHudWidth());
            int maxY = Math.max(0, this.height - BossTimerHud.getHudHeight());
            cfg.hudX = Math.max(0, Math.min(maxX, (int) click.x() - this.dragOffsetX));
            cfg.hudY = Math.max(0, Math.min(maxY, (int) click.y() - this.dragOffsetY));
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0 && this.dragging) {
            this.dragging = false;
            ProxConfigManager.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount > 0) {
            adjustScale(0.1f);
            return true;
        } else if (verticalAmount < 0) {
            adjustScale(-0.1f);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0x77000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();

        BossTimerHud.renderAt(context, cfg.hudX, cfg.hudY);

        int w = BossTimerHud.getHudWidth();
        int h = BossTimerHud.getHudHeight();
        context.fill(cfg.hudX - 1, cfg.hudY - 1, cfg.hudX + w + 1, cfg.hudY, 0xFF22C55E);
        context.fill(cfg.hudX - 1, cfg.hudY + h, cfg.hudX + w + 1, cfg.hudY + h + 1, 0xFF22C55E);
        context.fill(cfg.hudX - 1, cfg.hudY, cfg.hudX, cfg.hudY + h, 0xFF22C55E);
        context.fill(cfg.hudX + w, cfg.hudY, cfg.hudX + w + 1, cfg.hudY + h, 0xFF22C55E);

        String scaleStr = String.format(Locale.US, "%.1fx", cfg.hudScale);
        context.drawCenteredTextWithShadow(
            this.textRenderer,
            "Seret kotak HUD untuk geser | Scroll Mouse / tombol +/- untuk skala (" + scaleStr + ")",
            this.width / 2,
            16,
            0xFFFFFFFF
        );
        context.drawCenteredTextWithShadow(
            this.textRenderer,
            "Posisi: X=" + cfg.hudX + ", Y=" + cfg.hudY + " | Skala: " + scaleStr,
            this.width / 2,
            28,
            0xFF22C55E
        );
    }
}