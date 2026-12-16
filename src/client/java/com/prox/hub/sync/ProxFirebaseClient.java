package com.prox.hub.sync;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.model.ProxDataState;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class ProxFirebaseClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("prox-hub");
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(6))
        .build();

    private ProxFirebaseClient() {
    }

    private static boolean isConnectionAllowed() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        return cfg.autoConnectFirebase && cfg.firebaseUrl != null && !cfg.firebaseUrl.isBlank();
    }

    private static String normalizeBaseUrl() {
        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        if (cfg.firebaseUrl == null || cfg.firebaseUrl.isBlank()) {
            return null;
        }
        String base = cfg.firebaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            return null;
        }
        return base;
    }

    private static String buildRoomEndpoint() {
        String base = normalizeBaseUrl();
        if (base == null) return null;
        String encodedRoom = URLEncoder.encode(ProxConfigManager.get().roomCode, StandardCharsets.UTF_8).replace("+", "%20");
        return base + "/dungeon_rooms/" + encodedRoom + ".json";
    }

    private static String buildEconomyEndpoint() {
        String base = normalizeBaseUrl();
        if (base == null) return null;
        return base + "/economy.json";
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String getClientUuidString() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null && client.getSession().getUuidOrNull() != null) {
            return client.getSession().getUuidOrNull().toString().toLowerCase(Locale.ROOT);
        }
        return "offline-uuid-" + currentActor().toLowerCase(Locale.ROOT);
    }

    private static String currentActor() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null) {
            return client.getSession().getUsername();
        }
        return "Player";
    }

    /**
     * Verifikasi Akun IGN + PIN dan mengunci akun secara permanen ke UUID Minecraft pemain ini
     * sehingga tidak dapat dipakai oleh pemain lain meski PIN diketahui.
     */
    public static CompletableFuture<Boolean> verifyAndBindAccountAsync(String ignInput, String pinInput) {
        String base = normalizeBaseUrl();
        if (base == null) {
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Isi URL Firebase terlebih dahulu.");
            return CompletableFuture.completedFuture(false);
        }
        String ign = ignInput == null ? "" : ignInput.trim();
        String pin = pinInput == null ? "" : pinInput.trim();
        if (ign.isEmpty() || pin.isEmpty()) {
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Username & PIN wajib diisi.");
            return CompletableFuture.completedFuture(false);
        }

        // Cek kesesuaian IGN yang diinput dengan nama sesi Minecraft yang sedang aktif
        String activeMcName = currentActor();
        if (!activeMcName.equalsIgnoreCase(ign)) {
            String warn = "DITOLAK: Akun MC aktif (" + activeMcName + ") tidak cocok dengan IGN (" + ign + ")!";
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", warn);
            logAuditAsync("LOGIN_REJECTED_IGN_MISMATCH", activeMcName + " mencoba memakai akun " + ign);
            return CompletableFuture.completedFuture(false);
        }

        String memberKey = ign.toLowerCase(Locale.ROOT);
        String memberUrl = base + "/guild_members/" + URLEncoder.encode(memberKey, StandardCharsets.UTF_8) + ".json";
        String myUuid = getClientUuidString();
        String inputHash = sha256(pin);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(memberUrl))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenCompose(resp -> {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "HTTP Error " + resp.statusCode());
                    return CompletableFuture.completedFuture(false);
                }
                String body = resp.body();
                if (body == null || body.isBlank() || "null".equals(body.trim())) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Akun tidak ditemukan. Daftar di Discord!");
                    return CompletableFuture.completedFuture(false);
                }
                JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
                boolean active = !obj.has("active") || obj.get("active").getAsBoolean();
                if (!active) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Akun dinonaktifkan oleh Admin.");
                    return CompletableFuture.completedFuture(false);
                }

                String storedHash = getStringOrNull(obj, "pinHash");
                if (storedHash == null || !storedHash.equalsIgnoreCase(inputHash)) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "PIN salah!");
                    logAuditAsync("LOGIN_WRONG_PIN", "Percobaan PIN salah pada akun " + ign + " (UUID: " + myUuid + ")");
                    return CompletableFuture.completedFuture(false);
                }

                String boundUuid = getStringOrNull(obj, "boundUuid");
                String role = getStringOrNull(obj, "role");
                if (role == null || role.isBlank()) role = "MEMBER";

                if (boundUuid != null && !boundUuid.isBlank() && !boundUuid.equalsIgnoreCase(myUuid)) {
                    String msg = "TERKUNCI: Akun ini sudah terikat ke device/UUID lain!";
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", msg);
                    logAuditAsync("ACCOUNT_SHARE_BLOCKED", "UUID " + myUuid + " ditolak mengakses akun " + ign + " (milik UUID " + boundUuid + ")");
                    return CompletableFuture.completedFuture(false);
                }

                // Jika belum terikat UUID, ikat otomatis sekarang ke UUID pemain ini
                if (boundUuid == null || boundUuid.isBlank()) {
                    JsonObject bindPatch = new JsonObject();
                    bindPatch.addProperty("boundUuid", myUuid);
                    bindPatch.addProperty("boundAt", System.currentTimeMillis());
                    HttpRequest patchReq = HttpRequest.newBuilder()
                        .uri(URI.create(memberUrl))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString(GSON.toJson(bindPatch), StandardCharsets.UTF_8))
                        .build();
                    HTTP.sendAsync(patchReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                }

                ProxDataState.get().setAccountAuthState(true, ign, role, "Terverifikasi (" + role + ") • UUID Locked");
                logAuditAsync("LOGIN_SUCCESS", ign + " login dari Mod 1.21.11 (UUID: " + myUuid + ")");
                return CompletableFuture.completedFuture(true);
            })
            .exceptionally(ex -> {
                ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Gagal koneksi: " + ex.getMessage());
                return false;
            });
    }

    public static void logAuditAsync(String action, String detail) {
        if (!isConnectionAllowed()) return;
        String base = normalizeBaseUrl();
        if (base == null) return;

        JsonObject logEntry = new JsonObject();
        logEntry.addProperty("timestamp", System.currentTimeMillis());
        logEntry.addProperty("actor", currentActor());
        logEntry.addProperty("uuid", getClientUuidString());
        logEntry.addProperty("source", "MOD_1.21.11");
        logEntry.addProperty("action", action);
        logEntry.addProperty("detail", detail);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(base + "/audit_logs.json"))
            .timeout(Duration.ofSeconds(6))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(logEntry), StandardCharsets.UTF_8))
            .build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    public static CompletableFuture<Boolean> pullRoomAsync() {
        if (!isConnectionAllowed()) {
            ProxDataState.get().setSyncStatus("OFFLINE (AMAN)");
            return CompletableFuture.completedFuture(false);
        }
        String endpoint = buildRoomEndpoint();
        if (endpoint == null) {
            ProxDataState.get().setSyncStatus("NO URL");
            return CompletableFuture.completedFuture(false);
        }

        ProxDataState.get().setSyncStatus("SYNCING");
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();

        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(response -> {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    ProxDataState.get().setSyncStatus("ERR " + response.statusCode());
                    return false;
                }
                parseRoomPayload(response.body());
                ProxDataState.get().setSyncStatus("SYNCED");
                ProxDataState.get().setLastSyncAt(System.currentTimeMillis());
                return true;
            })
            .exceptionally(ex -> {
                LOGGER.warn("Firebase GET failed: {}", ex.getMessage());
                ProxDataState.get().setSyncStatus("NET ERR");
                return false;
            });
    }

    public static CompletableFuture<Boolean> pushBossCustomTimerAsync(String bossKey, int minutes, int seconds, String actor) {
        ProxDataState.BossTimer timer = ProxDataState.get().setCustomBossTimer(bossKey, minutes, seconds, actor);
        if (timer == null) {
            return CompletableFuture.completedFuture(false);
        }
        if (!isConnectionAllowed() || !ProxDataState.get().isAccountVerified()) {
            ProxDataState.get().setSyncStatus("LOKAL ONLY");
            return CompletableFuture.completedFuture(true);
        }

        String endpoint = buildRoomEndpoint();
        if (endpoint == null) return CompletableFuture.completedFuture(false);

        ProxConfigManager.ProxConfig cfg = ProxConfigManager.get();
        JsonObject bossPayload = new JsonObject();
        bossPayload.addProperty("killedAt", timer.killedAt);
        bossPayload.addProperty("spawnAt", timer.spawnAt);
        bossPayload.addProperty("updatedBy", actor);

        JsonObject patchBody = new JsonObject();
        patchBody.addProperty("roomCode", cfg.roomCode);
        patchBody.addProperty("updatedAt", timer.killedAt);
        patchBody.addProperty("lastActor", actor);
        patchBody.add("bosses/" + bossKey, bossPayload);

        logAuditAsync("BOSS_TIMER_SET", timer.displayName + " diatur ke " + minutes + "m " + seconds + "s oleh " + actor);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(GSON.toJson(patchBody), StandardCharsets.UTF_8))
            .build();

        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(response -> {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    ProxDataState.get().setSyncStatus("PATCH ERR " + response.statusCode());
                    return false;
                }
                ProxDataState.get().setSyncStatus("SYNCED");
                ProxDataState.get().setLastSyncAt(System.currentTimeMillis());
                return true;
            })
            .exceptionally(ex -> {
                ProxDataState.get().setSyncStatus("NET ERR");
                return false;
            });
    }

    public static CompletableFuture<Boolean> pushBossResetAsync(String bossKey, String actor) {
        return pushBossCustomTimerAsync(bossKey, 60, 0, actor);
    }

    private static void parseRoomPayload(String body) {
        if (body == null || body.isBlank() || "null".equals(body.trim())) return;
        JsonElement rootEl = JsonParser.parseString(body);
        if (!rootEl.isJsonObject()) return;
        JsonObject root = rootEl.getAsJsonObject();

        if (root.has("bosses") && root.get("bosses").isJsonObject()) {
            JsonObject bossesObj = root.getAsJsonObject("bosses");
            for (ProxDataState.BossDefinition def : ProxDataState.BOSSES) {
                if (!bossesObj.has(def.key()) || !bossesObj.get(def.key()).isJsonObject()) continue;
                JsonObject bossObj = bossesObj.getAsJsonObject(def.key());
                Long killedAt = getLongOrNull(bossObj, "killedAt");
                Long spawnAt = getLongOrNull(bossObj, "spawnAt");
                String updatedBy = getStringOrNull(bossObj, "updatedBy");
                ProxDataState.get().applyRemoteBossState(def.key(), killedAt, spawnAt, updatedBy);
            }
        }

        if (root.has("economy") && root.get("economy").isJsonObject()) {
            JsonObject ecoObj = root.getAsJsonObject("economy");
            long remoteAt = (ecoObj.has("updatedAt") && ecoObj.get("updatedAt").isJsonPrimitive())
                ? ecoObj.get("updatedAt").getAsLong() : 0L;
            if (remoteAt > ProxDataState.get().getEconomyUpdatedAt()) {
                ProxDataState.get().applyRemoteEconomy(ecoObj, remoteAt);
            }
        }
    }

    public static CompletableFuture<Boolean> economyChanged() {
        ProxDataState.get().markEconomyEdited();
        if (!isConnectionAllowed() || !ProxDataState.get().isAccountVerified()) {
            return CompletableFuture.completedFuture(false);
        }
        return pushEconomyAsync();
    }

    public static CompletableFuture<Boolean> pushEconomyAsync() {
        if (!isConnectionAllowed() || !ProxDataState.get().isAccountVerified()) {
            ProxDataState.get().setSyncStatus("TERKUNCI / OFFLINE");
            return CompletableFuture.completedFuture(false);
        }
        String ecoEndpoint = buildEconomyEndpoint();
        String roomEndpoint = buildRoomEndpoint();
        if (ecoEndpoint == null) return CompletableFuture.completedFuture(false);

        ProxDataState.get().setSyncStatus("SYNCING");
        JsonObject payload = ProxDataState.get().buildEconomyJson(currentActor());
        String jsonBody = GSON.toJson(payload);

        HttpRequest ecoRequest = HttpRequest.newBuilder()
            .uri(URI.create(ecoEndpoint))
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
            .build();

        CompletableFuture<Boolean> ecoFuture = HTTP.sendAsync(ecoRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(response -> {
                boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
                if (!ok) {
                    ProxDataState.get().setSyncStatus("ECO ERR " + response.statusCode());
                } else {
                    ProxDataState.get().setSyncStatus("SYNCED");
                    ProxDataState.get().setLastSyncAt(System.currentTimeMillis());
                }
                return ok;
            })
            .exceptionally(ex -> {
                ProxDataState.get().setSyncStatus("NET ERR");
                return false;
            });

        if (roomEndpoint != null) {
            JsonObject roomPatch = new JsonObject();
            roomPatch.addProperty("roomCode", ProxConfigManager.get().roomCode);
            roomPatch.add("economy", payload);
            roomPatch.add("orders", payload.get("orders"));
            roomPatch.add("bomOrders", payload.get("bomOrders"));

            HttpRequest roomRequest = HttpRequest.newBuilder()
                .uri(URI.create(roomEndpoint))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(GSON.toJson(roomPatch), StandardCharsets.UTF_8))
                .build();

            HTTP.sendAsync(roomRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }

        return ecoFuture;
    }

    public static CompletableFuture<Boolean> pullEconomyAsync() {
        if (!isConnectionAllowed()) {
            return CompletableFuture.completedFuture(false);
        }
        String endpoint = buildEconomyEndpoint();
        if (endpoint == null) return CompletableFuture.completedFuture(false);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenCompose(response -> {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    return CompletableFuture.completedFuture(false);
                }
                String body = response.body();
                if (body == null || body.isBlank() || "null".equals(body.trim())) {
                    return CompletableFuture.completedFuture(false);
                }
                JsonElement el = JsonParser.parseString(body);
                if (!el.isJsonObject()) return CompletableFuture.completedFuture(false);
                JsonObject root = el.getAsJsonObject();
                long remoteAt = (root.has("updatedAt") && root.get("updatedAt").isJsonPrimitive())
                    ? root.get("updatedAt").getAsLong() : 0L;
                long localAt = ProxDataState.get().getEconomyUpdatedAt();
                if (remoteAt > localAt) {
                    ProxDataState.get().applyRemoteEconomy(root, remoteAt);
                    return CompletableFuture.completedFuture(true);
                }
                return CompletableFuture.completedFuture(true);
            })
            .exceptionally(ex -> false);
    }

    public static CompletableFuture<Boolean> sendReceiptToDiscordAsync(String actorName) {
        String webhookUrl = ProxConfigManager.get().discordWebhookUrl;
        if (webhookUrl == null || webhookUrl.isBlank() || !webhookUrl.startsWith("https://")) {
            return CompletableFuture.completedFuture(false);
        }

        List<ProxDataState.ReceiptRow> rows = ProxDataState.get().getReceiptRows();
        if (rows.isEmpty()) return CompletableFuture.completedFuture(false);

        double sumSell = 0;
        double sumBuy = 0;
        StringBuilder itemsDesc = new StringBuilder();
        int index = 1;
        for (ProxDataState.ReceiptRow r : rows) {
            if ("JUAL".equals(r.type())) sumSell += r.subtotal();
            else sumBuy += r.subtotal();

            if (index <= 15) {
                itemsDesc.append(String.format("%d. **[%s]** %s (`%dpcs` @ V$%,.2f) = **V$%,.2f**\n",
                    index, r.type(), r.itemName(), r.totalPcs(), r.unitPrice(), r.subtotal()));
            }
            index++;
        }
        if (rows.size() > 15) {
            itemsDesc.append("...dan ").append(rows.size() - 15).append(" item lainnya.\n");
        }
        double net = sumSell - sumBuy;

        JsonObject embed = new JsonObject();
        embed.addProperty("title", "🧾 NOTA TRANSAKSI — PROX HUB (" + ProxConfigManager.get().roomCode + ")");
        embed.addProperty("description", itemsDesc.toString());
        embed.addProperty("color", net >= 0 ? 2278750 : 15548997);

        JsonArray fields = new JsonArray();
        addEmbedField(fields, "Kasir / Member", actorName, true);
        addEmbedField(fields, "Nota Jual (+)", String.format("V$%,.2f", sumSell), true);
        addEmbedField(fields, "Nota Beli (-)", String.format("V$%,.2f", sumBuy), true);
        addEmbedField(fields, "Laba / Selisih Bersih", String.format("%sV$%,.2f", net >= 0 ? "+" : "", net), false);
        embed.add("fields", fields);

        JsonObject footer = new JsonObject();
        footer.addProperty("text", "LimitCY Studio • PROX HUB 1.21.11");
        embed.add("footer", footer);

        logAuditAsync("RECEIPT_SENT_DISCORD", actorName + " mengirim nota (" + rows.size() + " item, Laba V$" + String.format("%.2f", net) + ")");
        return postDiscordEmbed(webhookUrl, embed);
    }

    public static CompletableFuture<Boolean> sendSplitLootToDiscordAsync(
        String actorName, double totalPool, double taxPercent, double taxAmount, int members, double perPerson
    ) {
        String webhookUrl = ProxConfigManager.get().discordWebhookUrl;
        if (webhookUrl == null || webhookUrl.isBlank() || !webhookUrl.startsWith("https://")) {
            return CompletableFuture.completedFuture(false);
        }

        JsonObject embed = new JsonObject();
        embed.addProperty("title", "💰 PEMBAGIAN HASIL PARTY (SPLIT LOOT) — PROX HUB");
        embed.addProperty("description", "Rekap pembagian loot dungeon/farming oleh **" + actorName + "**.");
        embed.addProperty("color", 3066993);

        JsonArray fields = new JsonArray();
        addEmbedField(fields, "Total Hasil Loot", String.format("V$%,.2f", totalPool), true);
        addEmbedField(fields, "Kas Guild (" + String.format("%.0f%%", taxPercent) + ")", String.format("V$%,.2f", taxAmount), true);
        addEmbedField(fields, "Jumlah Party", members + " Orang", true);
        addEmbedField(fields, "Bagian Bersih / Orang", String.format("V$%,.2f", perPerson), false);
        embed.add("fields", fields);

        JsonObject footer = new JsonObject();
        footer.addProperty("text", "LimitCY Studio • PROX HUB 1.21.11");
        embed.add("footer", footer);

        logAuditAsync("SPLIT_LOOT_DISCORD", actorName + " membagikan V$" + String.format("%.2f", totalPool) + " ke " + members + " anggota");
        return postDiscordEmbed(webhookUrl, embed);
    }

    private static void addEmbedField(JsonArray fields, String name, String value, boolean inline) {
        JsonObject f = new JsonObject();
        f.addProperty("name", name);
        f.addProperty("value", value);
        f.addProperty("inline", inline);
        fields.add(f);
    }

    private static CompletableFuture<Boolean> postDiscordEmbed(String webhookUrl, JsonObject embed) {
        JsonArray embeds = new JsonArray();
        embeds.add(embed);

        JsonObject root = new JsonObject();
        root.addProperty("username", "PROX HUB Kasir");
        root.add("embeds", embeds);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(webhookUrl.trim()))
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(root), StandardCharsets.UTF_8))
            .build();

        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(resp -> resp.statusCode() >= 200 && resp.statusCode() < 300)
            .exceptionally(ex -> {
                LOGGER.warn("Gagal mengirim ke Discord Webhook: {}", ex.getMessage());
                return false;
            });
    }

    private static Long getLongOrNull(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            return obj.get(key).getAsLong();
        } catch (Exception e) {
            return null;
        }
    }

    private static String getStringOrNull(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) return null;
        try {
            return obj.get(key).getAsString();
        } catch (Exception e) {
            return null;
        }
    }
}