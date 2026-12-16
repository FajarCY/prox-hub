package com.prox.hub.gui;

import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.hud.BossTimerHud;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

public class ProxEconomyScreen extends Screen {
    private static final int BORDER_SUBTLE = 0xFF262B38;
    private static final int ACCENT_CRIMSON = 0xFFDC2626;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_MUTED = 0xFF9CA3AF;
    private static final int TEXT_GREEN = 0xFF22C55E;
    private static final int TEXT_AMBER = 0xFFF59E0B;
    private static final int TEXT_RED = 0xFFEF4444;

    private static final int PANEL_W = 468;
    private static final int PANEL_H = 316;

    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private int activeTab = 0; // 0=Boss Timer, 1=Kalkulator, 2=Bursa, 3=Cloud & Akun

    private boolean draggingWindow = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    // Tab 0 (Custom Boss Timer)
    private int selectedBossIndex = 0;
    private TextFieldWidget customBossMinField;
    private TextFieldWidget customBossSecField;
    private String customBossMinVal = "45";
    private String customBossSecVal = "00";
    private String bossFeedback = "";

    // Tab 1 (Kalkulator: 0=Etharia, 1=PROX Jual, 2=PROX Beli, 3=BOM Craft, 4=Math, 5=Split Loot)
    private int calcMode = 0;
    private int selectedItemIndex = 0;
    private int calcScrollOffset = 0;
    private int receiptScrollOffset = 0;
    private boolean tradeIsSell = true;
    private TextFieldWidget customPriceField;
    private TextFieldWidget stackField;
    private TextFieldWidget eachField;
    private TextFieldWidget batchField;
    private String customPriceValue = "2.2";
    private String stackValue = "1";
    private String eachValue = "0";
    private String batchValue = "1";
    private String calcFeedback = "";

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

    // Tab 2 (Bursa)
    private boolean showEthariaTable = true;
    private int tableScrollOffset = 0;
    private int tableSelectedIndex = 0;
    private TextFieldWidget editBuyOrEthField;
    private TextFieldWidget editSellField;
    private String bursaFeedback = "";

    // Tab 3 (Cloud, Akun PIN & HUD)
    private TextFieldWidget firebaseUrlField;
    private TextFieldWidget roomCodeField;
    private TextFieldWidget memberIgnField;
    private TextFieldWidget memberPinField;
    private TextFieldWidget webhookUrlField;
    private String settingsFeedback = "";

    public ProxEconomyScreen() {
        super(Text.literal("PROX Dungeon & Economy Studio"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int bgWindow() {
        return ProxConfigManager.get().transparentUi ? 0x880E1015 : 0xF50E1015;
    }

    private int bgCard() {
        return ProxConfigManager.get().transparentUi ? 0x77151821 : 0xFF151821;
    }

    private int bgCardAlt() {
        return ProxConfigManager.get().transparentUi ? 0x881A1E29 : 0xFF1A1E29;
    }

    private int panelLeft() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        if (cfg.panelX < 0) return Math.max(0, (this.width - PANEL_W) / 2);
        return Math.max(0, Math.min(Math.max(0, this.width - PANEL_W), cfg.panelX));
    }

    private int panelTop() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        if (cfg.panelY < 0) return Math.max(0, (this.height - PANEL_H) / 2);
        return Math.max(0, Math.min(Math.max(0, this.height - PANEL_H), cfg.panelY));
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
    }

    private void syncPriceFieldFromSelected() {
        if (calcMode >= 3) return;
        List<ProxDataState.MarketItem> items = getCalcMarketItems();
        if (items.isEmpty()) return;
        int idx = Math.floorMod(selectedItemIndex, items.size());
        ProxDataState.MarketItem item = items.get(idx);
        customPriceValue = formatPlainNumber(getCalcUnitPrice(item));
        if (customPriceField != null) customPriceField.setText(customPriceValue);
    }

    private List<ProxDataState.MarketItem> getCalcMarketItems() {
        return (calcMode == 0)
            ? ProxDataState.get().getEthariaExchangeItems()
            : ProxDataState.get().getProxRegulationItems();
    }

    private double getCalcUnitPrice(ProxDataState.MarketItem item) {
        if (calcMode == 0 || calcMode == 1) return item.sellPrice;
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
        this.firebaseUrlField = null;
        this.roomCodeField = null;
        this.memberIgnField = null;
        this.memberPinField = null;
        this.webhookUrlField = null;
        this.customBossMinField = null;
        this.customBossSecField = null;

        int left = panelLeft();
        int top = panelTop();
        int navY = top + 11;

        addDrawableChild(ButtonWidget.builder(Text.literal("Boss Timer"), btn -> switchTab(0))
            .dimensions(left + 120, navY, 64, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Kalkulator"), btn -> switchTab(1))
            .dimensions(left + 187, navY, 64, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Bursa"), btn -> switchTab(2))
            .dimensions(left + 254, navY, 44, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Akun & HUD"), btn -> switchTab(3))
            .dimensions(left + 301, navY, 70, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("↻"), btn -> {
            if (!ProxConfigManager.get().autoConnectFirebase) {
                calcFeedback = "Cloud masih offline (Aktifkan di Akun & HUD)";
                bursaFeedback = calcFeedback;
                return;
            }
            calcFeedback = "Menyegarkan...";
            ProxFirebaseClient.pullRoomAsync();
            ProxFirebaseClient.pullEconomyAsync().thenAccept(ok -> {
                MinecraftClient.getInstance().execute(() -> {
                    syncPriceFieldFromSelected();
                    rebuildWidgets();
                    calcFeedback = ok ? "Cloud diperbarui!" : "Sync gagal.";
                    bursaFeedback = calcFeedback;
                });
            });
        }).dimensions(left + 375, navY, 20, 18).build());

        String badge = ProxDataState.get().isAccountVerified()
            ? ProxDataState.get().getVerifiedMemberName()
            : "OFFLINE";
        if (badge.length() > 9) badge = badge.substring(0, 9);
        addDrawableChild(ButtonWidget.builder(Text.literal(badge), btn -> switchTab(3))
            .dimensions(left + 398, navY, 60, 18).build());

        int contentY = top + 42;
        if (activeTab == 0) initBossTimerTab(left, contentY);
        else if (activeTab == 1) initCalculatorTab(left, contentY);
        else if (activeTab == 2) initMarketTableTab(left, contentY);
        else initSettingsTab(left, contentY);
    }

    private void initBossTimerTab(int left, int contentY) {
        int actionY = contentY + 26;
        addDrawableChild(ButtonWidget.builder(Text.literal("Login Akun & Cloud"), btn -> switchTab(3))
            .dimensions(left + 14, actionY, 122, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Tes Audio Respawn"), btn -> BossTimerHud.playBellSound())
            .dimensions(left + 142, actionY, 118, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Geser & Skala HUD"), btn ->
            MinecraftClient.getInstance().setScreen(new HudDragScreen(this))
        ).dimensions(left + 266, actionY, 120, 18).build());

        // Baris Custom Timer Manual untuk Boss Terpilih
        List<ProxDataState.BossDefinition> bosses = ProxDataState.BOSSES;
        ProxDataState.BossDefinition selectedBoss = bosses.get(Math.floorMod(selectedBossIndex, bosses.size()));

        int customY = contentY + 114;
        addDrawableChild(ButtonWidget.builder(Text.literal("Target: " + selectedBoss.displayName()), btn -> {
            selectedBossIndex = (selectedBossIndex + 1) % bosses.size();
            rebuildWidgets();
        }).dimensions(left + 14, customY, 152, 18).build());

        customBossMinField = new TextFieldWidget(this.textRenderer, left + 194, customY, 34, 18, Text.literal("Min"));
        customBossMinField.setMaxLength(3);
        customBossMinField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        customBossMinField.setText(customBossMinVal);
        addDrawableChild(customBossMinField);

        customBossSecField = new TextFieldWidget(this.textRenderer, left + 254, customY, 34, 18, Text.literal("Sec"));
        customBossSecField.setMaxLength(2);
        customBossSecField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        customBossSecField.setText(customBossSecVal);
        addDrawableChild(customBossSecField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Set Timer"), btn -> {
            int mins = parseIntSafe(customBossMinField.getText(), 0);
            int secs = Math.min(59, parseIntSafe(customBossSecField.getText(), 0));
            ProxFirebaseClient.pushBossCustomTimerAsync(selectedBoss.key(), mins, secs, getActorName());
            bossFeedback = selectedBoss.displayName() + " diatur ke " + mins + "m " + secs + "s";
        }).dimensions(left + 294, customY, 76, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Clear"), btn -> {
            ProxDataState.get().clearBossTimer(selectedBoss.key());
            bossFeedback = selectedBoss.displayName() + " di-clear.";
        }).dimensions(left + 374, customY, 80, 18).build());

        // Grid 4 Kartu Boss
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

            addDrawableChild(ButtonWidget.builder(Text.literal("Pilih"), btn -> {
                selectedBossIndex = idx;
                rebuildWidgets();
            }).dimensions(cx + cardW - 102, cy + 32, 42, 18).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("Reset 1h"), btn -> {
                ProxFirebaseClient.pushBossResetAsync(def.key(), getActorName());
                bossFeedback = def.displayName() + " reset 60:00";
            }).dimensions(cx + cardW - 56, cy + 32, 48, 18).build());
        }
    }

    private void initCalculatorTab(int left, int contentY) {
        // 6 Mode Pill Buttons di atas
        addDrawableChild(ButtonWidget.builder(Text.literal("Etharia"), btn -> switchCalcMode(0))
            .dimensions(left + 14, contentY, 64, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("PROX Jual"), btn -> switchCalcMode(1))
            .dimensions(left + 81, contentY, 68, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("PROX Beli"), btn -> switchCalcMode(2))
            .dimensions(left + 152, contentY, 68, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("BOM"), btn -> switchCalcMode(3))
            .dimensions(left + 223, contentY, 48, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Math"), btn -> switchCalcMode(4))
            .dimensions(left + 274, contentY, 52, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Split Loot"), btn -> switchCalcMode(5))
            .dimensions(left + 329, contentY, 72, 18).build());

        if (calcMode <= 3) {
            addDrawableChild(ButtonWidget.builder(Text.literal("▲"), btn -> {
                if (calcScrollOffset > 0) calcScrollOffset--;
            }).dimensions(left + 178, contentY + 24, 22, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▼"), btn -> {
                int max = Math.max(0, getLeftListSize() - 10);
                if (calcScrollOffset < max) calcScrollOffset++;
            }).dimensions(left + 202, contentY + 24, 22, 16).build());
        }

        int rightX = left + 236;
        int rightW = PANEL_W - 250; // 218
        int topY = contentY + 24;

        if (calcMode == 4) {
            // Mode Math Calculator Biasa (Keypad di kanan)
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
                    addDrawableChild(ButtonWidget.builder(Text.literal(k), btn -> handleMathKey(k))
                        .dimensions(startX + c * (btnW + 4), startY + r * (btnH + 3), btnW, btnH).build());
                }
            }
        } else if (calcMode == 5) {
            // Mode Split Loot Party
            splitPoolField = new TextFieldWidget(this.textRenderer, rightX + 10, topY + 28, rightW - 20, 18, Text.literal("Total Loot"));
            splitPoolField.setMaxLength(14);
            splitPoolField.setTextPredicate(ProxEconomyScreen::isDecimalInput);
            splitPoolField.setText(splitPoolValue);
            addDrawableChild(splitPoolField);

            addDrawableChild(ButtonWidget.builder(Text.literal("Ambil Total Nota"), btn -> {
                double net = Math.max(0.0, ProxDataState.get().getReceiptNetTotal());
                splitPoolValue = formatPlainNumber(net);
                splitPoolField.setText(splitPoolValue);
            }).dimensions(rightX + 10, topY + 50, rightW - 20, 16).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("-"), btn -> {
                if (splitPartySize > 1) splitPartySize--;
            }).dimensions(rightX + 10, topY + 84, 24, 18).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("+"), btn -> {
                if (splitPartySize < 15) splitPartySize++;
            }).dimensions(rightX + 82, topY + 84, 24, 18).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("Tax -5%"), btn -> {
                splitGuildTaxPercent = Math.max(0, splitGuildTaxPercent - 5);
            }).dimensions(rightX + 114, topY + 84, 46, 18).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Tax +5%"), btn -> {
                splitGuildTaxPercent = Math.min(50, splitGuildTaxPercent + 5);
            }).dimensions(rightX + 162, topY + 84, 46, 18).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("Kirim Laporan Split ke Discord"), btn -> {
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
            }).dimensions(rightX + 10, topY + 204, rightW - 20, 20).build());
        } else if (calcMode == 3) {
            batchField = new TextFieldWidget(this.textRenderer, rightX + 86, topY + 20, 66, 16, Text.literal("Batch"));
            batchField.setMaxLength(4);
            batchField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            batchField.setText(batchValue);
            addDrawableChild(batchField);

            addDrawableChild(ButtonWidget.builder(Text.literal("+1"), btn -> {
                int cur = parseIntSafe(batchField.getText(), 1);
                batchField.setText(String.valueOf(cur + 1));
            }).dimensions(rightX + 156, topY + 20, 26, 16).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("1x"), btn -> batchField.setText("1"))
                .dimensions(rightX + 184, topY + 20, 26, 16).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("+ Simpan BOM"), btn -> saveCurrentBomToCloud())
                .dimensions(rightX + 8, topY + 212, 128, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Reset BOM"), btn -> {
                ProxDataState.get().clearBomOrders();
                ProxFirebaseClient.economyChanged();
                calcFeedback = "BOM direset.";
            }).dimensions(rightX + 140, topY + 212, 70, 16).build());
        } else {
            addDrawableChild(ButtonWidget.builder(Text.literal(tradeIsSell ? "JUAL (+)" : "BELI (-)"), btn -> {
                tradeIsSell = !tradeIsSell;
                btn.setMessage(Text.literal(tradeIsSell ? "JUAL (+)" : "BELI (-)"));
            }).dimensions(rightX + 8, topY + 18, 64, 16).build());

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

            addDrawableChild(ButtonWidget.builder(Text.literal("+16"), btn -> addEachAmount(16))
                .dimensions(rightX + 8, topY + 66, 46, 15).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("+32"), btn -> addEachAmount(32))
                .dimensions(rightX + 58, topY + 66, 46, 15).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("+1s"), btn -> addStackAmount(1))
                .dimensions(rightX + 108, topY + 66, 50, 15).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Clr"), btn -> {
                stackValue = "0";
                eachValue = "0";
                if (stackField != null) stackField.setText("0");
                if (eachField != null) eachField.setText("0");
            }).dimensions(rightX + 162, topY + 66, 48, 15).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("+ Nota"), btn -> addCurrentToLedger())
                .dimensions(rightX + 8, topY + 84, 54, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Hapus"), btn -> {
                if (ProxDataState.get().removeLastReceiptRow()) {
                    clampReceiptScroll();
                    calcFeedback = "Item terakhir dihapus.";
                    ProxFirebaseClient.economyChanged();
                } else {
                    calcFeedback = "Nota masih kosong.";
                }
            }).dimensions(rightX + 65, topY + 84, 44, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Reset"), btn -> {
                ProxDataState.get().clearReceiptRows();
                receiptScrollOffset = 0;
                ProxFirebaseClient.economyChanged();
                calcFeedback = "Nota direset.";
            }).dimensions(rightX + 112, topY + 84, 42, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Discord"), btn -> {
                if (ProxDataState.get().getReceiptRows().isEmpty()) {
                    calcFeedback = "Nota masih kosong!";
                    return;
                }
                calcFeedback = "Mengirim ke Discord...";
                ProxFirebaseClient.sendReceiptToDiscordAsync(getActorName()).thenAccept(ok ->
                    calcFeedback = ok ? "Nota terkirim ke Discord!" : "Gagal kirim ke Discord."
                );
            }).dimensions(rightX + 157, topY + 84, 53, 16).build());

            int resY = topY + 104;
            addDrawableChild(ButtonWidget.builder(Text.literal("▲"), btn -> {
                if (receiptScrollOffset > 0) receiptScrollOffset--;
            }).dimensions(rightX + rightW - 44, resY + 74, 17, 13).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▼"), btn -> {
                int max = Math.max(0, ProxDataState.get().getReceiptRows().size() - 3);
                if (receiptScrollOffset < max) receiptScrollOffset++;
            }).dimensions(rightX + rightW - 26, resY + 74, 17, 13).build());
        }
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
            case "+", "-", "×", "÷" -> {
                applyMathOperator(key);
            }
            case "=" -> {
                applyMathOperator("");
            }
            case "(", ")" -> {
                // Quick shortcut % / divide by 2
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
        syncPriceFieldFromSelected();
        rebuildWidgets();
    }

    private void saveCurrentBomToCloud() {
        List<ProxDataState.CraftingRecipe> recipes = ProxDataState.get().getCraftingRecipes();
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
        String src = (calcMode == 0) ? "Etharia" : (calcMode == 1 ? "PROX Jual" : "PROX Beli");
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
        addDrawableChild(ButtonWidget.builder(Text.literal("Etharia Guild"), btn -> {
            showEthariaTable = true;
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
            bursaFeedback = "";
            rebuildWidgets();
        }).dimensions(left + 14, contentY, 96, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("PROX Regulasi"), btn -> {
            showEthariaTable = false;
            tableScrollOffset = 0;
            tableSelectedIndex = 0;
            bursaFeedback = "";
            rebuildWidgets();
        }).dimensions(left + 114, contentY, 96, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Reset Default"), btn -> {
            if (!ensureUnlockedForEdit()) return;
            if (showEthariaTable) ProxDataState.get().resetEthariaDefaults();
            else ProxDataState.get().resetProxDefaults();
            ProxFirebaseClient.economyChanged();
            bursaFeedback = "Default tersimpan.";
            rebuildWidgets();
        }).dimensions(left + 216, contentY, 90, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("▲"), btn -> {
            if (tableScrollOffset > 0) tableScrollOffset--;
        }).dimensions(left + PANEL_W - 62, contentY, 22, 18).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("▼"), btn -> {
            List<ProxDataState.MarketItem> items = getTableItems();
            int max = Math.max(0, items.size() - 8);
            if (tableScrollOffset < max) tableScrollOffset++;
        }).dimensions(left + PANEL_W - 36, contentY, 22, 18).build());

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

            addDrawableChild(ButtonWidget.builder(Text.literal("Tier: " + selected.tier), btn -> {
                if (!ensureUnlockedForEdit()) return;
                selected.tier = switch (selected.tier) {
                    case "LOW" -> "MEDIUM";
                    case "MEDIUM" -> "HIGH";
                    default -> "LOW";
                };
                btn.setMessage(Text.literal("Tier: " + selected.tier));
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tier " + selected.name + " -> " + selected.tier;
            }).dimensions(left + 214, editY + 14, 110, 18).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("Simpan Harga"), btn -> {
                if (!ensureUnlockedForEdit()) return;
                double newP = parseDoubleSafe(editBuyOrEthField.getText(), selected.sellPrice);
                selected.buyPrice = newP;
                selected.sellPrice = newP;
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tersimpan: " + selected.name + " = V$" + MONEY_FMT.format(newP);
            }).dimensions(left + 332, editY + 14, 112, 18).build());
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

            addDrawableChild(ButtonWidget.builder(Text.literal("Simpan Harga"), btn -> {
                if (!ensureUnlockedForEdit()) return;
                selected.buyPrice = parseDoubleSafe(editBuyOrEthField.getText(), selected.buyPrice);
                selected.sellPrice = parseDoubleSafe(editSellField.getText(), selected.sellPrice);
                ProxFirebaseClient.economyChanged();
                bursaFeedback = "Tersimpan: " + selected.name;
            }).dimensions(left + 324, editY + 14, 120, 18).build());
        }
    }

    private boolean ensureUnlockedForEdit() {
        if (!ProxConfigManager.get().autoConnectFirebase) {
            return true; // Mode lokal bebas edit
        }
        if (!ProxDataState.get().isAccountVerified()) {
            bursaFeedback = "TERKUNCI! Login IGN + PIN di tab Akun & HUD.";
            return false;
        }
        return true;
    }

    private List<ProxDataState.MarketItem> getTableItems() {
        return showEthariaTable
            ? ProxDataState.get().getEthariaExchangeItems()
            : ProxDataState.get().getProxRegulationItems();
    }

    private void initSettingsTab(int left, int contentY) {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();

        // Baris 1: Firebase URL + Room Code
        firebaseUrlField = new TextFieldWidget(this.textRenderer, left + 14, contentY + 12, 326, 18, Text.literal("Firebase URL"));
        firebaseUrlField.setMaxLength(256);
        firebaseUrlField.setText(cfg.firebaseUrl);
        addDrawableChild(firebaseUrlField);

        roomCodeField = new TextFieldWidget(this.textRenderer, left + 346, contentY + 12, 108, 18, Text.literal("Room"));
        roomCodeField.setMaxLength(32);
        roomCodeField.setText(cfg.roomCode);
        addDrawableChild(roomCodeField);

        // Baris 2: Login Akun Member (IGN + PIN) & Discord Webhook
        memberIgnField = new TextFieldWidget(this.textRenderer, left + 14, contentY + 44, 110, 18, Text.literal("IGN MC"));
        memberIgnField.setMaxLength(32);
        String defaultIgn = cfg.memberUsername.isBlank() ? getActorName() : cfg.memberUsername;
        memberIgnField.setText(defaultIgn);
        addDrawableChild(memberIgnField);

        memberPinField = new TextFieldWidget(this.textRenderer, left + 130, contentY + 44, 72, 18, Text.literal("PIN"));
        memberPinField.setMaxLength(8);
        memberPinField.setTextPredicate(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        memberPinField.setText(cfg.memberPin);
        addDrawableChild(memberPinField);

        webhookUrlField = new TextFieldWidget(this.textRenderer, left + 208, contentY + 44, 246, 18, Text.literal("Webhook"));
        webhookUrlField.setMaxLength(256);
        webhookUrlField.setText(cfg.discordWebhookUrl);
        addDrawableChild(webhookUrlField);

        // Baris Tombol 1: Hubungkan & Login UUID, Putus Cloud, Geser & Skala HUD
        addDrawableChild(ButtonWidget.builder(Text.literal("Hubungkan & Login PIN"), btn -> {
            ProxConfigManager.ProxConfig c = ProxConfigManager.get();
            c.firebaseUrl = firebaseUrlField.getText().trim();
            c.roomCode = roomCodeField.getText().trim();
            c.memberUsername = memberIgnField.getText().trim();
            c.memberPin = memberPinField.getText().trim();
            c.discordWebhookUrl = webhookUrlField.getText().trim();
            c.autoConnectFirebase = true;
            ProxConfigManager.save();

            settingsFeedback = "Memverifikasi PIN & mengunci UUID...";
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
        }).dimensions(left + 14, contentY + 68, 148, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Putus Cloud (Aman)"), btn -> {
            ProxConfigManager.ProxConfig c = ProxConfigManager.get();
            c.autoConnectFirebase = false;
            ProxConfigManager.save();
            ProxDataState.get().setSyncStatus("OFFLINE (AMAN)");
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Koneksi Firebase diputus (Mode Aman).");
            settingsFeedback = "Koneksi diputus. Mode lokal aman.";
            rebuildWidgets();
        }).dimensions(left + 168, contentY + 68, 134, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Geser & Skala HUD"), btn ->
            MinecraftClient.getInstance().setScreen(new HudDragScreen(this))
        ).dimensions(left + 308, contentY + 68, 146, 20).build());

        // Baris Tombol 2: HUD ON/OFF, Tema Menu, Tema HUD
        addDrawableChild(ButtonWidget.builder(Text.literal("HUD: " + (cfg.showHud ? "ON" : "OFF")), btn -> {
            cfg.showHud = !cfg.showHud;
            btn.setMessage(Text.literal("HUD: " + (cfg.showHud ? "ON" : "OFF")));
            ProxConfigManager.save();
        }).dimensions(left + 14, contentY + 92, 148, 20).build());

        addDrawableChild(ButtonWidget.builder(
            Text.literal("Menu: " + (cfg.transparentUi ? "Transparan" : "Solid")),
            btn -> {
                cfg.transparentUi = !cfg.transparentUi;
                btn.setMessage(Text.literal("Menu: " + (cfg.transparentUi ? "Transparan" : "Solid")));
                ProxConfigManager.save();
            }
        ).dimensions(left + 168, contentY + 92, 134, 20).build());

        addDrawableChild(ButtonWidget.builder(
            Text.literal("HUD BG: " + (cfg.transparentHud ? "Transparan" : "Solid")),
            btn -> {
                cfg.transparentHud = !cfg.transparentHud;
                btn.setMessage(Text.literal("HUD BG: " + (cfg.transparentHud ? "Transparan" : "Solid")));
                ProxConfigManager.save();
            }
        ).dimensions(left + 308, contentY + 92, 146, 20).build());
    }

    private int getLeftListSize() {
        if (calcMode == 3) return ProxDataState.get().getCraftingRecipes().size();
        return getCalcMarketItems().size();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();

        if (button == 0) {
            int left = panelLeft();
            int top = panelTop();

            if (mouseX >= left && mouseX <= left + 116 && mouseY >= top && mouseY <= top + 34) {
                this.draggingWindow = true;
                this.dragOffsetX = (int) mouseX - left;
                this.dragOffsetY = (int) mouseY - top;
                return true;
            }

            if (activeTab == 1 && calcMode <= 3) {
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
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (this.draggingWindow && click.button() == 0) {
            ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
            int maxX = Math.max(0, this.width - PANEL_W);
            int maxY = Math.max(0, this.height - PANEL_H);
            cfg.panelX = Math.max(0, Math.min(maxX, (int) click.x() - this.dragOffsetX));
            cfg.panelY = Math.max(0, Math.min(maxY, (int) click.y() - this.dragOffsetY));
            rebuildWidgets();
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0 && this.draggingWindow) {
            this.draggingWindow = false;
            ProxConfigManager.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        int backdrop = ProxConfigManager.get().transparentUi ? 0x33000000 : 0x88000000;
        context.fill(0, 0, this.width, this.height, backdrop);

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

        int[] tabXs = {left + 120, left + 187, left + 254, left + 301};
        int[] tabWs = {64, 64, 44, 70};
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
        int leftCardW = 252;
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
        int[] modeXs = {left + 14, left + 81, left + 152, left + 223, left + 274, left + 329};
        int[] modeWs = {64, 68, 68, 48, 52, 72};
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
            // Layar display Math Calculator
            context.fill(rightX + 10, topY + 18, rightX + rightW - 10, topY + 66, bgCardAlt());
        } else if (calcMode == 5) {
            // Kartu hasil Split Loot
            context.fill(rightX + 10, topY + 110, rightX + rightW - 10, topY + 196, bgCardAlt());
        } else if (calcMode != 3) {
            int resY = topY + 104;
            context.fill(rightX + 8, resY, rightX + rightW - 8, resY + 124, bgCardAlt());
            context.fill(rightX + 14, resY + 30, rightX + rightW - 14, resY + 31, BORDER_SUBTLE);
            context.fill(rightX + 14, resY + 71, rightX + rightW - 14, resY + 72, BORDER_SUBTLE);
        }
    }

    private void renderMarketTableBackgrounds(DrawContext context, int left, int contentY) {
        int activeX = showEthariaTable ? left + 14 : left + 114;
        context.fill(activeX, contentY + 18, activeX + 96, contentY + 20, ACCENT_CRIMSON);

        int tableY = contentY + 24;
        int tableW = PANEL_W - 28;
        context.fill(left + 14, tableY, left + 14 + tableW, tableY + 178, bgCard());

        int editY = contentY + 206;
        context.fill(left + 14, editY, left + PANEL_W - 14, editY + 50, bgCard());
        context.fill(left + 14, editY, left + 16, editY + 50, ACCENT_CRIMSON);
    }

    private void renderSettingsBackgrounds(DrawContext context, int left, int contentY) {
        int boxY = contentY + 120;
        context.fill(left + 14, boxY, left + PANEL_W - 14, boxY + 126, bgCard());
        context.fill(left + 14, boxY, left + 16, boxY + 126, ACCENT_CRIMSON);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        int left = panelLeft();
        int contentY = panelTop() + 42;
        if (activeTab == 0) renderBossTimerTab(context, left, contentY);
        else if (activeTab == 1) renderCalculatorTab(context, left, contentY);
        else if (activeTab == 2) renderMarketTableTab(context, left, contentY);
        else renderSettingsTab(context, left, contentY);
    }

    private void renderBossTimerTab(DrawContext context, int left, int contentY) {
        long now = System.currentTimeMillis();

        context.drawText(this.textRenderer, "Precision That", left + 14, contentY + 3, TEXT_WHITE, true);
        context.drawText(this.textRenderer, "Commands", left + 96, contentY + 3, ACCENT_CRIMSON, true);
        if (!bossFeedback.isEmpty()) {
            int fw = this.textRenderer.getWidth(bossFeedback);
            context.drawText(this.textRenderer, bossFeedback, left + PANEL_W - 14 - fw, contentY + 3, TEXT_GREEN, false);
        }

        int midY = contentY + 48;
        int leftCardW = 252;
        int rightCardX = left + 14 + leftCardW + 8;

        ProxDataState.BossTimer spotlight = ProxDataState.get().getNextSpawnSpotlight(now);
        context.drawText(this.textRenderer, "NEXT SPAWN SPOTLIGHT", left + 22, midY + 6, TEXT_RED, false);
        context.drawText(this.textRenderer, spotlight.displayName + " (" + formatTimerText(spotlight, now) + ")", left + 22, midY + 20, TEXT_WHITE, true);
        context.drawText(this.textRenderer, spotlight.location, left + 22, midY + 34, TEXT_MUTED, false);

        int readyCount = ProxDataState.get().getReadyBossCount(now);
        context.drawText(this.textRenderer, "SIAP: " + readyCount + "/4", rightCardX + 12, midY + 10, readyCount > 0 ? TEXT_GREEN : TEXT_WHITE, true);
        context.drawText(this.textRenderer, "HUD SKALA: " + String.format(Locale.US, "%.1fx", ProxConfigManager.get().hudScale), rightCardX + 12, midY + 24, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "CLOUD: " + ProxDataState.get().getSyncStatus(), rightCardX + 12, midY + 40, TEXT_AMBER, false);

        // Label Min & Sec untuk Custom Timer
        int customY = contentY + 114;
        context.drawText(this.textRenderer, "MIN:", left + 170, customY + 5, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "DTK:", left + 232, customY + 5, TEXT_MUTED, false);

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
            context.drawText(this.textRenderer, "• Cocok untuk hitung modal", listX + 10, listY + 84, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "  cepat sebelum masuk nota.", listX + 10, listY + 96, TEXT_MUTED, false);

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
            context.drawText(this.textRenderer, "4. Kirim laporan pembagian", listX + 10, listY + 88, TEXT_AMBER, false);
            context.drawText(this.textRenderer, "   langsung ke Discord!", listX + 10, listY + 100, TEXT_AMBER, false);

            int rightX = left + 236;
            int topY = contentY + 24;
            context.drawText(this.textRenderer, "SPLIT LOOT PARTY", rightX + 10, topY + 6, TEXT_WHITE, true);
            context.drawText(this.textRenderer, "TOTAL LOOT (V$):", rightX + 10, topY + 18, TEXT_MUTED, false);
            context.drawText(this.textRenderer, "PARTY: " + splitPartySize + " ORG", rightX + 36, topY + 89, TEXT_WHITE, false);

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

        context.drawText(this.textRenderer, "PILIH ITEM (KLIK)", left + 14, contentY + 28, TEXT_MUTED, false);

        if (calcMode == 3) {
            List<ProxDataState.CraftingRecipe> recipes = ProxDataState.get().getCraftingRecipes();
            int sel = Math.floorMod(selectedItemIndex, Math.max(1, recipes.size()));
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
            int sel = Math.floorMod(selectedItemIndex, Math.max(1, items.size()));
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
        int sel = Math.floorMod(tableSelectedIndex, Math.max(1, items.size()));

        int tableY = contentY + 24;
        int tableW = PANEL_W - 28;
        int rowH = 19;

        context.drawText(this.textRenderer, "ITEM (KLIK UNTUK EDIT)", left + 22, tableY + 6, TEXT_MUTED, false);
        context.drawText(this.textRenderer, showEthariaTable ? "TIER" : "KATEGORI", left + 195, tableY + 6, TEXT_MUTED, false);
        context.drawText(this.textRenderer, showEthariaTable ? "HARGA / EACH" : "BELI  /  JUAL", left + 335, tableY + 6, TEXT_MUTED, false);

        int rowsStartY = tableY + 20;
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

        context.drawText(this.textRenderer, "FIREBASE REALTIME DATABASE URL (KOSONG = AMAN)", left + 14, contentY + 2, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "ROOM CODE", left + 346, contentY + 2, TEXT_MUTED, false);

        context.drawText(this.textRenderer, "IGN MINECRAFT", left + 14, contentY + 34, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "PIN DISCORD", left + 130, contentY + 34, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "DISCORD WEBHOOK URL", left + 208, contentY + 34, TEXT_MUTED, false);

        int boxY = contentY + 120;
        boolean verified = ProxDataState.get().isAccountVerified();
        context.drawText(this.textRenderer, "AKUN: " + ProxDataState.get().getAccountStatusMsg(), left + 24, boxY + 10, verified ? TEXT_GREEN : TEXT_AMBER, true);
        context.drawText(this.textRenderer, "STATUS CLOUD: " + ProxDataState.get().getSyncStatus(), left + 24, boxY + 26, TEXT_WHITE, false);
        context.drawText(this.textRenderer, "KEAMANAN: Akun dikunci ke UUID MC asli (Anti-Nebeng).", left + 24, boxY + 42, TEXT_MUTED, false);
        context.drawText(this.textRenderer, "SKALA HUD: " + String.format(Locale.US, "%.1fx", cfg.hudScale) + " | POSISI: X=" + cfg.hudX + ", Y=" + cfg.hudY, left + 24, boxY + 58, TEXT_MUTED, false);
        if (!settingsFeedback.isEmpty()) {
            context.drawText(this.textRenderer, settingsFeedback, left + 24, boxY + 76, TEXT_GREEN, false);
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
        if (activeTab == 1 && calcMode <= 3) {
            int left = panelLeft();
            int rightX = left + 236;
            if (mouseX >= rightX && calcMode != 3) {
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
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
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
}