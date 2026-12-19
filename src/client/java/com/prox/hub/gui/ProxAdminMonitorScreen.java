package com.prox.hub.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.sync.ProxFirebaseClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

public class ProxAdminMonitorScreen extends Screen {
    private final Screen parent;
    private final List<ProxFirebaseClient.RoomSummary> rooms = new ArrayList<>();
    private final List<String> memberRegLines = new ArrayList<>();
    private String statusText = "Siap memantau Room & Regulasi Member.";
    private boolean showRoomsTab = true;

    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("dd/MM HH:mm");

    public ProxAdminMonitorScreen(Screen parent) {
        super(Text.literal("Monitor Admin PROX"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("List Room Code"), b -> {
            showRoomsTab = true;
            loadRooms();
        }).dimensions(left, 36, 130, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Regulasi Member"), b -> {
            showRoomsTab = false;
            loadAllMemberRegs();
        }).dimensions(left + 136, 36, 130, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> {
            if (showRoomsTab) loadRooms();
            else loadAllMemberRegs();
        }).dimensions(left + panelW - 80, 36, 80, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Kembali"), b -> this.client.setScreen(parent))
            .dimensions(left, this.height - 28, 80, 20).build());

        loadRooms();
    }

    private void loadRooms() {
        statusText = "Mengambil daftar Room Code aktif...";
        ProxFirebaseClient.fetchActiveRoomsAsync().thenAccept(list -> {
            if (this.client == null) return;
            this.client.execute(() -> {
                rooms.clear();
                rooms.addAll(list);
                statusText = "Ditemukan " + rooms.size() + " Room aktif.";
            });
        });
    }

    private void loadAllMemberRegs() {
        statusText = "Mengambil daftar regulasi pribadi member...";
        ProxFirebaseClient.fetchAllUserRegulationsAsync().thenAccept(obj -> {
            if (this.client == null) return;
            this.client.execute(() -> {
                memberRegLines.clear();
                for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    JsonObject reg = e.getValue().getAsJsonObject();
                    String ign = reg.has("ign") ? reg.get("ign").getAsString() : e.getKey();
                    int count = (reg.has("items") && reg.get("items").isJsonArray()) ? reg.getAsJsonArray("items").size() : 0;
                    long updatedAt = reg.has("updatedAt") ? reg.get("updatedAt").getAsLong() : 0L;
                    String time = updatedAt > 0 ? TIME_FMT.format(new Date(updatedAt)) : "-";
                    memberRegLines.add(ign + "  |  " + count + " item  |  Update: " + time);
                }
                statusText = "Memantau " + memberRegLines.size() + " regulasi member.";
            });
        });
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        if (showRoomsTab) {
            int centerX = this.width / 2;
            int panelW = Math.min(460, this.width - 24);
            int left = centerX - panelW / 2;
            int y = 78;
            for (ProxFirebaseClient.RoomSummary r : rooms) {
                if (mouseX >= left && mouseX <= left + panelW && mouseY >= y && mouseY <= y + 16) {
                    ProxConfigManager.get().roomCode = r.roomCode();
                    ProxConfigManager.save();
                    ProxFirebaseClient.pullRoomAsync();
                    statusText = "Pindah ke room: " + r.roomCode();
                    return true;
                }
                y += 18;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx, mouseX, mouseY, delta);
        int centerX = this.width / 2;
        int panelW = Math.min(460, this.width - 24);
        int left = centerX - panelW / 2;

        ctx.drawCenteredTextWithShadow(this.textRenderer, "PANEL MONITOR ADMIN • PROX HUB", centerX, 12, 0xFFAA66);
        ctx.drawCenteredTextWithShadow(this.textRenderer, statusText, centerX, 24, 0xAAAAAA);

        int top = 64;
        int bottom = this.height - 36;
        ctx.fill(left, top, left + panelW, bottom, 0x880F141E);

        int y = top + 14;
        if (showRoomsTab) {
            ctx.drawTextWithShadow(this.textRenderer, "Klik nama room untuk langsung pindah:", left + 8, top + 4, 0xFFE58A);
            for (ProxFirebaseClient.RoomSummary r : rooms) {
                String time = r.updatedAt() > 0 ? TIME_FMT.format(new Date(r.updatedAt())) : "-";
                String line = r.roomCode() + "  •  Actor: " + r.lastActor() + "  •  " + time;
                boolean active = r.roomCode().equalsIgnoreCase(ProxConfigManager.get().roomCode);
                ctx.drawTextWithShadow(this.textRenderer, (active ? "► " : "") + line, left + 8, y, active ? 0x66FF99 : 0xEEEEEE);
                y += 18;
                if (y > bottom - 14) break;
            }
        } else {
            ctx.drawTextWithShadow(this.textRenderer, "Daftar Member dengan Regulasi Pribadi:", left + 8, top + 4, 0xFFE58A);
            for (String line : memberRegLines) {
                ctx.drawTextWithShadow(this.textRenderer, line, left + 8, y, 0xEEEEEE);
                y += 18;
                if (y > bottom - 14) break;
            }
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}