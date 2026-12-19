package com.prox.hub.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProxUserRegScreen extends Screen {
    public record PersonalItem(String name, double buyPrice, double sellPrice) {}

    private final Screen parent;
    private final String ownerIgn;
    private final List<PersonalItem> items = new ArrayList<>();

    private TextFieldWidget searchField;
    private TextFieldWidget itemNameField;
    private TextFieldWidget buyPriceField;
    private TextFieldWidget sellPriceField;

    private String statusText = "Memuat regulasi pribadi...";
    private int scrollOffset = 0;

    public ProxUserRegScreen(Screen parent) {
        super(Text.literal("Regulasi Pribadi"));
        this.parent = parent;
        MinecraftClient mc = MinecraftClient.getInstance();
        String ign = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "Player";
        String verified = ProxDataState.get().getVerifiedAccountName();
        this.ownerIgn = (verified != null && !verified.isBlank()) ? verified : ign;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;

        // Baris 1: Search Filter
        searchField = new TextFieldWidget(this.textRenderer, left, 38, panelW - 96, 18, Text.literal("Cari barang"));
        searchField.setPlaceholder(Text.literal("Cari barang pribadi..."));
        searchField.setChangedListener(s -> scrollOffset = 0);
        this.addDrawableChild(searchField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> loadFromCloud())
            .dimensions(left + panelW - 90, 38, 90, 18).build());

        // Baris 2: Form Tambah / Update Item
        int fieldW = (panelW - 86) / 3;
        itemNameField = new TextFieldWidget(this.textRenderer, left, 62, fieldW + 20, 18, Text.literal("Nama"));
        itemNameField.setPlaceholder(Text.literal("Nama Item"));
        this.addDrawableChild(itemNameField);

        buyPriceField = new TextFieldWidget(this.textRenderer, left + fieldW + 24, 62, fieldW - 10, 18, Text.literal("Beli"));
        buyPriceField.setPlaceholder(Text.literal("Harga Beli"));
        this.addDrawableChild(buyPriceField);

        sellPriceField = new TextFieldWidget(this.textRenderer, left + fieldW * 2 + 18, 62, fieldW - 10, 18, Text.literal("Jual"));
        sellPriceField.setPlaceholder(Text.literal("Harga Jual"));
        this.addDrawableChild(sellPriceField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Tambah"), b -> addOrUpdateItem())
            .dimensions(left + panelW - 72, 62, 72, 18).build());

        // Tombol Bawah
        int bottomY = this.height - 28;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Kembali"), b -> this.client.setScreen(parent))
            .dimensions(left, bottomY, 80, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("▲"), b -> scrollOffset = Math.max(0, scrollOffset - 1))
            .dimensions(centerX - 24, bottomY, 22, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("▼"), b -> scrollOffset++)
            .dimensions(centerX + 2, bottomY, 22, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Simpan ke Cloud"), b -> saveToCloud())
            .dimensions(left + panelW - 110, bottomY, 110, 20).build());

        if (items.isEmpty()) {
            loadFromCloud();
        }
    }

    private void addOrUpdateItem() {
        String name = itemNameField.getText().trim();
        if (name.isEmpty()) {
            statusText = "Nama item wajib diisi.";
            return;
        }
        double buy = parseDoubleSafe(buyPriceField.getText());
        double sell = parseDoubleSafe(sellPriceField.getText());

        items.removeIf(it -> it.name().equalsIgnoreCase(name));
        items.add(new PersonalItem(name, buy, sell));
        itemNameField.setText("");
        buyPriceField.setText("");
        sellPriceField.setText("");
        saveToCloud();
    }

    private void loadFromCloud() {
        statusText = "Memuat data dari server...";
        ProxFirebaseClient.fetchUserRegulationAsync(ownerIgn).thenAccept(obj -> {
            if (this.client == null) return;
            this.client.execute(() -> {
                items.clear();
                if (obj.has("items") && obj.get("items").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("items")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject it = el.getAsJsonObject();
                        String name = it.has("name") ? it.get("name").getAsString() : "";
                        double buy = it.has("buyPrice") ? it.get("buyPrice").getAsDouble() : 0;
                        double sell = it.has("sellPrice") ? it.get("sellPrice").getAsDouble() : 0;
                        if (!name.isBlank()) items.add(new PersonalItem(name, buy, sell));
                    }
                }
                statusText = "Loaded (" + items.size() + " item) • " + ownerIgn;
            });
        });
    }

    private void saveToCloud() {
        JsonArray arr = new JsonArray();
        for (PersonalItem it : items) {
            JsonObject o = new JsonObject();
            o.addProperty("name", it.name());
            o.addProperty("buyPrice", it.buyPrice());
            o.addProperty("sellPrice", it.sellPrice());
            arr.add(o);
        }
        statusText = "Menyimpan ke cloud...";
        ProxFirebaseClient.pushUserRegulationAsync(ownerIgn, arr).thenAccept(ok -> {
            if (this.client == null) return;
            this.client.execute(() -> {
                statusText = ok ? "Tersimpan (" + items.size() + " item) • " + ownerIgn : "Gagal menyimpan ke server. Cek koneksi/log.";
            });
        });
    }

    private double parseDoubleSafe(String s) {
        try {
            return Double.parseDouble(s.trim().replace(",", "."));
        } catch (Exception e) {
            return 0.0;
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx, mouseX, mouseY, delta);
        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;

        ctx.drawCenteredTextWithShadow(this.textRenderer, "REGULASI PRIBADI • " + ownerIgn, centerX, 12, 0xFFE58A);
        ctx.drawCenteredTextWithShadow(this.textRenderer, statusText, centerX, 24, 0xAAAAAA);

        int listTop = 90;
        int listBottom = this.height - 36;
        ctx.fill(left, listTop, left + panelW, listBottom, 0x880F141E);

        String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<PersonalItem> filtered = items.stream()
            .filter(it -> q.isEmpty() || it.name().toLowerCase(Locale.ROOT).contains(q))
            .toList();

        int rowH = 16;
        int maxRows = Math.max(1, (listBottom - listTop - 20) / rowH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, filtered.size() - maxRows)));

        ctx.drawTextWithShadow(this.textRenderer, "Item", left + 8, listTop + 5, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Beli", left + panelW - 150, listTop + 5, 0x88CCFF);
        ctx.drawTextWithShadow(this.textRenderer, "Jual", left + panelW - 75, listTop + 5, 0x88FFAA);

        int y = listTop + 20;
        for (int i = scrollOffset; i < filtered.size() && (i - scrollOffset) < maxRows; i++) {
            PersonalItem it = filtered.get(i);
            ctx.drawTextWithShadow(this.textRenderer, it.name(), left + 8, y, 0xEEEEEE);
            ctx.drawTextWithShadow(this.textRenderer, String.format("V$%.1f", it.buyPrice()), left + panelW - 150, y, 0xAADDFF);
            ctx.drawTextWithShadow(this.textRenderer, String.format("V$%.1f", it.sellPrice()), left + panelW - 75, y, 0xAAFFBB);
            y += rowH;
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}