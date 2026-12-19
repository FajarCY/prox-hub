package com.prox.hub.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.hud.BossTimerHud;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProxEconomyScreen extends Screen {
    // Palet disamakan ke nuansa netral-gelap referensi 1.21.8 (gambar 2)
    private static final int BORDER_SUBTLE = 0xFF2D313A;
    private static final int ACCENT_CRIMSON = 0xFFDC2626;
    private static final int BTN_BG_NORMAL = 0xFF101216;
    private static final int BTN_BG_HOVER = 0xFF191D24;
    private static final int BTN_BG_DISABLED = 0xFF0C0E12;
    private static final int BTN_HI_EDGE = 0xFF3A404D;
    private static final int BTN_LO_EDGE = 0xFF181B22;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_BTN = 0xFFF1F3F5;
    private static final int TEXT_MUTED = 0xFF9CA3AF;
    private static final int TEXT_GREEN = 0xFF22C55E;
    private static final int TEXT_AMBER = 0xFFF59E0B;
    private static final int TEXT_RED = 0xFFEF4444;

    private static final int PANEL_W = 468;
    private static final int PANEL_H = 316;

    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private int activeTab = 0; // 0=Boss Timer, 1=Kalkulator, 2=Bursa, 3=Cloud & HUD

    private boolean draggingWindow = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    // Tab 0 (Custom Boss Timer + Konfirmasi Ganda)
    private int selectedBossIndex = 0;
    private TextFieldWidget customBossMinField;
    private TextFieldWidget customBossSecField;
    private String customBossMinVal = "60";
    private String customBossSecVal = "00";
    private String bossFeedback = "";
    private String confirmResetBossKey = null;
    private long confirmResetExpireAt = 0L;
    private boolean confirmClearBoss = false;
    private long confirmClearExpireAt = 0L;

    // Tab 1 (Kalkulator + Search + Regulasi Pribadi)
    private int calcMode = 0; // 0=Etharia, 1=PROX Jual, 2=PROX Beli, 3=BOM, 4=Math, 5=Split Loot, 6=Pribadi
    private int selectedItemIndex = 0;
    private int calcScrollOffset = 0;
    private int receiptScrollOffset = 0;
    private boolean tradeIsSell = true;
    private TextFieldWidget calcSearchField;
    private String calcSearchQuery = "";
    private TextFieldWidget customPriceField;
    private TextFieldWidget stackField;
    private TextFieldWidget eachField;
    private TextFieldWidget batchField;
    private String customPriceValue = "2.2";
    private String stackValue = "1";
    private String eachValue = "0";
    private String batchValue = "1";
    private String calcFeedback = "";
    private final List<ProxDataState.MarketItem> personalCalcItems = new ArrayList<>();
    private boolean personalCalcLoaded = false;

    // Math Calculator State
    private String mathCurrent = "0";
    private double mathAccumulator = 0.0;
    private String mathPendingOp = "";
    private boolean mathResetNext = true;

    // Split Loot State
    private TextFieldWidget splitPoolField;
    private String splitPoolValue = "0";
    private int splitPartySize = 4;
    private int splitGuildTaxPercent = 10;

    // Tab 2 (Bursa + Search & Filter Tier)
    private boolean showEthariaTable = true;
    private int tableScrollOffset = 0;
    private int tableSelectedIndex = 0;
    private TextFieldWidget bursaSearchField;
    private String bursaSearchQuery = "";
    private String bursaTierFilter = "ALL"; // ALL, LOW, MEDIUM, HIGH
    private TextFieldWidget editBuyOrEthField;
    private TextFieldWidget editSellField;
    private String bursaFeedback = "";

    // Tab 3 (Cloud, Akun PIN & HUD)
    private TextFieldWidget roomCodeField;
    private TextFieldWidget memberIgnField;
    private TextFieldWidget memberPinField;
    private String settingsFeedback = "";
    private boolean revealPinTemporarily = false;

    private BlackButtonWidget hudToggleBtn;
    private BlackButtonWidget menuModeBtn;
    private BlackButtonWidget hudBgBtn;
    private BlackButtonWidget bursaTierBtn;
    private BlackButtonWidget itemTierBtn;
    private BlackButtonWidget tradeModeBtn;

    public ProxEconomyScreen() {
        super(Text.literal("PROX LimitCY"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private BlackButtonWidget blackButton(String label, int x, int y, int w, int h, ButtonWidget.PressAction onPress) {
        return new BlackButtonWidget(x, y, w, h, Text.literal(label), onPress);
    }

    private float guiScale() {
        return Math.max(0.6f, Math.min(1.6f, ProxConfigManager.get().guiScale));
    }

    private int virtualW() {
        return Math.max(PANEL_W, Math.round(this.width / guiScale()));
    }

    private int virtualH() {
        return Math.max(PANEL_H, Math.round(this.height / guiScale()));
    }

    private double toVirtual(double coord) {
        return coord / guiScale();
    }

    private int bgWindow() {
        return ProxConfigManager.get().transparentUi ? 0x88101216 : 0xF5101216;
    }

    private int bgCard() {
        return ProxConfigManager.get().transparentUi ? 0x7716191F : 0xFF16191F;
    }

    private int bgCardAlt() {
        return ProxConfigManager.get().transparentUi ? 0x881C2028 : 0xFF1C2028;
    }

    private int panelLeft() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        int vw = virtualW();
        if (cfg.panelX < 0) return Math.max(0, (vw - PANEL_W) / 2);
        return Math.max(0, Math.min(Math.max(0, vw - PANEL_W), cfg.panelX));
    }

    private int panelTop() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        int vh = virtualH();
        if (cfg.panelY < 0) return Math.max(0, (vh - PANEL_H) / 2);
        return Math.max(0, Math.min(Math.max(0, vh - PANEL_H), cfg.panelY));
    }

    private void adjustGuiScale(float delta) {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        float next = Math.round((cfg.guiScale + delta) * 10f) / 10f;
        cfg.guiScale = Math.max(0.6f, Math.min(1.6f, next));
        ProxConfigManager.save();
        rebuildWidgets();
    }

    private static String maskSecret(String raw, boolean show) {
        if (raw == null || raw.isEmpty()) return "";
        if (show) return raw;
        int len = Math.min(raw.length(), 16);
        return "•".repeat(len);
    }

    private boolean isMaskedPlaceholder(String text) {
        return text != null && !text.isEmpty() && text.chars().allMatch(c -> c == '•');
    }

    @Override
    protected void init() {
        super.init();
        syncPriceFieldFromSelected();
        rebuildWidgets();
    }

    private void switchTab(int tab) {
        saveTransientInputs();
        this.activeTab = tab;
        if (tab == 1) syncPriceFieldFromSelected();
        rebuildWidgets();
    }

    private void saveTransientInputs() {
        if (customPriceField != null) customPriceValue = customPriceField.getText();
        if (stackField != null) stackValue = stackField.getText();
        if (eachField != null) eachValue = eachField.getText();
        if (batchField != null) batchValue = batchField.getText();
        if (splitPoolField != null) splitPoolValue = splitPoolField.getText();
        if (customBossMinField != null) customBossMinVal = customBossMinField.getText();
        if (customBossSecField != null) customBossSecVal = customBossSecField.getText();
        if (calcSearchField != null) calcSearchQuery = calcSearchField.getText();
        if (bursaSearchField != null) bursaSearchQuery = bursaSearchField.getText();
    }

    private void syncPriceFieldFromSelected() {
        if (calcMode >= 3 && calcMode != 6) return;
        List<ProxDataState.MarketItem> items = getCalcMarketItems();
        if (items.isEmpty()) return;
        int idx = Math.floorMod(selectedItemIndex, items.size());
        ProxDataState.MarketItem item = items.get(idx);
        customPriceValue = formatPlainNumber(getCalcUnitPrice(item));
        if (customPriceField != null) customPriceField.setText(customPriceValue);
    }

    private List<ProxDataState.MarketItem> getCalcMarketItems() {
        List<ProxDataState.MarketItem> base;
        if (calcMode == 0) {
            base = ProxDataState.get().getEthariaExchangeItems();
        } else if (calcMode == 6) {
            base = personalCalcItems;
        } else {
            base = ProxDataState.get().getProxRegulationItems();
        }
        String q = calcSearchQuery == null ? "" : calcSearchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return base;
        List<ProxDataState.MarketItem> filtered = new ArrayList<>();
        for (ProxDataState.MarketItem item : base) {
            if (item.name().toLowerCase(Locale.ROOT).contains(q)
                || item.tier().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    private void loadPersonalCalcItems() {
        String verified = ProxDataState.get().getVerifiedAccountName();
        String ign = (verified != null && !verified.isBlank()) ? verified : getActorName();
        calcFeedback = "Memuat regulasi pribadi...";
        ProxFirebaseClient.fetchUserRegulationAsync(ign).thenAccept(obj -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null) return;
            mc.execute(() -> {
                personalCalcItems.clear();
                if (obj.has("items") && obj.get("items").isJsonArray()) {
                    for (JsonElement el : obj.getAsJsonArray("items")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject it = el.getAsJsonObject();
                        String name = it.has("name") ? it.get("name").getAsString() : "";
                        double buy = it.has("buyPrice") ? it.get("buyPrice").getAsDouble() : 0.0;
                        double sell = it.has("sellPrice") ? it.get("sellPrice").getAsDouble() : 0.0;
                        if (!name.isBlank()) {
                            personalCalcItems.add(new ProxDataState.MarketItem(name, "PRIBADI", buy, sell));
                        }
                    }
                }
                personalCalcLoaded = true;
                selectedItemIndex = 0;
                calcScrollOffset = 0;
                syncPriceFieldFromSelected();
                calcFeedback = personalCalcItems.isEmpty()
                    ? "Belum ada item di Regulasi Pribadi."
                    : "Regulasi pribadi: " + personalCalcItems.size() + " item";
            });
        });
    }

    private List<ProxDataState.CraftingRecipe> getFilteredRecipes() {
        List<ProxDataState.CraftingRecipe> base = ProxDataState.get().getCraftingRecipes();
        String q = calcSearchQuery == null ? "" : calcSearchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return base;
        List<ProxDataState.CraftingRecipe> filtered = new ArrayList<>();
        for (ProxDataState.CraftingRecipe rec : base) {
            if (rec.outputName().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(rec);
            }
        }
        return filtered;
    }

    private double getCalcUnitPrice(ProxDataState.MarketItem item) {
        if (calcMode == 0 || calcMode == 1) return item.sellPrice;
        if (calcMode == 6) return tradeIsSell ? item.sellPrice : item.buyPrice;
        return item.buyPrice;
    }

    private void rebuildWidgets() {
        this.clearChildren();
        this.customPriceField = null;
        this.stackField = null;
        this.eachField = null;
        this.batchField = null;
        this.splitPoolField = null;
        this.editBuyOrEthField = null;
        this.editSellField = null;
        this.roomCodeField = null;
        this.memberIgnField = null;
        this.memberPinField = null;
        this.customBossMinField = null;
        this.customBossSecField = null;
        this.calcSearchField = null;
        this.bursaSearchField = null;
        this.hudToggleBtn = null;
        this.menuModeBtn = null;
        this.hudBgBtn = null;
        this.bursaTierBtn = null;
        this.itemTierBtn = null;
        this.tradeModeBtn = null;

        int left = panelLeft();
        int top = panelTop();
        int navY = top + 11;

        addDrawableChild(blackButton("Boss Timer", left + 110, navY, 62, 18, btn -> switchTab(0)));
        addDrawableChild(blackButton("Kalkulator", left + 175, navY, 62, 18, btn -> switchTab(1)));
        addDrawableChild(blackButton("Bursa", left + 240, navY, 42, 18, btn -> switchTab(2)));
        addDrawableChild(blackButton("Cloud & HUD", left + 285, navY, 72, 18, btn -> switchTab(3)));

        addDrawableChild(blackButton("-", left + 361, navY, 16, 18, btn -> adjustGuiScale(-0.1f)));
        addDrawableChild(blackButton("+", left + 379, navY, 16, 18, btn -> adjustGuiScale(0.1f)));

        String badge = ProxConfigManager.get().roomCode;
        if (badge == null || badge.isBlank()) badge = "OFFLINE";
        if (badge.length() > 8) badge = badge.substring(0, 8);
        addDrawableChild(blackButton(badge, left + 397, navY, 59, 18, btn -> switchTab(3)));

        int contentY = top + 42;
        if (activeTab == 0) initBossTimerTab(left, contentY);
        else if (activeTab == 1) initCalculatorTab(left, contentY);
        else if (activeTab == 2) initMarketTableTab(left, contentY);
        else initSettingsTab(left, contentY);
    }

    private void initBossTimerTab(int left, int contentY) {
        int actionY = contentY + 26;
        addDrawableChild(blackButton("Atur Cloud & Room", left + 14, actionY, 114, 18, btn -> switchTab(3)));
        addDrawableChild(blackButton("Tes Audio Respawn", left + 132, actionY, 114, 18, btn -> BossTimerHud.playBellSound()));
        addDrawableChild(blackButton("Geser Posisi HUD", left + 250, actionY, 110, 18, btn ->
            MinecraftClient.getInstance().setScreen(new HudDragScreen(this))
        ));
        addDrawableChild(blackButton("Refresh", left + 364, actionY, 90, 18, btn -> {
            bossFeedback = "Menyinkronkan...";
            ProxFirebaseClient.pullRoomAsync().thenAccept(ok ->
                MinecraftClient.getInstance().execute(() ->
                    bossFeedback = ok ? "Data terbaru dimuat!" : "Gagal sync (cek Cloud)."
                )
            );
        }));

        List<ProxDataState.BossDefinition> bosses = ProxDataState.BOSSES;
        ProxDataState.BossDefinition selectedBoss = bosses.get(Math.floorMod(selectedBossIndex, bosses.size()));

        int customY = contentY + 114;
        addDrawableChild(blackButton("Target: " + selectedBoss.displayName(), left + 14, customY, 148, 18, btn -> {
            selectedBossIndex = (selectedBossIndex + 1) % bosses.size();
            rebuildWidgets();
        }));

        customBossMinField = new TextFieldWidget(this.textRenderer, left + 190, customY, 32, 18, Text.literal("Min"));
        customBossMinField.setMaxLength(3);
        customBossMinField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        customBossMinField.setText(customBossMinVal);
        addDrawableChild(customBossMinField);

        customBossSecField = new TextFieldWidget(this.textRenderer, left + 250, customY, 32, 18, Text.literal("Sec"));
        customBossSecField.setMaxLength(2);
        customBossSecField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        customBossSecField.setText(customBossSecVal);
        addDrawableChild(customBossSecField);

        addDrawableChild(blackButton("Set Timer", left + 290, customY, 78, 18, btn -> {
            int mins = parseIntSafe(customBossMinField.getText(), 0);
            int secs = Math.min(59, parseIntSafe(customBossSecField.getText(), 0));
            ProxFirebaseClient.pushBossCustomTimerAsync(selectedBoss.key(), mins, secs, getActorName());
            bossFeedback = selectedBoss.displayName() + " diatur " + mins + "m " + secs + "s oleh " + getActorName();
        }));

        boolean clearPending = confirmClearBoss && System.currentTimeMillis() < confirmClearExpireAt;
        addDrawableChild(blackButton(clearPending ? "Yakin Clear?" : "Clear", left + 374, customY, 80, 18, btn -> {
            long now = System.currentTimeMillis();
            if (!confirmClearBoss || now >= confirmClearExpireAt) {
                confirmClearBoss = true;
                confirmClearExpireAt = now + 4000L;
                bossFeedback = "Klik 'Yakin Clear?' lagi (4 dtk) untuk konfirmasi.";
                rebuildWidgets();
                return;
            }
            confirmClearBoss = false;
            ProxDataState.get().clearBossTimer(selectedBoss.key());
            bossFeedback = selectedBoss.displayName() + " di-clear oleh " + getActorName() + ".";
            rebuildWidgets();
        }));

        int gridTop = contentY + 138;
        int cardW = 216;
        int cardH = 56;
        for (int i = 0; i < bosses.size(); i++) {
            ProxDataState.BossDefinition def = bosses.get(i);
            final int idx = i;
            int col = i % 2;
            int row = i / 2;
            int cx = left + 14 + col * (cardW + 8);
            int cy = gridTop + row * (cardH + 6);

            addDrawableChild(blackButton("Pilih", cx + cardW - 104, cy + 33, 42, 17, btn -> {
                selectedBossIndex = idx;
                rebuildWidgets();
            }));

            boolean resetPending = def.key().equals(confirmResetBossKey) && System.currentTimeMillis() < confirmResetExpireAt;
            addDrawableChild(blackButton(resetPending ? "Yakin?" : "Reset 1h", cx + cardW - 58, cy + 33, 50, 17, btn -> {
                long now = System.currentTimeMillis();
                if (!def.key().equals(confirmResetBossKey) || now >= confirmResetExpireAt) {
                    confirmResetBossKey = def.key();
                    confirmResetExpireAt = now + 4000L;
                    bossFeedback = "Klik 'Yakin?' lagi untuk reset " + def.displayName() + ".";
                    rebuildWidgets();
                    return;
                }
                confirmResetBossKey = null;
                ProxFirebaseClient.pushBossResetAsync(def.key(), getActorName());
                bossFeedback = def.displayName() + " reset 60:00 oleh " + getActorName();
                rebuildWidgets();
            }));
        }
    }

    private void initCalculatorTab(int left, int contentY) {
        addDrawableChild(blackButton("Etharia", left + 14, contentY, 54, 18, btn -> switchCalcMode(0)));
        addDrawableChild(blackButton("PROX Jual", left + 70, contentY, 62, 18, btn -> switchCalcMode(1)));
        addDrawableChild(blackButton("PROX Beli", left + 134, contentY, 62, 18, btn -> switchCalcMode(2)));
        addDrawableChild(blackButton("BOM", left + 198, contentY, 42, 18, btn -> switchCalcMode(3)));
        addDrawableChild(blackButton("Math", left + 242, contentY, 44, 18, btn -> switchCalcMode(4)));
        addDrawableChild(blackButton("Split Loot", left + 288, contentY, 66, 18, btn -> switchCalcMode(5)));
        addDrawableChild(blackButton("Pribadi", left + 356, contentY, 56, 18, btn -> switchCalcMode(6)));

        if (calcMode <= 3 || calcMode == 6) {
            calcSearchField = new TextFieldWidget(this.textRenderer, left + 14, contentY + 24, 160, 16, Text.literal("Cari item..."));
            calcSearchField.setMaxLength(32);
            calcSearchField.setPlaceholder(Text.literal("Cari item..."));
            calcSearchField.setText(calcSearchQuery);
            calcSearchField.setChangedListener(text -> {
                calcSearchQuery = text;
                calcScrollOffset = 0;
                selectedItemIndex = 0;
                syncPriceFieldFromSelected();
            });
            addDrawableChild(calcSearchField);

            addDrawableChild(blackButton("▲", left + 178, contentY + 24, 22, 16, btn -> {
                if (calcScrollOffset > 0) calcScrollOffset--;
            }));
            addDrawableChild(blackButton("▼", left + 202, contentY + 24, 22, 16, btn -> {
                int max = Math.max(0, getLeftListSize() - 10);
                if (calcScrollOffset < max) calcScrollOffset++;
            }));
        }

        int rightX = left + 236;
        int rightW = PANEL_W - 250;
        int topY = contentY + 24;

        if (calcMode == 4) {
            String[][] keys = {
                {"C", "(", ")", "÷"},
                {"7", "8", "9", "×"},
                {"4", "5", "6", "-"},
                {"1", "2", "3", "+"},
                {"0", ".", "⌫", "="}
            };
            int btnW = 46;
            int btnH = 26;
            int startX = rightX + 10;
            int startY = topY + 74;
            for (int r = 0; r < keys.length; r++) {
                for (int c = 0; c < keys[r].length; c++) {
                    String k = keys[r][c];
                    addDrawableChild(blackButton(k, startX + c * (btnW + 4), startY + r * (btnH + 3), btnW, btnH, btn -> handleMathKey(k)));
                }
            }
        } else if (calcMode == 5) {
            splitPoolField = new TextFieldWidget(this.textRenderer, rightX + 10, topY + 28, rightW - 20, 18, Text.literal("Total Loot"));
            splitPoolField.setMaxLength(14);
            splitPoolField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            splitPoolField.setText(splitPoolValue);
            addDrawableChild(splitPoolField);

            addDrawableChild(blackButton("Ambil Total Nota", rightX + 10, topY + 50, rightW - 20, 16, btn -> {
                double net = Math.max(0.0, ProxDataState.get().getReceiptNetTotal());
                splitPoolValue = formatPlainNumber(net);
                splitPoolField.setText(splitPoolValue);
            }));

            addDrawableChild(blackButton("-", rightX + 10, topY + 84, 22, 18, btn -> {
                if (splitPartySize > 1) splitPartySize--;
            }));
            addDrawableChild(blackButton("+", rightX + 86, topY + 84, 22, 18, btn -> {
                if (splitPartySize < 15) splitPartySize++;
            }));

            addDrawableChild(blackButton("Tax -5%", rightX + 114, topY + 84, 46, 18, btn ->
                splitGuildTaxPercent = Math.max(0, splitGuildTaxPercent - 5)
            ));
            addDrawableChild(blackButton("Tax +5%", rightX + 162, topY + 84, 46, 18, btn ->
                splitGuildTaxPercent = Math.min(50, splitGuildTaxPercent + 5)
            ));

            addDrawableChild(blackButton("Kirim Laporan Split ke Discord", rightX + 10, topY + 204, rightW - 20, 20, btn -> {
                double totalPool = parseDoubleSafe(splitPoolField.getText(), 0.0);
                if (totalPool <= 0.0) {
                    calcFeedback = "Total loot harus > 0!";
                    return;
                }
                double taxAmt = totalPool * (splitGuildTaxPercent / 100.0);
                double netPool = totalPool - taxAmt;
                double perPerson = netPool / Math.max(1, splitPartySize);
                calcFeedback = "Mengirim laporan split...";
                ProxFirebaseClient.sendSplitLootToDiscordAsync(
                    getActorName(), totalPool, splitGuildTaxPercent, taxAmt, splitPartySize, perPerson
                ).thenAccept(ok -> calcFeedback = ok ? "Laporan Split terkirim!" : "Gagal kirim Discord.");
            }));
        } else if (calcMode == 3) {
            batchField = new TextFieldWidget(this.textRenderer, rightX + 86, topY + 20, 66, 16, Text.literal("Batch"));
            batchField.setMaxLength(4);
            batchField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            batchField.setText(batchValue);
            addDrawableChild(batchField);

            addDrawableChild(blackButton("+1", rightX + 156, topY + 20, 26, 16, btn -> {
                int cur = parseIntSafe(batchField.getText(), 1);
                batchField.setText(String.valueOf(cur + 1));
            }));

            addDrawableChild(blackButton("1x", rightX + 184, topY + 20, 26, 16, btn -> batchField.setText("1")));

            addDrawableChild(blackButton("+ Simpan BOM", rightX + 8, topY + 212, 128, 16, btn -> saveCurrentBomToCloud()));
            addDrawableChild(blackButton("Reset BOM", rightX + 140, topY + 212, 70, 16, btn -> {
                ProxDataState.get().clearBomOrders();
                ProxFirebaseClient.economyChanged();
                calcFeedback = "BOM direset.";
            }));
        } else {
            tradeModeBtn = blackButton(tradeIsSell ? "JUAL (+)" : "BELI (-)", rightX + 8, topY + 18, 64, 16, btn -> {
                tradeIsSell = !tradeIsSell;
                if (tradeModeBtn != null) {
                    tradeModeBtn.setMessage(Text.literal(tradeIsSell ? "JUAL (+)" : "BELI (-)"));
                }
                if (calcMode == 6) syncPriceFieldFromSelected();
            });
            addDrawableChild(tradeModeBtn);

            customPriceField = new TextFieldWidget(this.textRenderer, rightX + 106, topY + 18, rightW - 114, 16, Text.literal("Harga"));
            customPriceField.setMaxLength(10);
            customPriceField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            customPriceField.setText(customPriceValue);
            addDrawableChild(customPriceField);

            stackField = new TextFieldWidget(this.textRenderer, rightX + 8, topY + 46, 96, 16, Text.literal("Stack"));
            stackField.setMaxLength(5);
            stackField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            stackField.setText(stackValue);
            addDrawableChild(stackField);

            eachField = new TextFieldWidget(this.textRenderer, rightX + 114, topY + 46, 96, 16, Text.literal("Each"));
            eachField.setMaxLength(5);
            eachField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            eachField.setText(eachValue);
            addDrawableChild(eachField);

            addDrawableChild(blackButton("+16", rightX + 8, topY + 66, 46, 15, btn -> addEachAmount(16)));
            addDrawableChild(blackButton("+32", rightX + 58, topY + 66, 46, 15, btn -> addEachAmount(32)));
            addDrawableChild(blackButton("+1s", rightX + 108, topY + 66, 50, 15, btn -> addStackAmount(1)));
            addDrawableChild(blackButton("Clr", rightX + 162, topY + 66, 48, 15, btn -> {
                stackValue = "0";
                eachValue = "0";
                if (stackField != null) stackField.setText("0");
                if (eachField != null) eachField.setText("0");
            }));

            addDrawableChild(blackButton("+ Nota", rightX + 8, topY + 84, 44, 16, btn -> addCurrentToLedger()));
            addDrawableChild(blackButton("Hapus", rightX + 54, topY + 84, 36, 16, btn -> {
                if (ProxDataState.get().removeLastReceiptRow()) {
                    clampReceiptScroll();
                    calcFeedback = "Item terakhir dihapus.";
                    ProxFirebaseClient.economyChanged();
                } else {
                    calcFeedback = "Nota masih kosong.";
                }
            }));
            addDrawableChild(blackButton("Reset", rightX + 92, topY + 84, 34, 16, btn -> {
                ProxDataState.get().clearReceiptRows();
                receiptScrollOffset = 0;
                ProxFirebaseClient.economyChanged();
                calcFeedback = "Nota direset.";
            }));
            addDrawableChild(blackButton("Salin", rightX + 128, topY + 84, 34, 16, btn -> {
                String text = buildReceiptClipboardText();
                if (text.isEmpty()) {
                    calcFeedback = "Nota masih kosong!";
                    return;
                }
                MinecraftClient.getInstance().keyboard.setClipboard(text);
                calcFeedback = "Nota disalin ke clipboard!";
            }));
            addDrawableChild(blackButton("Discord", rightX + 164, topY + 84, 46, 16, btn -> {
                if (ProxDataState.get().getReceiptRows().isEmpty()) {
                    calcFeedback = "Nota masih kosong!";
                    return;
                }
                calcFeedback = "Mengirim ke Discord...";
                ProxFirebaseClient.sendReceiptToDiscordAsync(getActorName()).thenAccept(ok ->
                    calcFeedback = ok ? "Nota terkirim ke Discord!" : "Gagal kirim Discord."
                );
            }));

            int resY = topY + 104;
            addDrawableChild(blackButton("▲", rightX + rightW - 44, resY + 74, 17, 13, btn -> {
                if (receiptScrollOffset > 0) receiptScrollOffset--;
            }));
            addDrawableChild(blackButton("▼", rightX + rightW - 26, resY + 74, 17, 13, btn -> {
                int max = Math.max(0, ProxDataState.get().getReceiptRows().size() - 3);
                if (receiptScrollOffset < max) receiptScrollOffset++;
            }));
        }
    }

    private String buildReceiptClipboardText() {
        List<ProxDataState.ReceiptRow> rows = ProxDataState.get().getReceiptRows();
        if (rows.isEmpty()) return "";

        double sumSell = 0;
        double sumBuy = 0;
        StringBuilder sb = new StringBuilder();
        sb.append("NOTA TRANSAKSI - PROX HUB (").append(ProxConfigManager.get().roomCode).append(")\n");

        int i = 1;
        for (ProxDataState.ReceiptRow r : rows) {
            if ("JUAL".equals(r.type())) sumSell += r.subtotal();
            else sumBuy += r.subtotal();
            sb.append(String.format(Locale.US, "%d. [%s] %s (%ds+%de / %dpcs @ V$%s) = V$%s\n",
                i++, r.type(), r.itemName(), r.stack(), r.each(), r.totalPcs(),
                MONEY_FMT.format(r.unitPrice()), MONEY_FMT.format(r.subtotal())));
        }

        double net = sumSell - sumBuy;
        sb.append("Total Jual (+): V$").append(MONEY_FMT.format(sumSell)).append("\n");
        sb.append("Total Beli (-): V$").append(MONEY_FMT.format(sumBuy)).append("\n");
        sb.append("Laba Bersih: ").append(net >= 0 ? "+" : "").append("V$").append(MONEY_FMT.format(net));
        return sb.toString();
    }

    private void handleMathKey(String key) {
        switch (key) {
            case "C" -> {
                mathCurrent = "0";
                mathAccumulator = 0.0;
                mathPendingOp = "";
                mathResetNext = true;
            }
            case "⌫" -> {
                if (mathCurrent.length() <= 1) mathCurrent = "0";
                else mathCurrent = mathCurrent.substring(0, mathCurrent.length() - 1);
            }
            case "." -> {
                if (mathResetNext) {
                    mathCurrent = "0.";
                    mathResetNext = false;
                } else if (!mathCurrent.contains(".")) {
                    mathCurrent += ".";
                }
            }
            case "+", "-", "×", "÷" -> applyMathOperator(key);
            case "=" -> applyMathOperator("");
            case "(", ")" -> {
                double v = parseDoubleSafe(mathCurrent, 0.0);
                mathCurrent = formatPlainNumber(key.equals("(") ? v * 0.1 : v / 2.0);
                mathResetNext = true;
            }
            default -> {
                if (mathResetNext || "0".equals(mathCurrent)) {
                    mathCurrent = key;
                    mathResetNext = false;
                } else if (mathCurrent.length() < 14) {
                    mathCurrent += key;
                }
            }
        }
    }

    private void applyMathOperator(String nextOp) {
        double val = parseDoubleSafe(mathCurrent, 0.0);
        if (!mathPendingOp.isEmpty() && !mathResetNext) {
            switch (mathPendingOp) {
                case "+" -> mathAccumulator += val;
                case "-" -> mathAccumulator -= val;
                case "×" -> mathAccumulator *= val;
                case "÷" -> mathAccumulator = (val == 0.0) ? 0.0 : (mathAccumulator / val);
            }
            mathCurrent = formatPlainNumber(mathAccumulator);
        } else {
            mathAccumulator = val;
        }
        mathPendingOp = nextOp;
        mathResetNext = true;
    }

    private void clampReceiptScroll() {
        int max = Math.max(0, ProxDataState.get().getReceiptRows().size() - 3);
        if (receiptScrollOffset > max) receiptScrollOffset = max;
    }

    private void switchCalcMode(int mode) {
        saveTransientInputs();
        calcMode = mode;
        selectedItemIndex = 0;
        calcScrollOffset = 0;
        calcFeedback = "";
        if (mode == 1) tradeIsSell = true;
        else if (mode == 2) tradeIsSell = false;
        if (mode == 5) {
            double net = Math.max(0.0, ProxDataState.get().getReceiptNetTotal());
            if (net > 0) splitPoolValue = formatPlainNumber(net);
        }
        if (mode == 6 && !personalCalcLoaded) {
            loadPersonalCalcItems();
        }
        syncPriceFieldFromSelected();
        rebuildWidgets();
    }

    private void saveCurrentBomToCloud() {
        List<ProxDataState.CraftingRecipe> recipes = getFilteredRecipes();
        if (recipes.isEmpty()) return;
        int idx = Math.floorMod(selectedItemIndex, recipes.size());
        ProxDataState.CraftingRecipe recipe = recipes.get(idx);

        int batches = Math.max(1, parseIntSafe(batchField != null ? batchField.getText() : batchValue, 1));
        int totalOut = batches * recipe.outputCount();
        double totalSell = batches * recipe.sellPriceEach();

        ProxDataState.get().addBomOrder(new ProxDataState.BomOrder(
            recipe.outputName(), batches, totalOut, totalSell
        ));
        ProxFirebaseClient.economyChanged();
        calcFeedback = "BOM tersimpan (" + ProxDataState.get().getBomOrders().size() + " order)";
    }

    private void addCurrentToLedger() {
        List<ProxDataState.MarketItem> items = getCalcMarketItems();
        if (items.isEmpty()) return;
        int idx = Math.floorMod(selectedItemIndex, items.size());
        ProxDataState.MarketItem item = items.get(idx);

        int stacks = parseIntSafe(stackField != null ? stackField.getText() : stackValue, 0);
        int each = parseIntSafe(eachField != null ? eachField.getText() : eachValue, 0);
        long totalPcs = ((long) stacks * 64L) + each;
        if (totalPcs <= 0) return;

        double unitPrice = parseDoubleSafe(customPriceField != null ? customPriceField.getText() : customPriceValue, getCalcUnitPrice(item));
        String src = switch (calcMode) {
            case 0 -> "Etharia";
            case 1 -> "PROX Jual";
            case 6 -> "Pribadi";
            default -> "PROX Beli";
        };
        String type = tradeIsSell ? "JUAL" : "BELI";

        ProxDataState.get().addReceiptRow(new ProxDataState.ReceiptRow(
            type, item.name(), src, stacks, each, totalPcs, unitPrice, totalPcs * unitPrice
        ));
        receiptScrollOffset = Math.max(0, ProxDataState.get().getReceiptRows().size() - 3);
        ProxFirebaseClient.economyChanged();
        calcFeedback = "Masuk nota (" + ProxDataState.get().getReceiptRows().size() + " item)";
    }

    private void addEachAmount(int delta) {
        if (eachField == null) return;
        int cur = parseIntSafe(eachField.getText(), 0);
        eachField.setText(String.valueOf(cur + delta));
    }

    private void addStackAmount(int delta) {
        if (stackField == null) return;
        int cur = parseIntSafe(stackField.getText(), 0);
        stackField.setText(String.valueOf(cur + delta));
    }

    private void initMarketTableTab(int left, int contentY) {
        addDrawableChild(blackButton("Etharia", left + 14, contentY, 54, 18, btn -> {
            showEthariaTable = true;
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
            bursaFeedback = "";
            rebuildWidgets();
        }));

        addDrawableChild(blackButton("PROX", left + 70, contentY, 44, 18, btn -> {
            showEthariaTable = false;
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
            bursaFeedback = "";
            rebuildWidgets();
        }));

        addDrawableChild(blackButton("Pribadi", left + 116, contentY, 52, 18, btn -> {
            personalCalcLoaded = false;
            this.client.setScreen(new ProxUserRegScreen(this));
        }));

        bursaSearchField = new TextFieldWidget(this.textRenderer, left + 172, contentY, 152, 18, Text.literal("Cari item..."));
        bursaSearchField.setMaxLength(32);
        bursaSearchField.setPlaceholder(Text.literal("Cari item..."));
        bursaSearchField.setText(bursaSearchQuery);
        bursaSearchField.setChangedListener(text -> {
            bursaSearchQuery = text;
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
        });
        addDrawableChild(bursaSearchField);

        bursaTierBtn = blackButton("Tier: " + bursaTierFilter, left + 328, contentY, 74, 18, btn -> {
            bursaTierFilter = switch (bursaTierFilter) {
                case "ALL" -> "LOW";
                case "LOW" -> "MEDIUM";
                case "MEDIUM" -> "HIGH";
                default -> "ALL";
            };
            if (bursaTierBtn != null) {
                bursaTierBtn.setMessage(Text.literal("Tier: " + bursaTierFilter));
            }
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
        });
        addDrawableChild(bursaTierBtn);

        addDrawableChild(blackButton("▲", left + PANEL_W - 62, contentY, 22, 18, btn -> {
            if (tableScrollOffset > 0) tableScrollOffset--;
        }));

        addDrawableChild(blackButton("▼", left + PANEL_W - 36, contentY, 22, 18, btn -> {
            List<ProxDataState.MarketItem> items = getTableItems();
            int max = Math.max(0, items.size() - 8);
            if (tableScrollOffset < max) tableScrollOffset++;
        }));

        List<ProxDataState.MarketItem> items = getTableItems();
        if (items.isEmpty()) return;
        int sel = Math.floorMod(tableSelectedIndex, items.size());
        ProxDataState.MarketItem selected = items.get(sel);

        int editY = contentY + 212;
        if (showEthariaTable) {
            editBuyOrEthField = new TextFieldWidget(this.textRenderer, left + 130, editY + 14, 76, 18, Text.literal("Harga"));
            editBuyOrEthField.setMaxLength(10);
            editBuyOrEthField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            editBuyOrEthField.setText(formatPlainNumber(selected.sellPrice));
            addDrawableChild(editBuyOrEthField);

            itemTierBtn = blackButton("Tier: " + selected.tier, left + 214, editY + 14, 110, 18, btn -> {
                if (!ensureUnlockedForEdit()) return;
                selected.tier = switch (selected.tier) {
                    case "LOW" -> "MEDIUM";
                    case "MEDIUM" -> "HIGH";
                    default -> "LOW";
                };
                if (itemTierBtn != null) {
                    itemTierBtn.setMessage(Text.literal("Tier: " + selected.tier));
                }
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tier " + selected.name + " -> " + selected.tier;
            });
            addDrawableChild(itemTierBtn);

            addDrawableChild(blackButton("Simpan Harga", left + 332, editY + 14, 112, 18, btn -> {
                if (!ensureUnlockedForEdit()) return;
                double newP = parseDoubleSafe(editBuyOrEthField.getText(), selected.sellPrice);
                selected.buyPrice = newP;
                selected.sellPrice = newP;
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tersimpan: " + selected.name + " = V$" + MONEY_FMT.format(newP);
            }));
        } else {
            editBuyOrEthField = new TextFieldWidget(this.textRenderer, left + 130, editY + 14, 74, 18, Text.literal("Beli"));
            editBuyOrEthField.setMaxLength(10);
            editBuyOrEthField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            editBuyOrEthField.setText(formatPlainNumber(selected.buyPrice));
            addDrawableChild(editBuyOrEthField);

            editSellField = new TextFieldWidget(this.textRenderer, left + 240, editY + 14, 74, 18, Text.literal("Jual"));
            editSellField.setMaxLength(10);
            editSellField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            editSellField.setText(formatPlainNumber(selected.sellPrice));
            addDrawableChild(editSellField);

            addDrawableChild(blackButton("Simpan Harga", left + 324, editY + 14, 120, 18, btn -> {
                if (!ensureUnlockedForEdit()) return;
                selected.buyPrice = parseDoubleSafe(editBuyOrEthField.getText(), selected.buyPrice);
                selected.sellPrice = parseDoubleSafe(editSellField.getText(), selected.sellPrice);
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tersimpan: " + selected.name;
            }));
        }
    }

    private boolean ensureUnlockedForEdit() {
        if (!ProxConfigManager.get().autoConnectFirebase) {
            return true;
        }
        if (!ProxDataState.get().isAccountVerified()) {
            bursaFeedback = "TERKUNCI! Login IGN + PIN di tab Cloud & HUD.";
            return false;
        }
        return true;
    }

    private List<ProxDataState.MarketItem> getTableItems() {
        List<ProxDataState.MarketItem> base = showEthariaTable
            ? ProxDataState.get().getEthariaExchangeItems()
            : ProxDataState.get().getProxRegulationItems();
        String q = bursaSearchQuery == null ? "" : bursaSearchQuery.trim().toLowerCase(Locale.ROOT);
        List<ProxDataState.MarketItem> filtered = new ArrayList<>();
        for (ProxDataState.MarketItem item : base) {
            boolean matchesQuery = q.isEmpty()
                || item.name().toLowerCase(Locale.ROOT).contains(q)
                || item.tier().toLowerCase(Locale.ROOT).contains(q);
            boolean matchesTier = "ALL".equals(bursaTierFilter)
                || item.tier().equalsIgnoreCase(bursaTierFilter);
            if (matchesQuery && matchesTier) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    private void initSettingsTab(int left, int contentY) {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        boolean showPin = revealPinTemporarily;

        roomCodeField = new TextFieldWidget(this.textRenderer, left + 14, contentY + 14, 140, 18, Text.literal("Room Code"));
        roomCodeField.setMaxLength(32);
        roomCodeField.setText(cfg.roomCode);
        addDrawableChild(roomCodeField);

        memberIgnField = new TextFieldWidget(this.textRenderer, left + 162, contentY + 14, 160, 18, Text.literal("IGN MC"));
        memberIgnField.setMaxLength(32);
        String defaultIgn = cfg.memberUsername.isBlank() ? getActorName() : cfg.memberUsername;
        memberIgnField.setText(defaultIgn);
        addDrawableChild(memberIgnField);

        memberPinField = new TextFieldWidget(this.textRenderer, left + 330, contentY + 14, 124, 18, Text.literal("PIN"));
        memberPinField.setMaxLength(8);
        memberPinField.setText(maskSecret(cfg.memberPin, showPin));
        addDrawableChild(memberPinField);

        addDrawableChild(blackButton("Simpan & Login PIN", left + 14, contentY + 42, 128, 20, btn -> {
            ProxConfigManager.ProxConfig c = ProxConfigManager.get();

            String pinInput = memberPinField.getText().trim();
            if (!isMaskedPlaceholder(pinInput)) c.memberPin = pinInput;

            c.roomCode = roomCodeField.getText().trim();
            c.memberUsername = memberIgnField.getText().trim();
            c.autoConnectFirebase = !c.firebaseUrl.isBlank();
            c.hideSensitiveFields = true;
            revealPinTemporarily = false;
            ProxConfigManager.save();

            settingsFeedback = "Memverifikasi akun & menyinkronkan room...";
            ProxFirebaseClient.verifyAndBindAccountAsync(c.memberUsername, c.memberPin).thenAccept(ok -> {
                MinecraftClient.getInstance().execute(() -> {
                    settingsFeedback = ProxDataState.get().getAccountStatusMsg();
                    if (ok) {
                        ProxFirebaseClient.pullRoomAsync();
                        ProxFirebaseClient.pullEconomyAsync();
                    }
                    rebuildWidgets();
                });
            });
        }));

        addDrawableChild(blackButton("Refresh", left + 146, contentY + 42, 80, 20, btn -> {
            settingsFeedback = "Menyinkronkan data dari cloud...";
            ProxFirebaseClient.pullRoomAsync();
            ProxFirebaseClient.pullEconomyAsync().thenAccept(ok ->
                MinecraftClient.getInstance().execute(() -> {
                    settingsFeedback = ok ? "Refresh berhasil!" : "Gagal refresh. Cek koneksi / Room.";
                    rebuildWidgets();
                })
            );
        }));

        addDrawableChild(blackButton("Putus Cloud", left + 230, contentY + 42, 108, 20, btn -> {
            ProxConfigManager.ProxConfig c = ProxConfigManager.get();
            c.autoConnectFirebase = false;
            ProxConfigManager.save();
            ProxDataState.get().setSyncStatus("BELUM LOGIN");
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Koneksi cloud diputus.");
            settingsFeedback = "Koneksi diputus.";
            rebuildWidgets();
        }));

        addDrawableChild(blackButton("Geser HUD", left + 342, contentY + 42, 112, 20, btn ->
            MinecraftClient.getInstance().setScreen(new HudDragScreen(this))
        ));

        hudToggleBtn = blackButton("HUD [O]: " + (cfg.showHud ? "ON" : "OFF"), left + 14, contentY + 68, 108, 20, btn -> {
            cfg.showHud = !cfg.showHud;
            if (hudToggleBtn != null) {
                hudToggleBtn.setMessage(Text.literal("HUD [O]: " + (cfg.showHud ? "ON" : "OFF")));
            }
            ProxConfigManager.save();
        });
        addDrawableChild(hudToggleBtn);

        addDrawableChild(blackButton(showPin ? "Sembunyi PIN" : "Tampil PIN", left + 126, contentY + 68, 102, 20, btn -> {
            revealPinTemporarily = !revealPinTemporarily;
            rebuildWidgets();
        }));

        menuModeBtn = blackButton("Menu: " + (cfg.transparentUi ? "Transp" : "Solid"), left + 232, contentY + 68, 108, 20, btn -> {
            cfg.transparentUi = !cfg.transparentUi;
            if (menuModeBtn != null) {
                menuModeBtn.setMessage(Text.literal("Menu: " + (cfg.transparentUi ? "Transp" : "Solid")));
            }
            ProxConfigManager.save();
        });
        addDrawableChild(menuModeBtn);

        hudBgBtn = blackButton("HUD BG: " + (cfg.transparentHud ? "Transp" : "Solid"), left + 344, contentY + 68, 110, 20, btn -> {
            cfg.transparentHud = !cfg.transparentHud;
            if (hudBgBtn != null) {
                hudBgBtn.setMessage(Text.literal("HUD BG: " + (cfg.transparentHud ? "Transp" : "Solid")));
            }
            ProxConfigManager.save();
        });
        addDrawableChild(hudBgBtn);

        int boxBtnY = contentY + 98 + 120;
        String role = ProxDataState.get().getVerifiedRole();
        if ("ADMIN".equalsIgnoreCase(role) || "LEADER".equalsIgnoreCase(role)) {
            addDrawableChild(blackButton("Admin Monitor", left + 24, boxBtnY, 120, 20, btn ->
                this.client.setScreen(new ProxAdminMonitorScreen(this))
            ));
        }
    }

    private int getLeftListSize() {
        if (calcMode == 3) return getFilteredRecipes().size();
        return getCalcMarketItems().size();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = toVirtual(click.x());
        double mouseY = toVirtual(click.y());
        int button = click.button();

        if (button == 0) {
            int left = panelLeft();
            int top = panelTop();

            if (mouseX >= left && mouseX <= left + 108 && mouseY >= top && mouseY <= top + 34) {
                this.draggingWindow = true;
                this.dragOffsetX = (int) mouseX - left;
                this.dragOffsetY = (int) mouseY - top;
                return true;
            }

            if (activeTab == 1 && (calcMode <= 3 || calcMode == 6)) {
                int listX = left + 14;
                int listY = top + 42 + 44;
                int listW = 210;
                int rowH = 20;
                int visibleRows = 10;
                if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY < listY + (visibleRows * rowH)) {
                    int clickedRow = (int) ((mouseY - listY) / rowH);
                    int idx = calcScrollOffset + clickedRow;
                    if (idx >= 0 && idx < getLeftListSize()) {
                        selectedItemIndex = idx;
                        syncPriceFieldFromSelected();
                        return true;
                    }
                }
            } else if (activeTab == 2) {
                int tableX = left + 16;
                int tableY = top + 42 + 44;
                int tableW = PANEL_W - 28;
                int rowH = 19;
                int visibleRows = 8;
                if (mouseX >= tableX && mouseX <= tableX + tableW && mouseY >= tableY && mouseY < tableY + (visibleRows * rowH)) {
                    int clickedRow = (int) ((mouseY - tableY) / rowH);
                    int idx = tableScrollOffset + clickedRow;
                    List<ProxDataState.MarketItem> items = getTableItems();
                    if (idx >= 0 && idx < items.size()) {
                        tableSelectedIndex = idx;
                        bursaFeedback = "";
                        rebuildWidgets();
                        return true;
                    }
                }
            }
        }
        Click scaledClick = new Click(mouseX, mouseY, click.buttonInfo());
        return super.mouseClicked(scaledClick, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (this.draggingWindow && click.button() == 0) {
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            int maxX = Math.max(0, virtualW() - PANEL_W);
            int maxY = Math.max(0, virtualH() - PANEL_H);
            cfg.panelX = Math.max(0, Math.min(maxX, (int) toVirtual(click.x()) - this.dragOffsetX));
            cfg.panelY = Math.max(0, Math.min(maxY, (int) toVirtual(click.y()) - this.dragOffsetY));
            rebuildWidgets();
            return true;
        }
        Click scaledClick = new Click(toVirtual(click.x()), toVirtual(click.y()), click.buttonInfo());
        return super.mouseDragged(scaledClick, deltaX / guiScale(), deltaY / guiScale());
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0 && this.draggingWindow) {
            this.draggingWindow = false;
            ProxConfigManager.save();
            return true;
        }
        Click scaledClick = new Click(toVirtual(click.x()), toVirtual(click.y()), click.buttonInfo());
        return super.mouseReleased(scaledClick);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        int backdrop = ProxConfigManager.get().transparentUi ? 0x33000000 : 0x88000000;
        context.fill(0, 0, this.width, this.height, backdrop);
    }

    private void renderPanelBackgrounds(DrawContext context) {
        int left = panelLeft();
        int top = panelTop();

        context.fill(left, top, left + PANEL_W, top + PANEL_H, bgWindow());
        context.fill(left, top, left + PANEL_W, top + 1, BORDER_SUBTLE);
        context.fill(left, top + PANEL_H - 1, left + PANEL_W, top + PANEL_H, BORDER_SUBTLE);
        context.fill(left, top, left + 1, top + PANEL_H, BORDER_SUBTLE);
        context.fill(left + PANEL_W - 1, top, left + PANEL_W, top + PANEL_H, BORDER_SUBTLE);
        context.fill(left + 10, top + 34, left + PANEL_W - 10, top + 35, BORDER_SUBTLE);

        context.fill(left + 12, top + 10, left + 15, top + 28, ACCENT_CRIMSON);
        context.drawText(this.textRenderer, "PROX", left + 20, top + 10, TEXT_WHITE, true);
        context.fill(left + 48, top + 9, left + 72, top + 19, ACCENT_CRIMSON);
        context.drawText(this.textRenderer, "HUB", left + 51, top + 10, TEXT_WHITE, false);
        context.drawText(this.textRenderer, "LimitCY Studio", left + 20, top + 21, TEXT_MUTED, false);

        int[] tabXs = {left + 110, left + 175, left + 240, left + 285};
        int[] tabWs = {62, 62, 42, 72};
        context.fill(tabXs[activeTab], top + 30, tabXs[activeTab] + tabWs[activeTab], top + 32, ACCENT_CRIMSON);

        int contentY = top + 42;
        if (activeTab == 0) renderBossTimerBackgrounds(context, left, contentY);
        else if (activeTab == 1) renderCalculatorBackgrounds(context, left, contentY);
        else if (activeTab == 2) renderMarketTableBackgrounds(context, left, contentY);
        else renderSettingsBackgrounds(context, left, contentY);
    }

    private void renderBossTimerBackgrounds(DrawContext context, int left, int contentY) {
        long now = System.currentTimeMillis();
        int midY = contentY + 48;
        int leftCardW = 248;
        int rightCardX = left + 14 + leftCardW + 8;
        int rightCardW = PANEL_W - 28 - leftCardW - 8;
        int midH = 58;

        context.fill(left + 14, midY, left + 14 + leftCardW, midY + midH, bgCard());
        context.fill(left + 14, midY, left + 16, midY + midH, ACCENT_CRIMSON);
        context.fill(rightCardX, midY, rightCardX + rightCardW, midY + midH, bgCard());

        int gridTop = contentY + 138;
        int cardW = 216;
        int cardH = 56;
        List<ProxDataState.BossTimer> timers = ProxDataState.get().getAllBossTimers();
        for (int i = 0; i < timers.size(); i++) {
            ProxDataState.BossTimer timer = timers.get(i);
            int col = i % 2;
            int row = i / 2;
            int cx = left + 14 + col * (cardW + 8);
            int cy = gridTop + row * (cardH + 6);
            context.fill(cx, cy, cx + cardW, cy + cardH, bgCard());
            int barColor = (i == selectedBossIndex) ? TEXT_AMBER : (timer.isReady(now) ? TEXT_GREEN : ACCENT_CRIMSON);
            context.fill(cx, cy, cx + 2, cy + cardH, barColor);
        }
    }

    private void renderCalculatorBackgrounds(DrawContext context, int left, int contentY) {
        int[] modeXs = {left + 14, left + 70, left + 134, left + 198, left + 242, left + 288, left + 356};
        int[] modeWs = {54, 62, 62, 42, 44, 66, 56};
        context.fill(modeXs[calcMode], contentY + 18, modeXs[calcMode] + modeWs[calcMode], contentY + 20, ACCENT_CRIMSON);

        int listX = left + 14;
        int listY = contentY + 44;
        int listW = 210;
        int rowH = 20;
        int visibleRows = 10;
        context.fill(listX, listY, listX + listW, listY + (visibleRows * rowH), bgCard());

        int rightX = left + 236;
        int topY = contentY + 24;
        int rightW = PANEL_W - 250;
        int panelH = 234;
        context.fill(rightX, topY, rightX + rightW, topY + panelH, bgCard());
        context.fill(rightX, topY, rightX + rightW, topY + 2, ACCENT_CRIMSON);

        if (calcMode == 4) {
            context.fill(rightX + 10, topY + 18, rightX + rightW - 10, topY + 66, bgCardAlt());
        } else if (calcMode == 5) {
            context.fill(rightX + 10, topY + 110, rightX + rightW - 10, topY + 196, bgCardAlt());
        } else if (calcMode != 3) {
            int resY = topY + 104;
            context.fill(rightX + 8, resY, rightX + rightW - 8, resY + 124, bgCardAlt());
            context.fill(rightX + 14, resY + 30, rightX + rightW - 14, resY + 31, BORDER_SUBTLE);
            context.fill(rightX + 14, resY + 71, rightX + rightW - 14, resY + 72, BORDER_SUBTLE);
        }
    }

    private void renderMarketTableBackgrounds(DrawContext context, int left, int contentY) {
        int activeX = showEthariaTable ? left + 14 : left + 70;
        int activeW = showEthariaTable ? 54 : 44;
        context.fill(activeX, contentY + 18, activeX + activeW, contentY + 20, ACCENT_CRIMSON);

        int tableY = contentY + 24;
        int tableW = PANEL_W - 28;
        context.fill(left + 14, tableY, left + 14 + tableW, tableY + 178, bgCard());

        int editY = contentY + 206;
        context.fill(left + 14, editY, left + PANEL_W - 14, editY + 50, bgCard());
        context.fill(left + 14, editY, left + 16, editY + 50, ACCENT_CRIMSON);
    }

    private void renderSettingsBackgrounds(DrawContext context, int left, int contentY) {
        int boxY = contentY + 98;
        context.fill(left + 14, boxY, left + PANEL_W - 14, boxY + 148, bgCard());
        context.fill(left + 14, boxY, left + 16, boxY + 148, ACCENT_CRIMSON);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);

        float scale = guiScale();
        int vMouseX = (int) toVirtual(mouseX);
        int vMouseY = (int) toVirtual(mouseY);

        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.scale(scale, scale);

        renderPanelBackgrounds(context);
        super.render(context, vMouseX, vMouseY, delta);

        int left = panelLeft();
        int contentY = panelTop() + 42;
        if (activeTab == 0) renderBossTimerTab(context, left, contentY);
        else if (activeTab == 1) renderCalculatorTab(context, left, contentY);
        else if (activeTab == 2) renderMarketTableTab(context, left, contentY);
        else renderSettingsTab(context, left, contentY);

        matrices.popMatrix();
    }

    private void renderBossTimerTab(DrawContext context, int left, int contentY) {
        long now = System.currentTimeMillis();

        context.drawText(this.textRenderer, "Precision That", left + 14, contentY + 2, TEXT_WHITE, true);
        context.drawText(this.textRenderer, "Commands", left + 98, contentY + 2, ACCENT_CRIMSON, true);
        context.drawText(this.textRenderer, "Siklus 1 jam / manual & deteksi chat otomatis.", left + 14, contentY + 14, TEXT_MUTED, false);

        if (!bossFeedback.isEmpty()) {
            int fw = this.textRenderer.getWidth(bossFeedback);
            context.drawText(this.textRenderer, bossFeedback, left + PANEL_W - 14 - fw, contentY + 2, TEXT_GREEN, false);
        }

        int midY = contentY + 48;
        int leftCardW = 248;
        int rightCardX = left + 14 + leftCardW + 8;

        ProxDataState.BossTimer spotlight = ProxDataState.get().getNextSpawnSpotlight(now);
        context.drawText(this.textRenderer, "NEXT SPAWN SPOTLIGHT", left + 22, midY + 6, TEXT_RED, false);
        context.drawText(this.textRenderer, spotlight.displayName, left + 22, midY + 19, TEXT_WHITE, true);
        context.drawText(this.textRenderer, spotlight.location, left + 22, midY + 30, TEXT_MUTED, false);

        context.fill(left + 22, midY + 41, left + 94, midY + 53, bgCardAlt());
        context.drawText(this.textRenderer, formatTimerText(spotlight, now), left + 43, midY + 43, getTimerColor(spotlight, now), true);

        int readyCount = ProxDataState.get().getReadyBossCount(now);
        int bursaCount = ProxDataState.get().getEthariaExchangeItems().size();
        int proxCount = ProxDataState.get().getProxRegulationItems().size();

        context.drawText(this.textRenderer, "SIAP", rightCardX + 12, midY + 8, TEXT_MUTED, false);
        context.drawText(this.textRenderer, readyCount + "/4", rightCardX + 12, midY + 20, readyCount > 0 ? TEXT_GREEN : TEXT_WHITE, true);

        context.drawText(this.textRenderer, "BURSA", rightCardX + 58, midY + 8, TEXT_MUTED, false);
        context.drawText(this.textRenderer, String.valueOf(bursaCount), rightCardX + 58, midY + 20, TEXT_WHITE, true);

        context.drawText(this.textRenderer, "PROX", rightCardX + 108, midY + 8, TEXT_MUTED, false);
        context.drawText(this.textRenderer, String.valueOf(proxCount), rightCardX + 108, midY + 20, TEXT_WHITE, true);

        context.drawText(this.textRenderer, "CLOUD: " + ProxDataState.get().getSyncStatus(), rightCardX + 12, midY + 40, TEXT_AMBER, false);

        int customY = contentY + 114;
        context.drawText(this.textRenderer, "MIN:", left + 166, customY + 5, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "DTK:", left + 226, customY + 5, TEXT_MUTED, false);

        int gridTop = contentY + 138;
        int cardW = 216;
        int cardH = 56;
        List<ProxDataState.BossTimer> timers = ProxDataState.get().getAllBossTimers();
        for (int i = 0; i < timers.size(); i++) {
            ProxDataState.BossTimer timer = timers.get(i);
            int col = i % 2;
            int row = i / 2;
            int cx = left + 14 + col * (cardW + 8);
            int cy = gridTop + row * (cardH + 6);

            context.drawText(this.textRenderer, timer.displayName, cx + 10, cy + 8, TEXT_WHITE, true);
            context.drawText(this.textRenderer, timer.location, cx + 10, cy + 20, TEXT_MUTED, false);

            String timeStr = formatTimerText(timer, now);
            int timeCol = getTimerColor(timer, now);
            context.drawText(this.textRenderer, timeStr, cx + 10, cy + 37, timeCol, true);

            String badge = (i == selectedBossIndex) ? "SELECTED" : (timer.spawnAt == null ? "UNSET" : (timer.isReady(now) ? "READY" : "COOLDOWN"));
            int bw = this.textRenderer.getWidth(badge);
            context.drawText(this.textRenderer, badge, cx + cardW - bw - 8, cy + 10, i == selectedBossIndex ? TEXT_AMBER : timeCol, false);
        }
    }

    private void renderCalculatorTab(DrawContext context, int left, int contentY) {
        if (!calcFeedback.isEmpty()) {
            int fw = this.textRenderer.getWidth(calcFeedback);
            context.drawText(this.textRenderer, calcFeedback, left + PANEL_W - 14 - fw, contentY + 28, TEXT_GREEN, false);
        }

        int listX = left + 14;
        int listY = contentY + 44;
        int listW = 210;
        int rowH = 20;
        int visibleRows = 10;

        if (calcMode == 4) {
            context.drawText(this.textRenderer, "PANDUAN KALKULATOR MATH", left + 14, contentY + 28, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "Kalkulator Standar", listX + 10, listY + 10, TEXT_WHITE, true);
            context.drawText(this.textRenderer, "• Operasi +, -, ×, ÷, desimal", listX + 10, listY + 28, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "• Tombol '(' = Hitung 10% (Tax)", listX + 10, listY + 44, TEXT_AMBER, false);
            context.drawText(this.textRenderer, "• Tombol ')' = Bagi 2 (÷2)", listX + 10, listY + 60, TEXT_GREEN, false);

            int rightX = left + 236;
            int topY = contentY + 24;
            int rightW = PANEL_W - 250;
            context.drawText(this.textRenderer, "MATH CALCULATOR", rightX + 10, topY + 6, TEXT_WHITE, true);
            String expr = mathPendingOp.isEmpty() ? "" : (formatPlainNumber(mathAccumulator) + " " + mathPendingOp);
            context.drawText(this.textRenderer, expr, rightX + 16, topY + 24, TEXT_MUTED, false);
            int valW = this.textRenderer.getWidth(mathCurrent);
            context.drawText(this.textRenderer, mathCurrent, rightX + rightW - 16 - valW, topY + 46, TEXT_GREEN, true);
            return;
        }

        if (calcMode == 5) {
            context.drawText(this.textRenderer, "RINGKASAN SPLIT PARTY", left + 14, contentY + 28, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "Pembagi Hasil Farming", listX + 10, listY + 10, TEXT_WHITE, true);
            context.drawText(this.textRenderer, "1. Klik 'Ambil Total Nota' atau", listX + 10, listY + 28, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "   ketik total V$ hasil jual.", listX + 10, listY + 40, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "2. Atur jumlah anggota party.", listX + 10, listY + 56, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "3. Atur potongan kas guild (%).", listX + 10, listY + 72, TEXT_MUTED, false);

            int rightX = left + 236;
            int topY = contentY + 24;
            context.drawText(this.textRenderer, "SPLIT LOOT PARTY", rightX + 10, topY + 6, TEXT_WHITE, true);
            context.drawText(this.textRenderer, "TOTAL LOOT (V$):", rightX + 10, topY + 18, TEXT_MUTED, false);

            String partyTxt = "PARTY: " + splitPartySize;
            int pw = this.textRenderer.getWidth(partyTxt);
            int centerBetweenBtns = rightX + 32 + (54 - pw) / 2;
            context.drawText(this.textRenderer, partyTxt, centerBetweenBtns, topY + 89, TEXT_WHITE, false);

            double totalPool = parseDoubleSafe(splitPoolField != null ? splitPoolField.getText() : splitPoolValue, 0.0);
            double taxAmt = totalPool * (splitGuildTaxPercent / 100.0);
            double netPool = totalPool - taxAmt;
            double perPerson = netPool / Math.max(1, splitPartySize);

            int boxY = topY + 114;
            context.drawText(this.textRenderer, "Potongan Kas (" + splitGuildTaxPercent + "%): V$" + MONEY_FMT.format(taxAmt), rightX + 16, boxY + 6, TEXT_AMBER, false);
            context.drawText(this.textRenderer, "Sisa Dibagi: V$" + MONEY_FMT.format(netPool), rightX + 16, boxY + 20, TEXT_WHITE, false);
            context.drawText(this.textRenderer, "PER ORANG (" + splitPartySize + "x):", rightX + 16, boxY + 42, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "V$" + MONEY_FMT.format(perPerson), rightX + 16, boxY + 56, TEXT_GREEN, true);
            return;
        }

        if (calcMode == 3) {
            List<ProxDataState.CraftingRecipe> recipes = getFilteredRecipes();
            if (recipes.isEmpty()) {
                context.drawText(this.textRenderer, "Item tidak ditemukan.", listX + 8, listY + 10, TEXT_MUTED, false);
                return;
            }
            int sel = Math.floorMod(selectedItemIndex, recipes.size());
            for (int r = 0; r < visibleRows; r++) {
                int idx = calcScrollOffset + r;
                if (idx >= recipes.size()) break;
                ProxDataState.CraftingRecipe rec = recipes.get(idx);
                int ry = listY + r * rowH;
                if (idx == sel) {
                    context.fill(listX, ry, listX + listW, ry + rowH - 1, bgCardAlt());
                    context.fill(listX, ry, listX + 2, ry + rowH - 1, ACCENT_CRIMSON);
                }
                context.drawText(this.textRenderer, rec.outputName(), listX + 8, ry + 6, TEXT_WHITE, false);
                String outStr = "x" + rec.outputCount();
                int ow = this.textRenderer.getWidth(outStr);
                context.drawText(this.textRenderer, outStr, listX + listW - ow - 6, ry + 6, TEXT_AMBER, false);
            }
            renderBomRightPanel(context, left + 236, contentY + 24, recipes.get(sel));
        } else {
            List<ProxDataState.MarketItem> items = getCalcMarketItems();
            if (items.isEmpty()) {
                String emptyMsg = (calcMode == 6)
                    ? "Belum ada item regulasi pribadi."
                    : "Item tidak ditemukan.";
                context.drawText(this.textRenderer, emptyMsg, listX + 8, listY + 10, TEXT_MUTED, false);
                return;
            }
            int sel = Math.floorMod(selectedItemIndex, items.size());
            for (int r = 0; r < visibleRows; r++) {
                int idx = calcScrollOffset + r;
                if (idx >= items.size()) break;
                ProxDataState.MarketItem item = items.get(idx);
                int ry = listY + r * rowH;
                if (idx == sel) {
                    context.fill(listX, ry, listX + listW, ry + rowH - 1, bgCardAlt());
                    context.fill(listX, ry, listX + 2, ry + rowH - 1, ACCENT_CRIMSON);
                }
                String name = item.name();
                if (name.length() > 21) name = name.substring(0, 20) + ".";
                context.drawText(this.textRenderer, name, listX + 8, ry + 6, TEXT_WHITE, false);
                String priceStr = "V$" + MONEY_FMT.format(getCalcUnitPrice(item));
                int pw = this.textRenderer.getWidth(priceStr);
                context.drawText(this.textRenderer, priceStr, listX + listW - pw - 6, ry + 6, TEXT_GREEN, false);
            }
            renderCalcRightPanel(context, left + 236, contentY + 24, items.get(sel));
        }
    }

    private void renderCalcRightPanel(DrawContext context, int rightX, int topY, ProxDataState.MarketItem item) {
        String title = item.name();
        if (title.length() > 24) title = title.substring(0, 23) + ".";
        context.drawText(this.textRenderer, title, rightX + 8, topY + 6, TEXT_WHITE, true);
        context.drawText(this.textRenderer, "V$", rightX + 92, topY + 22, TEXT_MUTED, false);

        context.drawText(this.textRenderer, "STACK (x64)", rightX + 8, topY + 36, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "EACH (x1)", rightX + 114, topY + 36, TEXT_MUTED, false);

        int stacks = parseIntSafe(stackField != null ? stackField.getText() : stackValue, 0);
        int each = parseIntSafe(eachField != null ? eachField.getText() : eachValue, 0);
        long totalUnits = ((long) stacks * 64L) + each;
        double unitPrice = parseDoubleSafe(customPriceField != null ? customPriceField.getText() : customPriceValue, getCalcUnitPrice(item));
        double subtotal = totalUnits * unitPrice;

        int resY = topY + 104;

        context.drawText(this.textRenderer, "SUBTOTAL (" + totalUnits + " pcs):", rightX + 14, resY + 5, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "V$" + MONEY_FMT.format(subtotal), rightX + 14, resY + 17, tradeIsSell ? TEXT_GREEN : TEXT_AMBER, true);

        List<ProxDataState.ReceiptRow> rows = ProxDataState.get().getReceiptRows();
        double sumSell = 0;
        double sumBuy = 0;
        for (ProxDataState.ReceiptRow r : rows) {
            if ("JUAL".equals(r.type())) sumSell += r.subtotal();
            else sumBuy += r.subtotal();
        }
        double net = sumSell - sumBuy;

        context.drawText(this.textRenderer, "JUAL (+): V$" + MONEY_FMT.format(sumSell), rightX + 14, resY + 35, TEXT_GREEN, false);
        context.drawText(this.textRenderer, "BELI (-): V$" + MONEY_FMT.format(sumBuy), rightX + 14, resY + 46, TEXT_AMBER, false);
        context.drawText(this.textRenderer, "LABA: " + (net >= 0 ? "+" : "") + "V$" + MONEY_FMT.format(net), rightX + 14, resY + 59, net >= 0 ? TEXT_GREEN : TEXT_RED, true);

        int visibleReceiptRows = 3;
        int maxScroll = Math.max(0, rows.size() - visibleReceiptRows);
        if (receiptScrollOffset > maxScroll) receiptScrollOffset = maxScroll;

        String rangeLabel = rows.isEmpty()
            ? "RINCIAN NOTA (0):"
            : "NOTA " + (receiptScrollOffset + 1) + "-" + Math.min(rows.size(), receiptScrollOffset + visibleReceiptRows) + "/" + rows.size() + ":";
        context.drawText(this.textRenderer, rangeLabel, rightX + 14, resY + 76, TEXT_MUTED, false);

        if (rows.isEmpty()) {
            context.drawText(this.textRenderer, "- Belum ada item masuk -", rightX + 14, resY + 90, TEXT_MUTED, false);
        } else {
            int lineY = resY + 89;
            for (int r = 0; r < visibleReceiptRows; r++) {
                int idx = receiptScrollOffset + r;
                if (idx >= rows.size()) break;
                ProxDataState.ReceiptRow row = rows.get(idx);
                String tag = "JUAL".equals(row.type()) ? "+" : "-";
                String itemShort = row.itemName().length() > 11 ? row.itemName().substring(0, 10) + "." : row.itemName();
                String line = (idx + 1) + "." + tag + itemShort + " " + row.totalPcs() + "p V$" + MONEY_FMT.format(row.subtotal());
                context.drawText(this.textRenderer, line, rightX + 14, lineY, "JUAL".equals(row.type()) ? TEXT_GREEN : TEXT_AMBER, false);
                lineY += 10;
            }
        }
    }

    private void renderBomRightPanel(DrawContext context, int rightX, int topY, ProxDataState.CraftingRecipe recipe) {
        int rightW = PANEL_W - 250;

        context.drawText(this.textRenderer, recipe.outputName(), rightX + 8, topY + 6, TEXT_WHITE, true);
        context.drawText(this.textRenderer, "JUMLAH BATCH:", rightX + 8, topY + 24, TEXT_MUTED, false);

        int batches = Math.max(1, parseIntSafe(batchField != null ? batchField.getText() : batchValue, 1));
        int totalOut = batches * recipe.outputCount();
        double totalSell = batches * recipe.sellPriceEach();
        context.drawText(this.textRenderer, "Out: " + totalOut + "pcs (" + batches + "x) | V$" + MONEY_FMT.format(totalSell), rightX + 8, topY + 40, TEXT_GREEN, false);

        int matY = topY + 54;
        List<ProxDataState.RecipeIngredient> ings = recipe.ingredients();
        for (int i = 0; i < Math.min(11, ings.size()); i++) {
            ProxDataState.RecipeIngredient ing = ings.get(i);
            int qty = ing.quantity() * batches;
            int s = qty / 64;
            int e = qty % 64;
            String qStr = s > 0 ? (s + "s+" + e + "e") : (e + "e");

            int iy = matY + i * 13;
            context.drawText(this.textRenderer, ing.name(), rightX + 8, iy, TEXT_WHITE, false);
            int qw = this.textRenderer.getWidth(qStr);
            context.drawText(this.textRenderer, qStr, rightX + rightW - qw - 8, iy, TEXT_AMBER, false);
        }
    }

    private void renderMarketTableTab(DrawContext context, int left, int contentY) {
        List<ProxDataState.MarketItem> items = getTableItems();
        int sel = items.isEmpty() ? 0 : Math.floorMod(tableSelectedIndex, items.size());

        int tableY = contentY + 24;
        int tableW = PANEL_W - 28;
        int rowH = 19;

        context.drawText(this.textRenderer, "ITEM (KLIK UNTUK EDIT)", left + 22, tableY + 6, TEXT_MUTED, false);
        context.drawText(this.textRenderer, showEthariaTable ? "TIER" : "KATEGORI", left + 195, tableY + 6, TEXT_MUTED, false);
        context.drawText(this.textRenderer, showEthariaTable ? "HARGA / EACH" : "BELI  /  JUAL", left + 335, tableY + 6, TEXT_MUTED, false);

        int rowsStartY = tableY + 20;
        if (items.isEmpty()) {
            context.drawText(this.textRenderer, "Tidak ada barang yang cocok dengan filter.", left + 22, rowsStartY + 12, TEXT_MUTED, false);
        } else {
            for (int i = 0; i < 8; i++) {
                int idx = tableScrollOffset + i;
                if (idx >= items.size()) break;
                ProxDataState.MarketItem item = items.get(idx);
                int ry = rowsStartY + i * rowH;
                if (idx == sel) {
                    context.fill(left + 16, ry, left + 12 + tableW, ry + rowH - 1, bgCardAlt());
                    context.fill(left + 16, ry, left + 18, ry + rowH - 1, ACCENT_CRIMSON);
                } else if (i % 2 == 0) {
                    context.fill(left + 16, ry, left + 12 + tableW, ry + rowH - 1, ProxConfigManager.get().transparentUi ? 0x44171B24 : 0xFF171B24);
                }
                context.drawText(this.textRenderer, item.name(), left + 22, ry + 5, TEXT_WHITE, false);
                context.drawText(this.textRenderer, item.tier(), left + 195, ry + 5, TEXT_AMBER, false);

                String pStr = showEthariaTable
                    ? ("V$" + MONEY_FMT.format(item.sellPrice))
                    : ("V$" + MONEY_FMT.format(item.buyPrice) + " / V$" + MONEY_FMT.format(item.sellPrice));
                context.drawText(this.textRenderer, pStr, left + 335, ry + 5, TEXT_GREEN, false);
            }
        }

        int editY = contentY + 206;
        if (!items.isEmpty()) {
            ProxDataState.MarketItem selected = items.get(sel);
            context.drawText(this.textRenderer, "EDIT: " + selected.name(), left + 24, editY + 6, TEXT_WHITE, true);
            context.drawText(this.textRenderer, showEthariaTable ? "HARGA V$:" : "BELI V$:", left + 24, editY + 24, TEXT_MUTED, false);
            if (!showEthariaTable) {
                context.drawText(this.textRenderer, "JUAL:", left + 210, editY + 24, TEXT_MUTED, false);
            }
            if (!bursaFeedback.isEmpty()) {
                int fw = this.textRenderer.getWidth(bursaFeedback);
                context.drawText(this.textRenderer, bursaFeedback, left + PANEL_W - 22 - fw, editY + 6, TEXT_AMBER, false);
            }
        }
    }

    private void renderSettingsTab(DrawContext context, int left, int contentY) {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();

        context.drawText(this.textRenderer, "ROOM CODE", left + 14, contentY + 4, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "IGN MINECRAFT", left + 162, contentY + 4, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "PIN DISCORD", left + 330, contentY + 4, TEXT_MUTED, false);

        int boxY = contentY + 98;
        boolean verified = ProxDataState.get().isAccountVerified();
        context.drawText(this.textRenderer, "AKUN: " + ProxDataState.get().getAccountStatusMsg(), left + 24, boxY + 12, verified ? TEXT_GREEN : TEXT_AMBER, true);
        context.drawText(this.textRenderer, "STATUS CLOUD: " + ProxDataState.get().getSyncStatus(), left + 24, boxY + 28, TEXT_WHITE, false);
        context.drawText(this.textRenderer, "SKALA GUI: " + String.format(Locale.US, "%.1fx", cfg.guiScale) + " (Tombol -/+ atau Ctrl+Scroll)", left + 24, boxY + 44, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "HUD [O]: " + (cfg.showHud ? "ON" : "OFF") + " | SKALA HUD: " + String.format(Locale.US, "%.1fx", cfg.hudScale), left + 24, boxY + 60, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "KEAMANAN: Endpoint Firebase & Webhook disembunyikan dari GUI.", left + 24, boxY + 80, TEXT_MUTED, false);
        if (!settingsFeedback.isEmpty()) {
            context.drawText(this.textRenderer, settingsFeedback, left + 24, boxY + 100, TEXT_GREEN, false);
        }
    }

    private static String formatTimerText(ProxDataState.BossTimer timer, long now) {
        if (timer.spawnAt == null) return "--:--";
        long rem = timer.getRemainingMs(now);
        if (rem <= 0L) return "SPAWN!";
        long totalSec = rem / 1000L;
        return String.format("%02d:%02d", totalSec / 60L, totalSec % 60L);
    }

    private static int getTimerColor(ProxDataState.BossTimer timer, long now) {
        if (timer.spawnAt == null) return TEXT_MUTED;
        long rem = timer.getRemainingMs(now);
        if (rem <= 0L) return TEXT_RED;
        if (rem < 300_000L) return TEXT_AMBER;
        return TEXT_WHITE;
    }

    private static String getActorName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null) {
            return client.getSession().getUsername();
        }
        return "Player";
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        boolean ctrlDown = InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)
            || InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_RIGHT_CONTROL);
        if (ctrlDown) {
            adjustGuiScale(verticalAmount > 0 ? 0.1f : -0.1f);
            return true;
        }

        double vx = toVirtual(mouseX);
        if (activeTab == 1 && (calcMode <= 3 || calcMode == 6)) {
            int left = panelLeft();
            int rightX = left + 236;
            if (vx >= rightX && calcMode != 3) {
                int max = Math.max(0, ProxDataState.get().getReceiptRows().size() - 3);
                if (verticalAmount < 0 && receiptScrollOffset < max) {
                    receiptScrollOffset++;
                    return true;
                } else if (verticalAmount > 0 && receiptScrollOffset > 0) {
                    receiptScrollOffset--;
                    return true;
                }
            }
            int max = Math.max(0, getLeftListSize() - 10);
            if (verticalAmount < 0 && calcScrollOffset < max) {
                calcScrollOffset++;
                return true;
            } else if (verticalAmount > 0 && calcScrollOffset > 0) {
                calcScrollOffset--;
                return true;
            }
        } else if (activeTab == 2) {
            int max = Math.max(0, getTableItems().size() - 8);
            if (verticalAmount < 0 && tableScrollOffset < max) {
                tableScrollOffset++;
                return true;
            } else if (verticalAmount > 0 && tableScrollOffset > 0) {
                tableScrollOffset--;
                return true;
            }
        }
        return super.mouseScrolled(vx, toVirtual(mouseY), horizontalAmount, verticalAmount);
    }

    private static boolean isDecimalInput(String s) {
        if (s.isEmpty()) return true;
        int dots = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.' || c == ',') {
                dots++;
                if (dots > 1) return false;
            } else if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }

    private static String formatPlainNumber(double val) {
        if (val == Math.floor(val)) return String.valueOf((long) val);
        return String.format(Locale.US, "%.2f", val).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static double parseDoubleSafe(String raw, double fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Math.max(0.0, Double.parseDouble(raw.trim().replace(',', '.')));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int parseIntSafe(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static final class BlackButtonWidget extends ClickableWidget {
        private static final int FILL_NORM = 0xFF3A3F48;
        private static final int FILL_HOVER = 0xFF4A505C;
        private static final int FILL_DISABLED = 0xFF23272E;
        private static final int BORDER_NORM = 0xFF525866;
        private static final int BORDER_HOVER = 0xFF6B7384;
        private static final int BORDER_DISABLED = 0xFF343942;

        private final ButtonWidget.PressAction onPress;

        BlackButtonWidget(int x, int y, int width, int height, Text message, ButtonWidget.PressAction onPress) {
            super(x, y, width, height, message);
            this.onPress = onPress;
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();

            boolean hovered = this.active && this.isHovered();
            int fill = !this.active ? FILL_DISABLED : (hovered ? FILL_HOVER : FILL_NORM);
            int border = !this.active ? BORDER_DISABLED : (hovered ? BORDER_HOVER : BORDER_NORM);

            context.fill(x, y, x + w, y + h, fill);
            context.fill(x, y, x + w, y + 1, border);
            context.fill(x, y + h - 1, x + w, y + h, border);
            context.fill(x, y, x + 1, y + h, border);
            context.fill(x + w - 1, y, x + w, y + h, border);

            var tr = MinecraftClient.getInstance().textRenderer;
            Text label = this.getMessage();
            int textColor = !this.active ? TEXT_MUTED : (hovered ? TEXT_WHITE : TEXT_BTN);
            int textY = y + (h - 8) / 2;
            int textWidth = tr.getWidth(label);
            int avail = Math.max(1, w - 6);

            if (textWidth <= avail) {
                int textX = x + (w - textWidth) / 2;
                context.drawText(tr, label, textX, textY, textColor, true);
            } else {
                context.enableScissor(x + 3, y + 1, x + w - 3, y + h - 1);
                context.drawText(tr, label, x + 3, textY, textColor, true);
                context.disableScissor();
            }
        }

        @Override
        public void onClick(Click click, boolean doubled) {
            if (this.active && this.onPress != null) {
                this.onPress.onPress(null);
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            this.appendDefaultNarrations(builder);
        }
    }
}