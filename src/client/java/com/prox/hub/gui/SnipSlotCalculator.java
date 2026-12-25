package com.prox.hub.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.mixin.HandledScreenAccessor;
import com.prox.hub.model.ProxDataState;
import com.prox.hub.sync.ProxFirebaseClient;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class SnipSlotCalculator {
    // Palette PROX HUB
    private static final int COL_BG = 0xEB181A1D;
    private static final int COL_CARD = 0xFF202328;
    private static final int COL_DROPDOWN_BG = 0xF5141619;
    private static final int COL_BORDER = 0xFF3A3F47;
    private static final int COL_DIVIDER = 0xFF2E333B;
    private static final int COL_BTN = 0xFF343A44;
    private static final int COL_BTN_HOVER = 0xFF47505E;
    private static final int COL_BTN_BORDER = 0xFF525B68;
    private static final int COL_RED = 0xFFDC2626;
    private static final int COL_RED_HOVER = 0xFFEF4444;
    private static final int COL_GREEN = 0xFF22C55E;
    private static final int COL_AMBER = 0xFFF59E0B;
    private static final int COL_BLUE = 0xFF38BDF8;
    private static final int COL_TEXT = 0xFFF3F4F6;
    private static final int COL_MUTED = 0xFF9CA3AF;

    private static final int PANEL_W = 244;
    private static final int SIDE_W = 204;
    private static final int HEADER_H = 29;
    private static final int MAX_VISIBLE_ROWS = 7;
    private static final int ROW_H = 22;
    private static final int ROW_GAP = 2;
    private static final int MAX_SIDE_LINES = 11;
    private static final int SIDE_LINE_H = 11;
    private static final float MIN_SCALE = 0.70f;
    private static final float MAX_SCALE = 1.40f;

    private enum PriceSource {
        PROX_SELL("PROX JUAL"),
        PROX_BUY("PROX BELI"),
        ETHARIA("ETHARIA"),
        PERSONAL_SELL("PRIBADI JUAL"),
        PERSONAL_BUY("PRIBADI BELI");

        final String label;

        PriceSource(String label) {
            this.label = label;
        }

        boolean isPersonal() {
            return this == PERSONAL_SELL || this == PERSONAL_BUY;
        }
    }

    private static boolean active = false;
    private static boolean dragging = false;
    private static boolean dragMoved = false;
    private static PriceSource priceSource = PriceSource.PROX_SELL;
    private static boolean priceMenuOpen = false;
    private static int scrollOffset = 0;

    // Panel kedua: rincian per chest (independen, default di kiri inventory)
    private static boolean showChestPanel = false;
    private static int chestScrollOffset = 0;
    private static int nextChestNumber = 1;
    private static int sidePanelX = -1;
    private static int sidePanelY = -1;
    private static boolean draggingSidePanel = false;
    private static double sideDragOffsetX = 0.0;
    private static double sideDragOffsetY = 0.0;
    private static int lastSideH = HEADER_H;
    private static int lastSideLineCount = 0;

    // Cache regulasi harga pribadi
    private static List<ProxDataState.MarketItem> personalItems = new ArrayList<>();
    private static boolean personalLoaded = false;
    private static boolean personalLoading = false;

    // Posisi, skala, & status lipat panel utama (default di kanan inventory)
    private static int panelX = -1;
    private static int panelY = -1;
    private static float panelScale = 1.0f;
    private static boolean collapsed = false;
    private static boolean draggingPanel = false;
    private static double panelDragOffsetX = 0.0;
    private static double panelDragOffsetY = 0.0;
    private static int lastPanelW = PANEL_W;
    private static int lastPanelH = HEADER_H;
    private static int lastItemCount = 0;
    private static long copiedUntilMs = 0L;

    private static double startX;
    private static double startY;
    private static double currX;
    private static double currY;

    private static final Set<Integer> selectedSlotIds = new LinkedHashSet<>();
    private static final List<ChestSnapshot> chestSnapshots = new ArrayList<>();
    private static final List<PanelButton> panelButtons = new ArrayList<>();
    private static final List<PanelButton> dropdownButtons = new ArrayList<>();
    private static final List<PanelButton> sideButtons = new ArrayList<>();
    private static final DecimalFormat MONEY_FMT;

    static {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        sym.setGroupingSeparator('.');
        sym.setDecimalSeparator(',');
        MONEY_FMT = new DecimalFormat("#,##0.##", sym);
    }

    private SnipSlotCalculator() {}

    private static boolean isAltDown() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        return InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_LEFT_ALT)
            || InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_RIGHT_ALT);
    }

    private static boolean isCtrlDown() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        return InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)
            || InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_RIGHT_CONTROL);
    }

    private static void drawBorder(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof HandledScreen<?> handled)) {
                return;
            }
            active = false;
            dragging = false;
            dragMoved = false;
            draggingPanel = false;
            draggingSidePanel = false;
            priceMenuOpen = false;
            scrollOffset = 0;
            selectedSlotIds.clear();
            panelButtons.clear();
            dropdownButtons.clear();
            sideButtons.clear();

            // Minecraft 1.21.11: allowKeyPress memakai (Screen, KeyInput)
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, keyInput) -> {
                int key = keyInput.key();
                if (key == GLFW.GLFW_KEY_S && isAltDown()) {
                    active = !active;
                    dragging = false;
                    dragMoved = false;
                    priceMenuOpen = false;
                    return false;
                }
                if (key == GLFW.GLFW_KEY_ESCAPE && priceMenuOpen) {
                    priceMenuOpen = false;
                    return false;
                }
                if (!active) {
                    return true;
                }
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    active = false;
                    dragging = false;
                    dragMoved = false;
                    return false;
                }
                if (key == GLFW.GLFW_KEY_R) {
                    resetAll();
                    return false;
                }
                if ((key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) || key == GLFW.GLFW_KEY_Q) {
                    return false;
                }
                return true;
            });

            // Minecraft 1.21.11: allowMouseClick memakai (Screen, Click)
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                double mouseX = click.x();
                double mouseY = click.y();
                int button = click.button();

                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hasAnyData()) {
                    if (showChestPanel && !collapsed && sidePanelX >= 0 && sidePanelY >= 0) {
                        double smx = (mouseX - sidePanelX) / panelScale;
                        double smy = (mouseY - sidePanelY) / panelScale;
                        for (PanelButton btn : sideButtons) {
                            if (btn.contains(smx, smy)) {
                                btn.action.run();
                                return false;
                            }
                        }
                        if (smx >= 0 && smx <= SIDE_W && smy >= 0 && smy <= HEADER_H) {
                            draggingSidePanel = true;
                            sideDragOffsetX = mouseX - sidePanelX;
                            sideDragOffsetY = mouseY - sidePanelY;
                            return false;
                        }
                    }

                    double lmx = (mouseX - panelX) / panelScale;
                    double lmy = (mouseY - panelY) / panelScale;

                    if (priceMenuOpen) {
                        for (PanelButton btn : dropdownButtons) {
                            if (btn.contains(lmx, lmy)) {
                                btn.action.run();
                                return false;
                            }
                        }
                        priceMenuOpen = false;
                        for (PanelButton btn : panelButtons) {
                            if (btn.contains(lmx, lmy)) {
                                btn.action.run();
                                return false;
                            }
                        }
                        return false;
                    }

                    for (PanelButton btn : panelButtons) {
                        if (btn.contains(lmx, lmy)) {
                            btn.action.run();
                            return false;
                        }
                    }

                    if (lmx >= 0 && lmx <= PANEL_W && lmy >= 0 && lmy <= HEADER_H) {
                        draggingPanel = true;
                        panelDragOffsetX = mouseX - panelX;
                        panelDragOffsetY = mouseY - panelY;
                        return false;
                    }
                }

                if (!active && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isAltDown()) {
                    active = true;
                }
                if (!active) {
                    return true;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    dragging = true;
                    dragMoved = false;
                    startX = currX = mouseX;
                    startY = currY = mouseY;
                }
                return false;
            });

            // Minecraft 1.21.11: allowMouseDrag memakai (Screen, Click, double, double)
            ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> {
                double mouseX = click.x();
                double mouseY = click.y();
                int button = click.button();

                if (draggingSidePanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    sidePanelX = (int) Math.round(mouseX - sideDragOffsetX);
                    sidePanelY = (int) Math.round(mouseY - sideDragOffsetY);
                    clampSidePanelPosition(scaledWidth, scaledHeight);
                    return false;
                }
                if (draggingPanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    panelX = (int) Math.round(mouseX - panelDragOffsetX);
                    panelY = (int) Math.round(mouseY - panelDragOffsetY);
                    clampPanelPosition(scaledWidth, scaledHeight);
                    return false;
                }
                if (!active) {
                    return true;
                }
                if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    currX = mouseX;
                    currY = mouseY;
                    if (Math.abs(currX - startX) > 4 || Math.abs(currY - startY) > 4) {
                        dragMoved = true;
                    }
                }
                return false;
            });

            // Minecraft 1.21.11: allowMouseRelease memakai (Screen, Click)
            ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
                double mouseX = click.x();
                double mouseY = click.y();
                int button = click.button();

                if (draggingSidePanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingSidePanel = false;
                    return false;
                }
                if (draggingPanel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    draggingPanel = false;
                    return false;
                }
                if (!active) {
                    return true;
                }
                if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    currX = mouseX;
                    currY = mouseY;
                    if (dragMoved) {
                        applyBoxSelection(handled, isCtrlDown());
                    } else {
                        toggleSingleSlot(handled, mouseX, mouseY);
                    }
                    dragging = false;
                    dragMoved = false;
                }
                return false;
            });

            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontalAmount, verticalAmount) -> {
                if (collapsed || !hasAnyData()) {
                    return true;
                }
                int step = verticalAmount > 0 ? -1 : 1;

                if (showChestPanel && lastSideLineCount > MAX_SIDE_LINES && sidePanelX >= 0 && sidePanelY >= 0) {
                    double smx = (mouseX - sidePanelX) / panelScale;
                    double smy = (mouseY - sidePanelY) / panelScale;
                    if (smx >= 0 && smx <= SIDE_W && smy >= 0 && smy <= lastSideH) {
                        int maxOff = Math.max(0, lastSideLineCount - MAX_SIDE_LINES);
                        chestScrollOffset = Math.max(0, Math.min(maxOff, chestScrollOffset + step));
                        return false;
                    }
                }

                if (lastItemCount > MAX_VISIBLE_ROWS) {
                    double lmx = (mouseX - panelX) / panelScale;
                    double lmy = (mouseY - panelY) / panelScale;
                    if (lmx >= 0 && lmx <= PANEL_W && lmy >= 0 && lmy <= lastPanelH) {
                        int maxOffset = Math.max(0, lastItemCount - MAX_VISIBLE_ROWS);
                        scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset + step));
                        return false;
                    }
                }
                return true;
            });

            ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, tickDelta) -> {
                panelButtons.clear();
                dropdownButtons.clear();
                sideButtons.clear();
                if (active || hasAnyData()) {
                    renderOverlay(context, handled, scaledWidth, scaledHeight, mouseX, mouseY);
                }
            });
        });
    }

    private static void selectPriceSource(PriceSource target) {
        priceSource = target;
        priceMenuOpen = false;
        if (target.isPersonal() && !personalLoaded && !personalLoading) {
            loadPersonalPricesAsync();
        }
    }

    private static void loadPersonalPricesAsync() {
        if (personalLoading) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        String ign = ProxConfigManager.get().memberUsername;
        if ((ign == null || ign.isBlank()) && client != null && client.getSession() != null) {
            ign = client.getSession().getUsername();
        }
        if (ign == null || ign.isBlank()) {
            personalLoaded = true;
            personalItems = new ArrayList<>();
            return;
        }

        personalLoading = true;
        ProxFirebaseClient.fetchUserRegulationAsync(ign).thenAccept(json -> {
            List<ProxDataState.MarketItem> parsed = parsePersonalItems(json);
            if (client != null) {
                client.execute(() -> {
                    personalItems = parsed;
                    personalLoading = false;
                    personalLoaded = true;
                });
            }
        });
    }

    private static List<ProxDataState.MarketItem> parsePersonalItems(JsonObject root) {
        List<ProxDataState.MarketItem> result = new ArrayList<>();
        if (root == null || root.size() == 0) {
            return result;
        }

        JsonElement source = root.has("items") ? root.get("items")
            : root.has("personalRegItems") ? root.get("personalRegItems")
            : root.has("data") ? root.get("data")
            : null;

        if (source != null && source.isJsonObject() && source.getAsJsonObject().has("items")) {
            source = source.getAsJsonObject().get("items");
        }
        if (source == null) {
            return result;
        }

        if (source.isJsonArray()) {
            JsonArray arr = source.getAsJsonArray();
            for (JsonElement el : arr) {
                addPersonalItem(result, el);
            }
        } else if (source.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : source.getAsJsonObject().entrySet()) {
                addPersonalItem(result, entry.getValue());
            }
        }
        return result;
    }

    private static void addPersonalItem(List<ProxDataState.MarketItem> out, JsonElement el) {
        if (el == null || !el.isJsonObject()) {
            return;
        }
        JsonObject obj = el.getAsJsonObject();
        String name = getString(obj, "name", "");
        if (name.isBlank()) {
            return;
        }
        double buy = getDouble(obj, "buyPrice", getDouble(obj, "buy", 0.0));
        double sell = getDouble(obj, "sellPrice", getDouble(obj, "sell", 0.0));
        out.add(new ProxDataState.MarketItem(name, buy, sell, "PRIBADI"));
    }

    private static String getString(JsonObject obj, String key, String fallback) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return obj.get(key).getAsString();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static double getDouble(JsonObject obj, String key, double fallback) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return obj.get(key).getAsDouble();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static boolean hasAnyData() {
        return !selectedSlotIds.isEmpty() || !chestSnapshots.isEmpty();
    }

    private static void resetAll() {
        selectedSlotIds.clear();
        chestSnapshots.clear();
        nextChestNumber = 1;
        scrollOffset = 0;
        chestScrollOffset = 0;
        priceMenuOpen = false;
        showChestPanel = false;
        dragging = false;
        dragMoved = false;
    }

    private static void adjustScale(float delta, int sw, int sh) {
        float next = Math.round((panelScale + delta) * 100f) / 100f;
        panelScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, next));
        clampPanelPosition(sw, sh);
        if (sidePanelX >= 0 && sidePanelY >= 0) {
            clampSidePanelPosition(sw, sh);
        }
    }

    private static void clampPanelPosition(int sw, int sh) {
        int scaledW = Math.round(lastPanelW * panelScale);
        int scaledH = Math.round(lastPanelH * panelScale);
        int maxX = Math.max(0, sw - scaledW);
        int maxY = Math.max(0, sh - scaledH);
        panelX = Math.max(0, Math.min(panelX, maxX));
        panelY = Math.max(0, Math.min(panelY, maxY));
    }

    private static void clampSidePanelPosition(int sw, int sh) {
        int scaledW = Math.round(SIDE_W * panelScale);
        int scaledH = Math.round(lastSideH * panelScale);
        int maxX = Math.max(0, sw - scaledW);
        int maxY = Math.max(0, sh - scaledH);
        sidePanelX = Math.max(0, Math.min(sidePanelX, maxX));
        sidePanelY = Math.max(0, Math.min(sidePanelY, maxY));
    }

    private static void copySummaryToClipboard(List<ItemSummary> items, HandledScreen<?> screen) {
        StringBuilder sb = new StringBuilder();
        sb.append("[PROX Snip Calc | ").append(priceSource.label);
        if (!chestSnapshots.isEmpty()) {
            sb.append(" | ").append(chestSnapshots.size()).append(" chest");
        }
        sb.append("]\n");

        if (showChestPanel && (!chestSnapshots.isEmpty() || !selectedSlotIds.isEmpty())) {
            for (ChestSnapshot cs : chestSnapshots) {
                sb.append("\nChest #").append(cs.number).append(":\n");
                double cVal = 0.0;
                for (PinnedItem p : cs.items.values()) {
                    double unit = lookupUnitPrice(p.icon);
                    double sub = unit > 0.0 ? unit * p.count : 0.0;
                    cVal += sub;
                    sb.append("  - ").append(p.icon.getName().getString())
                      .append(": ").append(formatStack(p.count))
                      .append(unit > 0.0 ? (" = " + formatMoney(sub)) : " [?]")
                      .append("\n");
                }
                sb.append("  Subtotal Chest #").append(cs.number).append(": ").append(formatMoney(cVal)).append("\n");
            }
            Map<Item, PinnedItem> activeMap = collectActiveChestItems(screen);
            if (!activeMap.isEmpty()) {
                sb.append("\nChest Aktif (belum dikunci):\n");
                for (PinnedItem p : activeMap.values()) {
                    double unit = lookupUnitPrice(p.icon);
                    sb.append("  - ").append(p.icon.getName().getString())
                      .append(": ").append(formatStack(p.count))
                      .append(unit > 0.0 ? (" = " + formatMoney(unit * p.count)) : " [?]")
                      .append("\n");
                }
            }
            sb.append("\nRINGKASAN TOTAL:\n");
        }

        int totalItems = 0;
        double totalValue = 0.0;
        for (ItemSummary s : items) {
            totalItems += s.count;
            boolean unknown = s.unitPrice <= 0.0;
            double subtotal = unknown ? 0.0 : s.unitPrice * s.count;
            totalValue += subtotal;

            sb.append("- ")
              .append(s.icon.getName().getString())
              .append(": ")
              .append(formatStack(s.count))
              .append(" (").append(formatMoney(s.count)).append(" pcs)");
            if (unknown) {
                sb.append(" [belum terdaftar]");
            } else {
                sb.append(" = ").append(formatMoney(subtotal));
            }
            sb.append("\n");
        }

        sb.append("Total: ")
          .append(formatMoney(totalItems))
          .append(" pcs | Nilai: ")
          .append(formatMoney(totalValue));

        MinecraftClient.getInstance().keyboard.setClipboard(sb.toString());
        copiedUntilMs = System.currentTimeMillis() + 1500L;
    }

    private static Map<Item, PinnedItem> collectActiveChestItems(HandledScreen<?> screen) {
        Map<Item, PinnedItem> map = new LinkedHashMap<>();
        for (Integer id : selectedSlotIds) {
            if (id < 0 || id >= screen.getScreenHandler().slots.size()) {
                continue;
            }
            Slot slot = screen.getScreenHandler().slots.get(id);
            if (!slot.hasStack()) {
                continue;
            }
            ItemStack stack = slot.getStack();
            Item item = stack.getItem();
            PinnedItem existing = map.get(item);
            if (existing == null) {
                ItemStack icon = stack.copy();
                icon.setCount(1);
                map.put(item, new PinnedItem(item, icon, stack.getCount()));
            } else {
                existing.count += stack.getCount();
            }
        }
        return map;
    }

    private static void pinCurrentChest(HandledScreen<?> screen) {
        Map<Item, PinnedItem> map = collectActiveChestItems(screen);
        if (map.isEmpty()) {
            return;
        }
        chestSnapshots.add(new ChestSnapshot(nextChestNumber++, map));
        selectedSlotIds.clear();
    }

    private static void removeChestSnapshot(int chestNumber) {
        chestSnapshots.removeIf(cs -> cs.number == chestNumber);
        if (chestSnapshots.isEmpty() && selectedSlotIds.isEmpty()) {
            showChestPanel = false;
        }
    }

    private static double lookupUnitPrice(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0;
        }
        ProxDataState state = ProxDataState.get();
        List<ProxDataState.MarketItem> list = switch (priceSource) {
            case ETHARIA -> state.getEthariaExchangeItems();
            case PERSONAL_SELL, PERSONAL_BUY -> personalItems;
            default -> state.getProxRegulationItems();
        };

        String cleanDisplay = normalize(Formatting.strip(stack.getName().getString()));
        String cleanId = normalize(Registries.ITEM.getId(stack.getItem()).getPath().replace('_', ' '));

        for (ProxDataState.MarketItem mi : list) {
            String key = normalize(mi.name());
            if (key.equals(cleanDisplay) || key.equals(cleanId)) {
                return extractPrice(mi);
            }
        }

        ProxDataState.MarketItem best = null;
        int bestLen = 0;
        for (ProxDataState.MarketItem mi : list) {
            String key = normalize(mi.name());
            if (key.length() < 3) {
                continue;
            }
            if ((cleanDisplay.contains(key) || cleanId.contains(key)) && key.length() > bestLen) {
                best = mi;
                bestLen = key.length();
            }
        }
        return (best != null) ? extractPrice(best) : 0.0;
    }

    private static double extractPrice(ProxDataState.MarketItem item) {
        return (priceSource == PriceSource.PROX_BUY || priceSource == PriceSource.PERSONAL_BUY)
            ? item.buyPrice
            : item.sellPrice;
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static void removeByItem(HandledScreen<?> screen, Item target) {
        for (ChestSnapshot cs : chestSnapshots) {
            cs.items.remove(target);
        }
        chestSnapshots.removeIf(cs -> cs.items.isEmpty());
        selectedSlotIds.removeIf(id -> {
            if (id < 0 || id >= screen.getScreenHandler().slots.size()) {
                return true;
            }
            Slot slot = screen.getScreenHandler().slots.get(id);
            return !slot.hasStack() || slot.getStack().getItem() == target;
        });
    }

    private static void removeUnknownItems(HandledScreen<?> screen) {
        for (ChestSnapshot cs : chestSnapshots) {
            cs.items.entrySet().removeIf(e -> lookupUnitPrice(e.getValue().icon) <= 0.0);
        }
        chestSnapshots.removeIf(cs -> cs.items.isEmpty());
        selectedSlotIds.removeIf(id -> {
            if (id < 0 || id >= screen.getScreenHandler().slots.size()) {
                return true;
            }
            Slot slot = screen.getScreenHandler().slots.get(id);
            return !slot.hasStack() || lookupUnitPrice(slot.getStack()) <= 0.0;
        });
    }

    private static void applyBoxSelection(HandledScreen<?> screen, boolean removeMode) {
        int guiX = ((HandledScreenAccessor) screen).prox$getX();
        int guiY = ((HandledScreenAccessor) screen).prox$getY();
        double minX = Math.min(startX, currX);
        double minY = Math.min(startY, currY);
        double maxX = Math.max(startX, currX);
        double maxY = Math.max(startY, currY);

        for (Slot slot : screen.getScreenHandler().slots) {
            if (!removeMode && !slot.hasStack()) {
                continue;
            }
            int sx = guiX + slot.x;
            int sy = guiY + slot.y;
            if (sx + 16 > minX && sx < maxX && sy + 16 > minY && sy < maxY) {
                if (removeMode) {
                    selectedSlotIds.remove(slot.id);
                } else {
                    selectedSlotIds.add(slot.id);
                }
            }
        }
    }

    private static void toggleSingleSlot(HandledScreen<?> screen, double mouseX, double mouseY) {
        int guiX = ((HandledScreenAccessor) screen).prox$getX();
        int guiY = ((HandledScreenAccessor) screen).prox$getY();
        for (Slot slot : screen.getScreenHandler().slots) {
            int sx = guiX + slot.x;
            int sy = guiY + slot.y;
            if (mouseX >= sx && mouseX <= sx + 16 && mouseY >= sy && mouseY <= sy + 16) {
                if (!selectedSlotIds.remove(slot.id) && slot.hasStack()) {
                    selectedSlotIds.add(slot.id);
                }
                return;
            }
        }
    }

    private static void renderOverlay(
            DrawContext ctx, HandledScreen<?> screen, int sw, int sh, int mouseX, int mouseY) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;
        int guiX = ((HandledScreenAccessor) screen).prox$getX();
        int guiY = ((HandledScreenAccessor) screen).prox$getY();

        if (active) {
            ctx.fill(0, 0, sw, sh, 0x38000000);
        }

        for (Slot slot : screen.getScreenHandler().slots) {
            if (!selectedSlotIds.contains(slot.id) || !slot.hasStack()) {
                continue;
            }
            int sx = guiX + slot.x;
            int sy = guiY + slot.y;
            boolean unknown = lookupUnitPrice(slot.getStack()) <= 0.0;
            ctx.fill(sx, sy, sx + 16, sy + 16, unknown ? 0x44F59E0B : 0x4422C55E);
            drawBorder(ctx, sx, sy, 16, 16, unknown ? COL_AMBER : COL_GREEN);
        }

        if (dragging && dragMoved) {
            boolean removeMode = isCtrlDown();
            int fillSlot = removeMode ? 0x44EF4444 : 0x38DC2626;
            int borderCol = removeMode ? COL_RED_HOVER : COL_TEXT;
            int fillBox = removeMode ? 0x1CEF4444 : 0x18FFFFFF;

            int minX = (int) Math.min(startX, currX);
            int minY = (int) Math.min(startY, currY);
            int maxX = (int) Math.max(startX, currX);
            int maxY = (int) Math.max(startY, currY);

            for (Slot slot : screen.getScreenHandler().slots) {
                if (!removeMode && !slot.hasStack()) {
                    continue;
                }
                int sx = guiX + slot.x;
                int sy = guiY + slot.y;
                if (sx + 16 > minX && sx < maxX && sy + 16 > minY && sy < maxY) {
                    ctx.fill(sx, sy, sx + 16, sy + 16, fillSlot);
                    drawBorder(ctx, sx, sy, 16, 16, removeMode ? COL_RED_HOVER : COL_RED);
                }
            }
            ctx.fill(minX, minY, maxX, maxY, fillBox);
            drawBorder(ctx, minX, minY, maxX - minX, maxY - minY, borderCol);
        }

        if (active) {
            String hint = "SNIP MODE  |  Drag tambah  |  Ctrl+Drag hapus  |  R reset  |  Esc selesai";
            int hw = tr.getWidth(hint) + 18;
            int hx = (sw - hw) / 2;
            ctx.fill(hx, 6, hx + hw, 22, COL_BG);
            drawBorder(ctx, hx, 6, hw, 16, COL_BORDER);
            ctx.fill(hx, 6, hx + 2, 22, COL_RED);
            ctx.drawTextWithShadow(tr, hint, hx + 9, 10, COL_TEXT);
        }

        List<ItemSummary> summaries = summarize(screen);
        lastItemCount = summaries.size();
        if (!summaries.isEmpty()) {
            renderSummaryPanel(ctx, tr, screen, summaries, sw, sh, mouseX, mouseY);
            if (showChestPanel && !collapsed) {
                renderChestBreakdownPanel(ctx, tr, screen, sw, sh, mouseX, mouseY);
            }
        }
    }

    private static List<ItemSummary> summarize(HandledScreen<?> screen) {
        Map<Item, ItemSummary> map = new LinkedHashMap<>();
        for (ChestSnapshot cs : chestSnapshots) {
            for (PinnedItem p : cs.items.values()) {
                ItemSummary existing = map.get(p.item);
                if (existing == null) {
                    double unitPrice = lookupUnitPrice(p.icon);
                    map.put(p.item, new ItemSummary(p.item, p.icon, p.count, unitPrice));
                } else {
                    existing.count += p.count;
                }
            }
        }
        for (Slot slot : screen.getScreenHandler().slots) {
            if (!selectedSlotIds.contains(slot.id) || !slot.hasStack()) {
                continue;
            }
            ItemStack stack = slot.getStack();
            Item item = stack.getItem();
            ItemSummary existing = map.get(item);
            if (existing == null) {
                ItemStack icon = stack.copy();
                icon.setCount(1);
                double unitPrice = lookupUnitPrice(icon);
                map.put(item, new ItemSummary(item, icon, stack.getCount(), unitPrice));
            } else {
                existing.count += stack.getCount();
            }
        }
        List<ItemSummary> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparingInt((ItemSummary s) -> s.count).reversed());
        return list;
    }

    private static String getHeaderSubtitle() {
        if (priceSource.isPersonal()) {
            if (personalLoading) {
                return "Memuat pribadi...";
            }
            return personalItems.isEmpty()
                ? "Pribadi kosong"
                : ("Pribadi: " + personalItems.size() + " item");
        }
        return !chestSnapshots.isEmpty()
            ? (chestSnapshots.size() + " chest dikunci")
            : "LimitCY Studio";
    }

    private static void renderSummaryPanel(
            DrawContext ctx,
            TextRenderer tr,
            HandledScreen<?> screen,
            List<ItemSummary> items,
            int sw,
            int sh,
            int mouseX,
            int mouseY) {
        int unknownTypes = 0;
        int totalItems = 0;
        double totalValue = 0.0;
        for (ItemSummary s : items) {
            totalItems += s.count;
            if (s.unitPrice <= 0.0) {
                unknownTypes++;
            } else {
                totalValue += s.unitPrice * s.count;
            }
        }

        int maxOffset = Math.max(0, items.size() - MAX_VISIBLE_ROWS);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxOffset));
        int visibleRows = Math.min(items.size(), MAX_VISIBLE_ROWS);
        boolean hasScroll = items.size() > MAX_VISIBLE_ROWS;
        int scrollBarH = hasScroll ? 15 : 0;
        int unknownBtnH = unknownTypes > 0 ? 18 : 0;
        int chestBtnH = 18;

        int panelH = collapsed
            ? HEADER_H
            : (51 + (visibleRows * (ROW_H + ROW_GAP)) + scrollBarH + 19 + 20 + chestBtnH + unknownBtnH);

        lastPanelW = PANEL_W;
        lastPanelH = panelH;

        if (panelX < 0 || panelY < 0) {
            panelX = Math.max(8, sw - Math.round(PANEL_W * panelScale) - 10);
            panelY = Math.max(28, (sh - Math.round(panelH * panelScale)) / 2);
        }
        clampPanelPosition(sw, sh);

        double lmx = (mouseX - panelX) / panelScale;
        double lmy = (mouseY - panelY) / panelScale;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(panelX, panelY);
        ctx.getMatrices().scale(panelScale, panelScale);

        ctx.fill(0, 0, PANEL_W, panelH, COL_BG);
        drawBorder(ctx, 0, 0, PANEL_W, panelH, COL_BORDER);
        ctx.fill(6, 6, 8, 23, COL_RED);

        ctx.drawTextWithShadow(tr, "PROX", 13, 7, COL_TEXT);
        int badgeX = 13 + tr.getWidth("PROX") + 4;
        ctx.fill(badgeX, 6, badgeX + 27, 16, COL_RED);
        ctx.drawTextWithShadow(tr, "SNIP", badgeX + 3, 7, 0xFFFFFFFF);
        ctx.drawTextWithShadow(tr, getHeaderSubtitle(), 13, 17, COL_MUTED);

        int cbx = PANEL_W - 20;
        drawMiniHeaderBtn(ctx, tr, cbx, 7, 14, 14, collapsed ? "+" : "_", lmx, lmy, () -> {
            collapsed = !collapsed;
            priceMenuOpen = false;
        });
        drawMiniHeaderBtn(ctx, tr, cbx - 16, 7, 14, 14, "+", lmx, lmy, () -> adjustScale(0.10f, sw, sh));
        drawMiniHeaderBtn(ctx, tr, cbx - 32, 7, 14, 14, "-", lmx, lmy, () -> adjustScale(-0.10f, sw, sh));

        if (!collapsed) {
            ctx.fill(6, HEADER_H, PANEL_W - 6, HEADER_H + 1, COL_DIVIDER);

            int dropY = HEADER_H + 4;
            boolean showRef = priceSource.isPersonal();
            int refW = showRef ? 34 : 0;
            int refGap = showRef ? 4 : 0;
            int dropW = PANEL_W - 12 - refW - refGap;

            String arrow = priceMenuOpen ? " ^" : " v";
            String modeLabel = "HARGA: " + priceSource.label + arrow;
            int modeAccent = showRef ? COL_BLUE : COL_RED;
            drawFlatButton(ctx, tr, 6, dropY, dropW, 14, modeLabel, lmx, lmy, modeAccent);
            panelButtons.add(new PanelButton(6, dropY, dropW, 14, () -> priceMenuOpen = !priceMenuOpen));

            if (showRef) {
                int rx = 6 + dropW + refGap;
                String refLabel = personalLoading ? "..." : "Ref";
                drawFlatButton(ctx, tr, rx, dropY, refW, 14, refLabel, lmx, lmy, COL_BLUE);
                if (!personalLoading) {
                    panelButtons.add(new PanelButton(rx, dropY, refW, 14, SnipSlotCalculator::loadPersonalPricesAsync));
                }
            }

            int listTopY = HEADER_H + 22;
            int y = listTopY;
            int cardW = hasScroll ? (PANEL_W - 18) : (PANEL_W - 12);
            int endIdx = Math.min(items.size(), scrollOffset + MAX_VISIBLE_ROWS);

            for (int i = scrollOffset; i < endIdx; i++) {
                ItemSummary s = items.get(i);
                boolean unknown = s.unitPrice <= 0.0;
                double subtotal = unknown ? 0.0 : s.unitPrice * s.count;

                int cardX = 6;
                ctx.fill(cardX, y, cardX + cardW, y + ROW_H, COL_CARD);
                ctx.fill(cardX, y, cardX + 2, y + ROW_H, unknown ? COL_AMBER : COL_GREEN);

                ctx.drawItem(s.icon, cardX + 5, y + 3);

                String rawName = (unknown ? "? " : "") + s.icon.getName().getString();
                String name = tr.trimToWidth(rawName, cardW - 110);
                String qty = formatStack(s.count);
                String subText = unknown ? "BELUM TERDAFTAR" : formatMoney(subtotal);

                ctx.drawTextWithShadow(tr, name, cardX + 25, y + 3, unknown ? COL_AMBER : COL_TEXT);
                ctx.drawTextWithShadow(tr, subText, cardX + 25, y + 12, unknown ? COL_AMBER : 0xFFFDE047);
                ctx.drawTextWithShadow(tr, qty, cardX + cardW - 20 - tr.getWidth(qty), y + 7, COL_MUTED);

                int bx = cardX + cardW - 15;
                int by = y + 5;
                boolean hovered = !priceMenuOpen && isHovered(lmx, lmy, bx, by, 12, 12);
                ctx.fill(bx, by, bx + 12, by + 12, hovered ? COL_RED_HOVER : COL_BTN);
                drawBorder(ctx, bx, by, 12, 12, hovered ? COL_RED_HOVER : COL_BTN_BORDER);
                ctx.drawTextWithShadow(tr, "x", bx + 3, by + 2, COL_TEXT);
                Item itemToRemove = s.item;
                panelButtons.add(new PanelButton(bx, by, 12, 12, () -> removeByItem(screen, itemToRemove)));

                y += ROW_H + ROW_GAP;
            }

            if (hasScroll) {
                int trackX = PANEL_W - 9;
                int trackH = (visibleRows * (ROW_H + ROW_GAP)) - ROW_GAP;
                int thumbH = Math.max(12, (int) Math.round(trackH * ((double) MAX_VISIBLE_ROWS / items.size())));
                int thumbRange = Math.max(1, trackH - thumbH);
                int thumbY = listTopY + (int) Math.round(thumbRange * ((double) scrollOffset / maxOffset));
                ctx.fill(trackX, listTopY, trackX + 3, listTopY + trackH, COL_DIVIDER);
                ctx.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, COL_RED);

                int navY = y + 1;
                drawMiniNavBtn(ctx, tr, 6, navY, 20, 12, "<", scrollOffset > 0, lmx, lmy,
                    () -> scrollOffset = Math.max(0, scrollOffset - 1));
                drawMiniNavBtn(ctx, tr, PANEL_W - 26, navY, 20, 12, ">", scrollOffset < maxOffset, lmx, lmy,
                    () -> scrollOffset = Math.min(maxOffset, scrollOffset + 1));
                String rangeTxt = (scrollOffset + 1) + "-" + endIdx + " / " + items.size();
                ctx.drawTextWithShadow(tr, rangeTxt, (PANEL_W - tr.getWidth(rangeTxt)) / 2, navY + 2, COL_MUTED);
                y += scrollBarH;
            }

            ctx.fill(6, y + 1, PANEL_W - 6, y + 2, COL_DIVIDER);
            String leftTotal = formatMoney(totalItems) + " pcs";
            String rightTotal = "Total: " + formatMoney(totalValue);
            ctx.drawTextWithShadow(tr, leftTotal, 8, y + 6, COL_MUTED);
            ctx.drawTextWithShadow(tr, rightTotal, PANEL_W - tr.getWidth(rightTotal) - 8, y + 6, 0xFFFDE047);

            int btnY = y + 19;
            int gap = 4;
            int w3 = (PANEL_W - 12 - (gap * 2)) / 3;
            boolean canPin = !selectedSlotIds.isEmpty();
            boolean copied = System.currentTimeMillis() < copiedUntilMs;

            drawFlatButton(
                ctx, tr, 6, btnY, w3, 16,
                canPin ? "+ Kunci" : "Terkunci",
                lmx, lmy, canPin ? COL_GREEN : COL_BTN_BORDER
            );
            if (canPin) {
                panelButtons.add(new PanelButton(6, btnY, w3, 16, () -> pinCurrentChest(screen)));
            }

            int cx = 6 + w3 + gap;
            drawFlatButton(
                ctx, tr, cx, btnY, w3, 16,
                copied ? "Tersalin!" : "Salin",
                lmx, lmy, copied ? COL_GREEN : COL_BLUE
            );
            List<ItemSummary> copySnapshot = new ArrayList<>(items);
            panelButtons.add(new PanelButton(cx, btnY, w3, 16, () -> copySummaryToClipboard(copySnapshot, screen)));

            int rx = cx + w3 + gap;
            drawFlatButton(ctx, tr, rx, btnY, w3, 16, "Reset", lmx, lmy, COL_RED);
            panelButtons.add(new PanelButton(rx, btnY, w3, 16, SnipSlotCalculator::resetAll));

            int cy = btnY + 19;
            int chestCountLabel = chestSnapshots.size() + (!selectedSlotIds.isEmpty() ? 1 : 0);
            String chestBtnLabel = (showChestPanel ? "Tutup " : "Rincian ") + "Chest (" + chestCountLabel + ")";
            drawFlatButton(
                ctx, tr, 6, cy, PANEL_W - 12, 15,
                chestBtnLabel, lmx, lmy, showChestPanel ? COL_GREEN : COL_BLUE
            );
            panelButtons.add(new PanelButton(6, cy, PANEL_W - 12, 15, () -> showChestPanel = !showChestPanel));

            if (unknownTypes > 0) {
                int uy = cy + 18;
                drawFlatButton(
                    ctx, tr, 6, uy, PANEL_W - 12, 15,
                    "Hapus barang ? (" + unknownTypes + ")",
                    lmx, lmy, COL_AMBER
                );
                panelButtons.add(new PanelButton(6, uy, PANEL_W - 12, 15, () -> removeUnknownItems(screen)));
            }

            if (priceMenuOpen) {
                int menuX = 6;
                int menuY = dropY + 15;
                int optH = 15;
                PriceSource[] sources = PriceSource.values();
                int menuH = sources.length * optH;

                ctx.fill(menuX, menuY, menuX + dropW, menuY + menuH, COL_DROPDOWN_BG);
                drawBorder(ctx, menuX, menuY, dropW, menuH, COL_BORDER);

                for (int i = 0; i < sources.length; i++) {
                    PriceSource ps = sources[i];
                    int oy = menuY + (i * optH);
                    boolean selected = ps == priceSource;
                    boolean hovered = isHovered(lmx, lmy, menuX, oy, dropW, optH);

                    if (hovered) {
                        ctx.fill(menuX + 1, oy, menuX + dropW - 1, oy + optH, COL_BTN_HOVER);
                    } else if (selected) {
                        ctx.fill(menuX + 1, oy, menuX + dropW - 1, oy + optH, COL_CARD);
                    }
                    if (selected) {
                        ctx.fill(menuX + 1, oy + 1, menuX + 3, oy + optH - 1, ps.isPersonal() ? COL_BLUE : COL_RED);
                    }
                    ctx.drawTextWithShadow(tr, ps.label, menuX + 7, oy + 4, selected ? COL_TEXT : COL_MUTED);
                    dropdownButtons.add(new PanelButton(menuX, oy, dropW, optH, () -> selectPriceSource(ps)));
                }
            }
        }

        ctx.getMatrices().popMatrix();
    }

    private static void renderChestBreakdownPanel(
            DrawContext ctx,
            TextRenderer tr,
            HandledScreen<?> screen,
            int sw,
            int sh,
            int mouseX,
            int mouseY) {
        List<SideLine> lines = new ArrayList<>();

        for (ChestSnapshot cs : chestSnapshots) {
            double sub = 0.0;
            for (PinnedItem p : cs.items.values()) {
                double unit = lookupUnitPrice(p.icon);
                if (unit > 0.0) {
                    sub += unit * p.count;
                }
            }
            lines.add(SideLine.header("Chest #" + cs.number, formatMoney(sub), COL_GREEN, cs.number));
            for (PinnedItem p : cs.items.values()) {
                double unit = lookupUnitPrice(p.icon);
                String name = tr.trimToWidth(p.icon.getName().getString(), 112);
                lines.add(SideLine.item(
                    (unit <= 0.0 ? "? " : "") + name,
                    formatStack(p.count),
                    unit <= 0.0 ? COL_AMBER : COL_MUTED
                ));
            }
        }

        Map<Item, PinnedItem> activeMap = collectActiveChestItems(screen);
        if (!activeMap.isEmpty()) {
            double sub = 0.0;
            for (PinnedItem p : activeMap.values()) {
                double unit = lookupUnitPrice(p.icon);
                if (unit > 0.0) {
                    sub += unit * p.count;
                }
            }
            lines.add(SideLine.header("Aktif (belum kunci)", formatMoney(sub), COL_BLUE, -1));
            for (PinnedItem p : activeMap.values()) {
                double unit = lookupUnitPrice(p.icon);
                String name = tr.trimToWidth(p.icon.getName().getString(), 112);
                lines.add(SideLine.item(
                    (unit <= 0.0 ? "? " : "") + name,
                    formatStack(p.count),
                    unit <= 0.0 ? COL_AMBER : COL_MUTED
                ));
            }
        }

        lastSideLineCount = lines.size();
        int maxOff = Math.max(0, lines.size() - MAX_SIDE_LINES);
        chestScrollOffset = Math.max(0, Math.min(chestScrollOffset, maxOff));
        int visibleLines = Math.min(lines.size(), MAX_SIDE_LINES);
        boolean hasScroll = lines.size() > MAX_SIDE_LINES;
        int navH = hasScroll ? 15 : 0;

        int sideH = HEADER_H + 6 + Math.max(1, visibleLines) * SIDE_LINE_H + navH + 5;
        lastSideH = sideH;

        if (sidePanelX < 0 || sidePanelY < 0) {
            sidePanelX = 10;
            sidePanelY = Math.max(28, (sh - Math.round(sideH * panelScale)) / 2);
        }
        clampSidePanelPosition(sw, sh);

        double smx = (mouseX - sidePanelX) / panelScale;
        double smy = (mouseY - sidePanelY) / panelScale;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(sidePanelX, sidePanelY);
        ctx.getMatrices().scale(panelScale, panelScale);

        ctx.fill(0, 0, SIDE_W, sideH, COL_BG);
        drawBorder(ctx, 0, 0, SIDE_W, sideH, COL_BORDER);
        ctx.fill(6, 6, 8, 23, COL_RED);

        ctx.drawTextWithShadow(tr, "PROX", 13, 7, COL_TEXT);
        int bx = 13 + tr.getWidth("PROX") + 4;
        ctx.fill(bx, 6, bx + 33, 16, COL_RED);
        ctx.drawTextWithShadow(tr, "CHEST", bx + 3, 7, 0xFFFFFFFF);
        ctx.drawTextWithShadow(tr, "Drag untuk geser", 13, 17, COL_MUTED);

        int closeX = SIDE_W - 20;
        boolean closeHover = isHovered(smx, smy, closeX, 7, 14, 14);
        ctx.fill(closeX, 7, closeX + 14, 21, closeHover ? COL_RED_HOVER : COL_BTN);
        drawBorder(ctx, closeX, 7, 14, 14, closeHover ? COL_RED_HOVER : COL_BTN_BORDER);
        ctx.drawTextWithShadow(tr, "x", closeX + 4, 10, COL_TEXT);
        sideButtons.add(new PanelButton(closeX, 7, 14, 14, () -> showChestPanel = false));

        ctx.fill(6, HEADER_H, SIDE_W - 6, HEADER_H + 1, COL_DIVIDER);

        int y = HEADER_H + 4;
        int endIdx = Math.min(lines.size(), chestScrollOffset + MAX_SIDE_LINES);
        for (int i = chestScrollOffset; i < endIdx; i++) {
            SideLine ln = lines.get(i);
            if (ln.isHeader) {
                ctx.fill(6, y, SIDE_W - 6, y + SIDE_LINE_H, COL_CARD);
                ctx.fill(6, y, 8, y + SIDE_LINE_H, ln.accent);
                ctx.drawTextWithShadow(tr, ln.left, 11, y + 2, COL_TEXT);

                int rightShift = (ln.chestNumber > 0) ? 16 : 6;
                ctx.drawTextWithShadow(tr, ln.right, SIDE_W - rightShift - tr.getWidth(ln.right), y + 2, 0xFFFDE047);

                if (ln.chestNumber > 0) {
                    int dx = SIDE_W - 15;
                    int dy = y + 1;
                    boolean dh = isHovered(smx, smy, dx, dy, 9, 9);
                    ctx.fill(dx, dy, dx + 9, dy + 9, dh ? COL_RED_HOVER : COL_BTN);
                    ctx.drawTextWithShadow(tr, "x", dx + 2, dy + 1, COL_TEXT);
                    int numToRemove = ln.chestNumber;
                    sideButtons.add(new PanelButton(dx, dy, 9, 9, () -> removeChestSnapshot(numToRemove)));
                }
            } else {
                ctx.drawTextWithShadow(tr, ln.left, 12, y + 2, ln.accent);
                ctx.drawTextWithShadow(tr, ln.right, SIDE_W - 8 - tr.getWidth(ln.right), y + 2, COL_MUTED);
            }
            y += SIDE_LINE_H;
        }

        if (hasScroll) {
            int navY = y + 2;
            drawSideNavBtn(ctx, tr, 6, navY, 20, 11, "<", chestScrollOffset > 0, smx, smy,
                () -> chestScrollOffset = Math.max(0, chestScrollOffset - 1));
            drawSideNavBtn(ctx, tr, SIDE_W - 26, navY, 20, 11, ">", chestScrollOffset < maxOff, smx, smy,
                () -> chestScrollOffset = Math.min(maxOff, chestScrollOffset + 1));
            String range = (chestScrollOffset + 1) + "-" + endIdx + " / " + lines.size();
            ctx.drawTextWithShadow(tr, range, (SIDE_W - tr.getWidth(range)) / 2, navY + 2, COL_MUTED);
        }

        ctx.getMatrices().popMatrix();
    }

    private static void drawMiniHeaderBtn(
            DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
            String label, double lmx, double lmy, Runnable action) {
        boolean hovered = isHovered(lmx, lmy, x, y, w, h);
        ctx.fill(x, y, x + w, y + h, hovered ? COL_BTN_HOVER : COL_BTN);
        drawBorder(ctx, x, y, w, h, COL_BTN_BORDER);
        ctx.drawTextWithShadow(tr, label, x + (w - tr.getWidth(label)) / 2, y + 3, COL_TEXT);
        panelButtons.add(new PanelButton(x, y, w, h, action));
    }

    private static void drawMiniNavBtn(
            DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
            String label, boolean enabled, double lmx, double lmy, Runnable action) {
        boolean hovered = enabled && isHovered(lmx, lmy, x, y, w, h);
        ctx.fill(x, y, x + w, y + h, hovered ? COL_BTN_HOVER : (enabled ? COL_BTN : COL_CARD));
        drawBorder(ctx, x, y, w, h, enabled ? COL_BTN_BORDER : COL_DIVIDER);
        ctx.drawTextWithShadow(tr, label, x + (w - tr.getWidth(label)) / 2, y + 2, enabled ? COL_TEXT : 0xFF4B5563);
        if (enabled) {
            panelButtons.add(new PanelButton(x, y, w, h, action));
        }
    }

    private static void drawSideNavBtn(
            DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
            String label, boolean enabled, double smx, double smy, Runnable action) {
        boolean hovered = enabled && isHovered(smx, smy, x, y, w, h);
        ctx.fill(x, y, x + w, y + h, hovered ? COL_BTN_HOVER : (enabled ? COL_BTN : COL_CARD));
        drawBorder(ctx, x, y, w, h, enabled ? COL_BTN_BORDER : COL_DIVIDER);
        ctx.drawTextWithShadow(tr, label, x + (w - tr.getWidth(label)) / 2, y + 2, enabled ? COL_TEXT : 0xFF4B5563);
        if (enabled) {
            sideButtons.add(new PanelButton(x, y, w, h, action));
        }
    }

    private static void drawFlatButton(
            DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
            String label, double lmx, double lmy, int accentColor) {
        boolean hovered = isHovered(lmx, lmy, x, y, w, h);
        ctx.fill(x, y, x + w, y + h, hovered ? COL_BTN_HOVER : COL_BTN);
        drawBorder(ctx, x, y, w, h, COL_BTN_BORDER);
        ctx.fill(x, y + h - 1, x + w, y + h, accentColor);
        ctx.drawTextWithShadow(tr, label, x + (w - tr.getWidth(label)) / 2, y + 4, COL_TEXT);
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String formatStack(int count) {
        int stacks = count / 64;
        int rem = count % 64;
        if (stacks > 0 && rem > 0) {
            return stacks + "st+" + rem;
        }
        if (stacks > 0) {
            return stacks + "st";
        }
        return rem + "pcs";
    }

    private static String formatMoney(double value) {
        return MONEY_FMT.format(value);
    }

    private static final class ChestSnapshot {
        final int number;
        final Map<Item, PinnedItem> items;

        ChestSnapshot(int number, Map<Item, PinnedItem> items) {
            this.number = number;
            this.items = items;
        }
    }

    private static final class SideLine {
        final boolean isHeader;
        final String left;
        final String right;
        final int accent;
        final int chestNumber;

        private SideLine(boolean isHeader, String left, String right, int accent, int chestNumber) {
            this.isHeader = isHeader;
            this.left = left;
            this.right = right;
            this.accent = accent;
            this.chestNumber = chestNumber;
        }

        static SideLine header(String left, String right, int accent, int chestNumber) {
            return new SideLine(true, left, right, accent, chestNumber);
        }

        static SideLine item(String left, String right, int accent) {
            return new SideLine(false, left, right, accent, -1);
        }
    }

    private static final class PinnedItem {
        final Item item;
        final ItemStack icon;
        int count;

        PinnedItem(Item item, ItemStack icon, int count) {
            this.item = item;
            this.icon = icon;
            this.count = count;
        }
    }

    private static final class ItemSummary {
        final Item item;
        final ItemStack icon;
        int count;
        final double unitPrice;

        ItemSummary(Item item, ItemStack icon, int count, double unitPrice) {
            this.item = item;
            this.icon = icon;
            this.count = count;
            this.unitPrice = unitPrice;
        }
    }

    private static final class PanelButton {
        final int x;
        final int y;
        final int w;
        final int h;
        final Runnable action;

        PanelButton(int x, int y, int w, int h, Runnable action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }
}