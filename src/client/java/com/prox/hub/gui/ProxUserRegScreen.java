package com.prox.hub.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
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

    private static final int ROW_H = 18;
    private static final int HEADER_H = 20;

    private final Screen parent;
    private final String ownerIgn;
    private final List<PersonalItem> items = new ArrayList<>();

    private TextFieldWidget searchField;
    private TextFieldWidget itemNameField;
    private TextFieldWidget buyPriceField;
    private TextFieldWidget sellPriceField;

    private String statusText = "Memuat regulasi pribadi...";
    private int scrollOffset = 0;
    private String selectedItemName = null;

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

        // Baris 1: Search Filter + Salin PROX + Refresh
        searchField = new TextFieldWidget(this.textRenderer, left, 38, panelW - 156, 18, Text.literal("Cari barang"));
        searchField.setPlaceholder(Text.literal("Cari barang pribadi..."));
        searchField.setChangedListener(s -> scrollOffset = 0);
        this.addDrawableChild(searchField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Salin PROX"), b -> copyMissingFromProx())
            .dimensions(left + panelW - 150, 38, 76, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> loadFromCloud())
            .dimensions(left + panelW - 70, 38, 70, 18).build());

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
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Kembali"), b -> {
            if (this.client != null) this.client.setScreen(parent);
        }).dimensions(left, bottomY, 74, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Hapus Item"), b -> deleteSelectedItem())
            .dimensions(left + 80, bottomY, 82, 20).build());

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

    private List<PersonalItem> getFilteredItems() {
        String q = (searchField != null ? searchField.getText() : "").trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return items;
        return items.stream()
            .filter(it -> it.name().toLowerCase(Locale.ROOT).contains(q))
            .toList();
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
        selectedItemName = name;
        itemNameField.setText("");
        buyPriceField.setText("");
        sellPriceField.setText("");
        saveToCloud();
    }

    private void deleteSelectedItem() {
        if (selectedItemName == null || selectedItemName.isBlank()) {
            statusText = "Pilih item dulu (atau klik [X] di kanan baris).";
            return;
        }
        deleteItemByName(selectedItemName);
    }

    private void deleteItemByName(String name) {
        boolean removed = items.removeIf(it -> it.name().equalsIgnoreCase(name));
        if (!removed) return;
        if (name.equalsIgnoreCase(selectedItemName)) {
            selectedItemName = null;
        }
        saveToCloud();
    }

    private void copyMissingFromProx() {
        int added = 0;
        for (ProxDataState.MarketItem p : ProxDataState.get().getProxRegulationItems()) {
            boolean exists = items.stream().anyMatch(it -> it.name().equalsIgnoreCase(p.name));
            if (!exists) {
                items.add(new PersonalItem(p.name, p.buyPrice, p.sellPrice));
                added++;
            }
        }
        if (added > 0) {
            saveToCloud();
            statusText = "Auto-salin " + added + " item dari PROX • menyimpan...";
        } else {
            statusText = "Semua item PROX sudah ada di daftar pribadi.";
        }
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
                if (items.isEmpty()) {
                    copyMissingFromProx();
                } else {
                    statusText = "Loaded (" + items.size() + " item) • " + ownerIgn;
                }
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
                statusText = ok
                    ? "Tersimpan (" + items.size() + " item) • " + ownerIgn
                    : "Gagal menyimpan ke server. Cek koneksi/log.";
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
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        if (click.button() == 0) {
            int centerX = this.width / 2;
            int panelW = Math.min(460, this.width - 24);
            int left = centerX - panelW / 2;
            int listTop = 90;
            int listBottom = this.height - 36;
            int rowStartY = listTop + HEADER_H;

            if (mouseX >= left && mouseX <= left + panelW && mouseY >= rowStartY && mouseY < listBottom) {
                List<PersonalItem> filtered = getFilteredItems();
                int maxRows = Math.max(1, (listBottom - listTop - HEADER_H) / ROW_H);
                int rowIdx = (int) ((mouseY - rowStartY) / ROW_H);
                int idx = scrollOffset + rowIdx;
                if (rowIdx >= 0 && rowIdx < maxRows && idx >= 0 && idx < filtered.size()) {
                    PersonalItem clicked = filtered.get(idx);
                    int delLeft = left + panelW - 28;
                    if (mouseX >= delLeft && mouseX <= left + panelW - 4) {
                        deleteItemByName(clicked.name());
                        return true;
                    }
                    selectedItemName = clicked.name();
                    itemNameField.setText(clicked.name());
                    buyPriceField.setText(String.valueOf(clicked.buyPrice()));
                    sellPriceField.setText(String.valueOf(clicked.sellPrice()));
                    statusText = "Dipilih: " + clicked.name() + " (edit lalu + Tambah / Hapus)";
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;
        int listTop = 90;
        int listBottom = this.height - 36;
        ctx.fill(left, listTop, left + panelW, listBottom, 0xCC0F141E);
        ctx.fill(left, listTop + HEADER_H - 1, left + panelW, listTop + HEADER_H, 0xFF2D3548);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // PENTING (MC 1.21.11): super.render() memanggil renderBackground().
        // Gambar semua teks SETELAH super.render() agar tidak tertutup blur!
        super.render(ctx, mouseX, mouseY, delta);

        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;

        ctx.drawCenteredTextWithShadow(this.textRenderer, "REGULASI PRIBADI • " + ownerIgn, centerX, 12, 0xFFFFE58A);
        ctx.drawCenteredTextWithShadow(this.textRenderer, statusText, centerX, 24, 0xFFCCCCCC);

        int listTop = 90;
        int listBottom = this.height - 36;

        List<PersonalItem> filtered = getFilteredItems();
        int maxRows = Math.max(1, (listBottom - listTop - HEADER_H) / ROW_H);
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, filtered.size() - maxRows)));

        ctx.drawTextWithShadow(this.textRenderer, "Item", left + 8, listTop + 6, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Beli", left + panelW - 180, listTop + 6, 0xFF88CCFF);
        ctx.drawTextWithShadow(this.textRenderer, "Jual", left + panelW - 105, listTop + 6, 0xFF88FFAA);
        ctx.drawTextWithShadow(this.textRenderer, "Hps", left + panelW - 26, listTop + 6, 0xFFFF8888);

        if (filtered.isEmpty()) {
            ctx.drawCenteredTextWithShadow(
                this.textRenderer,
                items.isEmpty() ? "Belum ada item regulasi pribadi. Tambahkan di atas." : "Tidak ada item yang cocok.",
                centerX,
                listTop + HEADER_H + 14,
                0xFF8899AA
            );
            return;
        }

        int y = listTop + HEADER_H + 4;
        for (int i = scrollOffset; i < filtered.size() && (i - scrollOffset) < maxRows; i++) {
            PersonalItem it = filtered.get(i);
            boolean selected = selectedItemName != null && it.name().equalsIgnoreCase(selectedItemName);
            int rowTop = y - 3;
            if (selected) {
                ctx.fill(left + 2, rowTop, left + panelW - 2, rowTop + ROW_H - 1, 0x66DC2626);
            } else if ((i - scrollOffset) % 2 == 0) {
                ctx.fill(left + 2, rowTop, left + panelW - 2, rowTop + ROW_H - 1, 0x331F2937);
            }

            ctx.drawTextWithShadow(this.textRenderer, it.name(), left + 8, y + 1, 0xFFEEEEEE);
            ctx.drawTextWithShadow(this.textRenderer, String.format(Locale.US, "V$%.2f", it.buyPrice()), left + panelW - 180, y + 1, 0xFFAADDFF);
            ctx.drawTextWithShadow(this.textRenderer, String.format(Locale.US, "V$%.2f", it.sellPrice()), left + panelW - 105, y + 1, 0xFFAAFFBB);
            ctx.drawTextWithShadow(this.textRenderer, "[X]", left + panelW - 25, y + 1, 0xFFFF6666);
            y += ROW_H;
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}