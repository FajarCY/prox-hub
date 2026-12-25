package com.prox.hub.gui;

import com.prox.hub.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

public final class SnipSlotCalculator {
    private static boolean active = false;
    private static boolean dragging = false;
    private static boolean dragMoved = false;

    private static double startX;
    private static double startY;
    private static double currX;
    private static double currY;

    private static final Set<Integer> selectedSlotIds = new LinkedHashSet<>();
    private static ToLongFunction<ItemStack> priceLookup = stack -> 0L;

    private SnipSlotCalculator() {}

    /** Opsional: sambungkan ke database harga PROX / Bursa / Personal kamu. */
    public static void setPriceLookup(ToLongFunction<ItemStack> lookup) {
        priceLookup = (lookup != null) ? lookup : stack -> 0L;
    }

    /** Panggil sekali di ProxHubClient.onInitializeClient(). */
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof HandledScreen<?> handled)) {
                return;
            }
            resetAll();

            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scancode, modifiers) -> {
                // Alt + S untuk toggle mode Snip
                if (key == GLFW.GLFW_KEY_S && Screen.hasAltDown()) {
                    active = !active;
                    dragging = false;
                    dragMoved = false;
                    return false;
                }
                if (!active) {
                    return true;
                }
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    resetAll();
                    return false;
                }
                if (key == GLFW.GLFW_KEY_R) {
                    selectedSlotIds.clear();
                    return false;
                }
                // Blokir tombol hotbar (1-9) & drop (Q) saat mode Snip aktif
                if ((key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) || key == GLFW.GLFW_KEY_Q) {
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseClick(screen).register((s, mouseX, mouseY, button) -> {
                // Alt + Klik Kiri langsung masuk mode Snip
                if (!active && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && Screen.hasAltDown()) {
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
                // Kunci semua klik mouse agar item tidak pindah / quick-move
                return false;
            });

            ScreenMouseEvents.allowMouseDrag(screen).register((s, mouseX, mouseY, button, dx, dy) -> {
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

            ScreenMouseEvents.allowMouseRelease(screen).register((s, mouseX, mouseY, button) -> {
                if (!active) {
                    return true;
                }
                if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    currX = mouseX;
                    currY = mouseY;

                    if (dragMoved) {
                        // Drag biasa = tambah seleksi; Ctrl + Drag = hapus dari seleksi
                        applyBoxSelection(handled, Screen.hasControlDown());
                    } else {
                        toggleSingleSlot(handled, mouseX, mouseY);
                    }

                    dragging = false;
                    dragMoved = false;
                }
                return false;
            });

            ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, tickDelta) -> {
                if (active || !selectedSlotIds.isEmpty()) {
                    renderOverlay(context, handled, scaledWidth, scaledHeight);
                }
            });
        });
    }

    private static void resetAll() {
        active = false;
        dragging = false;
        dragMoved = false;
        selectedSlotIds.clear();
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

    private static void renderOverlay(DrawContext ctx, HandledScreen<?> screen, int sw, int sh) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;
        int guiX = ((HandledScreenAccessor) screen).prox$getX();
        int guiY = ((HandledScreenAccessor) screen).prox$getY();

        if (active) {
            ctx.fill(0, 0, sw, sh, 0x33000000);
        }

        // Highlight slot yang sudah terseleksi (hijau)
        for (Slot slot : screen.getScreenHandler().slots) {
            if (!selectedSlotIds.contains(slot.id) || !slot.hasStack()) {
                continue;
            }
            int sx = guiX + slot.x;
            int sy = guiY + slot.y;
            ctx.fill(sx, sy, sx + 16, sy + 16, 0x5522C55E);
            ctx.drawBorder(sx, sy, 16, 16, 0xFF4ADE80);
        }

        // Preview kotak drag (biru = tambah, merah = hapus via Ctrl+Drag)
        if (dragging && dragMoved) {
            boolean removeMode = Screen.hasControlDown();
            int fillSlot = removeMode ? 0x55EF4444 : 0x5538BDF8;
            int borderCol = removeMode ? 0xFFEF4444 : 0xFF38BDF8;
            int fillBox = removeMode ? 0x22EF4444 : 0x2238BDF8;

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
                    ctx.drawBorder(sx, sy, 16, 16, borderCol);
                }
            }
            ctx.fill(minX, minY, maxX, maxY, fillBox);
            ctx.drawBorder(minX, minY, maxX - minX, maxY - minY, borderCol);
        }

        // Header status di atas layar saat mode aktif
        if (active) {
            String hint = "SNIP MODE | Drag tambah | Ctrl+Drag hapus | Klik toggle | R reset | Esc tutup";
            int hw = tr.getWidth(hint) + 12;
            int hx = (sw - hw) / 2;
            ctx.fill(hx, 6, hx + hw, 22, 0xCC0F172A);
            ctx.drawBorder(hx, 6, hw, 16, 0xFF38BDF8);
            ctx.drawTextWithShadow(tr, hint, hx + 6, 10, 0xFFE0F2FE);
        }

        // Panel rekap kalkulator
        List<ItemSummary> summaries = summarize(screen);
        if (!summaries.isEmpty()) {
            renderSummaryPanel(ctx, tr, summaries, sw, sh);
        }
    }

    private static List<ItemSummary> summarize(HandledScreen<?> screen) {
        Map<Item, ItemSummary> map = new LinkedHashMap<>();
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
                map.put(item, new ItemSummary(icon, stack.getCount()));
            } else {
                existing.count += stack.getCount();
            }
        }
        List<ItemSummary> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparingInt((ItemSummary s) -> s.count).reversed());
        return list;
    }

    private static void renderSummaryPanel(
            DrawContext ctx, TextRenderer tr, List<ItemSummary> items, int sw, int sh) {
        int maxRows = Math.min(items.size(), 10);
        int panelW = 196;
        int panelH = 38 + (maxRows * 20) + (items.size() > maxRows ? 12 : 0) + 18;
        int px = Math.max(8, sw - panelW - 10);
        int py = Math.max(28, (sh - panelH) / 2);

        ctx.fill(px, py, px + panelW, py + panelH, 0xDC0F172A);
        ctx.drawBorder(px, py, panelW, panelH, 0xFF4ADE80);

        ctx.drawTextWithShadow(tr, "PROX Snip Calculator", px + 8, py + 7, 0xFF4ADE80);
        ctx.fill(px + 6, py + 19, px + panelW - 6, py + 20, 0xFF334155);

        int y = py + 24;
        int totalItems = 0;
        long totalValue = 0L;

        for (int i = 0; i < items.size(); i++) {
            ItemSummary s = items.get(i);
            totalItems += s.count;
            totalValue += priceLookup.applyAsLong(s.icon) * s.count;

            if (i < maxRows) {
                ctx.drawItem(s.icon, px + 6, y);
                String name = tr.trimToWidth(s.icon.getName().getString(), 92);
                String qty = formatStack(s.count);
                ctx.drawTextWithShadow(tr, name, px + 26, y + 4, 0xFFF8FAFC);
                ctx.drawTextWithShadow(tr, qty, px + panelW - tr.getWidth(qty) - 8, y + 4, 0xFF38BDF8);
                y += 20;
            }
        }

        if (items.size() > maxRows) {
            ctx.drawTextWithShadow(tr, "+ " + (items.size() - maxRows) + " item lain...", px + 8, y, 0xFF94A3B8);
            y += 12;
        }

        ctx.fill(px + 6, y + 1, px + panelW - 6, y + 2, 0xFF334155);
        String totalLine = "Total: " + formatNumber(totalItems) + " pcs";
        if (totalValue > 0) {
            totalLine += " | " + formatNumber(totalValue);
        }
        ctx.drawTextWithShadow(tr, totalLine, px + 8, y + 6, 0xFFFDE047);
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

    private static String formatNumber(long value) {
        return String.format("%,d", value).replace(',', '.');
    }

    private static final class ItemSummary {
        final ItemStack icon;
        int count;

        ItemSummary(ItemStack icon, int count) {
            this.icon = icon;
            this.count = count;
        }
    }
}