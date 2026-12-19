package com.prox.hub.gui;

import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class ProxLockScreen extends Screen {
    private static final int BG_WINDOW = 0xF50E1015;
    private static final int BORDER_SUBTLE = 0xFF262B38;
    private static final int ACCENT_CRIMSON = 0xFFDC2626;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_MUTED = 0xFF9CA3AF;
    private static final int TEXT_GREEN = 0xFF22C55E;
    private static final int TEXT_RED = 0xFFEF4444;
    private static final int TEXT_AMBER = 0xFFF59E0B;

    private static final int PANEL_W = 260;
    private static final int PANEL_H = 152;

    private TextFieldWidget ignField;
    private TextFieldWidget pinField;
    private String statusMessage = "Sesi 24 jam berakhir. Masukkan PIN Discord.";
    private int statusColor = TEXT_AMBER;
    private boolean checking = false;

    public ProxLockScreen() {
        super(Text.literal("PROX HUB - Lock Screen"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int left() {
        return (this.width - PANEL_W) / 2;
    }

    private int top() {
        return (this.height - PANEL_H) / 2;
    }

    @Override
    protected void init() {
        super.init();
        int l = left();
        int t = top();

        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        String defaultIgn = cfg.memberUsername.isBlank() ? getSessionUsername() : cfg.memberUsername;

        ignField = new TextFieldWidget(this.textRenderer, l + 20, t + 56, PANEL_W - 40, 18, Text.literal("IGN Minecraft"));
        ignField.setMaxLength(32);
        ignField.setText(defaultIgn);
        addDrawableChild(ignField);

        pinField = new TextFieldWidget(this.textRenderer, l + 20, t + 92, PANEL_W - 40, 18, Text.literal("PIN"));
        pinField.setMaxLength(8);
        pinField.setPlaceholder(Text.literal("Masukkan PIN..."));
        addDrawableChild(pinField);
        setInitialFocus(pinField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Buka PROX HUB (24 Jam)"), btn -> submitPin())
            .dimensions(l + 20, t + 118, PANEL_W - 40, 20).build());
    }

    private void submitPin() {
        if (checking) return;

        String ign = ignField.getText().trim();
        String pin = pinField.getText().trim();
        if (ign.isEmpty() || pin.isEmpty()) {
            statusMessage = "IGN dan PIN tidak boleh kosong!";
            statusColor = TEXT_RED;
            return;
        }

        checking = true;
        statusMessage = "Memverifikasi PIN ke server...";
        statusColor = TEXT_AMBER;

        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        cfg.memberUsername = ign;
        cfg.memberPin = pin;
        ProxConfigManager.save();

        ProxFirebaseClient.verifyAndBindAccountAsync(ign, pin).thenAccept(ok ->
            MinecraftClient.getInstance().execute(() -> {
                checking = false;
                if (ok) {
                    ProxConfigManager.grantPinSession24Hours();
                    statusMessage = "PIN valid! Sesi aktif 24 jam.";
                    statusColor = TEXT_GREEN;
                    ProxFirebaseClient.pullRoomAsync();
                    ProxFirebaseClient.pullEconomyAsync();
                    MinecraftClient.getInstance().setScreen(new ProxEconomyScreen());
                } else {
                    statusMessage = ProxDataState.get().getAccountStatusMsg();
                    statusColor = TEXT_RED;
                }
            })
        );
    }
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) { // Enter / Numpad Enter
            submitPin();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0x99000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int l = left();
        int t = top();

        context.fill(l, t, l + PANEL_W, t + PANEL_H, BG_WINDOW);
        context.fill(l, t, l + PANEL_W, t + 2, ACCENT_CRIMSON);
        context.fill(l, t + PANEL_H - 1, l + PANEL_W, t + PANEL_H, BORDER_SUBTLE);
        context.fill(l, t, l + 1, t + PANEL_H, BORDER_SUBTLE);
        context.fill(l + PANEL_W - 1, t, l + PANEL_W, t + PANEL_H, BORDER_SUBTLE);

        context.drawText(this.textRenderer, "PROX HUB LOCK", l + 20, t + 14, TEXT_WHITE, true);
        context.drawText(this.textRenderer, statusMessage, l + 20, t + 28, statusColor, false);

        context.drawText(this.textRenderer, "IGN MINECRAFT", l + 20, t + 45, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "PIN DISCORD", l + 20, t + 81, TEXT_MUTED, false);

        super.render(context, mouseX, mouseY, delta);
    }

    private static String getSessionUsername() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null) {
            return client.getSession().getUsername();
        }
        return "Player";
    }
}