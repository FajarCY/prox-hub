package com.prox.hub.sync;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.prox.hub.config.ProxConfigManager;
import com.prox.hub.model.ProxDataState;
import net.minecraft.client.MinecraftClient;
import org.mindrot.jbcrypt.BCrypt;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class ProxFirebaseClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("prox-hub");
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(6))
        .build();

    private static final String PROXY_BASE_URL = "https://web-prox-indexhtml.vercel.app/api/prox";

    private ProxFirebaseClient() {
    }

    public record RoomSummary(String roomCode, long updatedAt, String lastActor) {}

    private static boolean isConnectionAllowed() {
        return ProxConfigManager.get().autoConnectFirebase;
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

    private static CompletableFuture<HttpResponse<String>> postProxy(JsonObject body) {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(PROXY_BASE_URL))
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
            .build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    public static CompletableFuture<Boolean> verifyAndBindAccountAsync(String ignInput, String pinInput) {
        String ign = ignInput == null ? "" : ignInput.trim();
        String pin = pinInput == null ? "" : pinInput.trim();
        if (ign.isEmpty() || pin.isEmpty()) {
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Username & PIN wajib diisi.");
            return CompletableFuture.completedFuture(false);
        }

        String activeMcName = currentActor();
        String myUuid = getClientUuidString();

        boolean inputMatchesSession = activeMcName.equalsIgnoreCase(ign) || myUuid.equalsIgnoreCase(ign);
        if (!inputMatchesSession) {
            String warn = "DITOLAK: Akun MC aktif (" + activeMcName + ") tidak cocok dengan input (" + ign + ")!";
            ProxDataState.get().setAccountAuthState(false, "", "GUEST", warn);
            logAuditAsync("LOGIN_REJECTED_IGN_MISMATCH", activeMcName + " mencoba memakai akun " + ign);
            return CompletableFuture.completedFuture(false);
        }

        JsonObject authReq = new JsonObject();
        authReq.addProperty("action", "auth");
        authReq.addProperty("ign", ign);
        authReq.addProperty("uuid", myUuid);

        String inputSha256 = sha256(pin);

        return postProxy(authReq)
            .thenCompose(resp -> {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Akun tidak ditemukan / HTTP " + resp.statusCode());
                    return CompletableFuture.completedFuture(false);
                }

                JsonObject resObj = JsonParser.parseString(resp.body()).getAsJsonObject();
                if (!resObj.has("ok") || !resObj.get("ok").getAsBoolean() || !resObj.has("account")) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Akun tidak ditemukan di server.");
                    return CompletableFuture.completedFuture(false);
                }

                String matchedKey = getStringOrNull(resObj, "key");
                JsonObject obj = resObj.getAsJsonObject("account");

                boolean isLocked = obj.has("is_locked") && obj.get("is_locked").getAsBoolean();
                long lockedUntil = obj.has("locked_until") && obj.get("locked_until").isJsonPrimitive()
                    ? obj.get("locked_until").getAsLong() : 0L;
                if (isLocked || (lockedUntil > System.currentTimeMillis())) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Akun dikunci oleh Admin.");
                    return CompletableFuture.completedFuture(false);
                }

                String storedHash = getStringOrNull(obj, "pin_hash");
                boolean pinOk = false;
                if (storedHash != null && storedHash.startsWith("$2")) {
                    pinOk = BCrypt.checkpw(pin, storedHash);
                } else if (storedHash != null) {
                    pinOk = storedHash.equalsIgnoreCase(inputSha256);
                }

                if (!pinOk) {
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", "PIN salah!");
                    logAuditAsync("LOGIN_WRONG_PIN", "Percobaan PIN salah pada akun " + activeMcName + " (UUID: " + myUuid + ")");
                    return CompletableFuture.completedFuture(false);
                }

                String gameUuid = getStringOrNull(obj, "game_uuid");
                String role = getStringOrNull(obj, "role");
                if (role == null || role.isBlank()) role = "member";

                if (gameUuid != null && !gameUuid.isBlank() && !gameUuid.equalsIgnoreCase(myUuid)) {
                    String msg = "TERKUNCI: Akun ini sudah terikat ke device/UUID lain!";
                    ProxDataState.get().setAccountAuthState(false, "", "GUEST", msg);
                    logAuditAsync("ACCOUNT_SHARE_BLOCKED", "UUID " + myUuid + " ditolak mengakses akun " + activeMcName);
                    return CompletableFuture.completedFuture(false);
                }

                if ((gameUuid == null || gameUuid.isBlank()) && matchedKey != null) {
                    JsonObject bindReq = new JsonObject();
                    bindReq.addProperty("action", "bind_uuid");
                    bindReq.addProperty("memberKey", matchedKey);
                    bindReq.addProperty("uuid", myUuid);
                    postProxy(bindReq);
                }

                String displayName = getStringOrNull(obj, "nickname");
                if (displayName == null || displayName.isBlank()) displayName = activeMcName;
                String roleUpper = role.toUpperCase(Locale.ROOT);

                ProxDataState.get().setAccountAuthState(true, displayName, roleUpper, "Terverifikasi (" + roleUpper + ") • UUID Locked");
                ProxConfigManager.grantPinSession24Hours();
                logAuditAsync("LOGIN_SUCCESS", displayName + " login dari Mod (UUID: " + myUuid + ")");
                return CompletableFuture.completedFuture(true);
            })
            .exceptionally(ex -> {
                ProxDataState.get().setAccountAuthState(false, "", "GUEST", "Gagal koneksi proxy: " + ex.getMessage());
                return false;
            });
    }

    public static void logAuditAsync(String action, String detail) {
        if (!isConnectionAllowed()) return;

        JsonObject logEntry = new JsonObject();
        logEntry.addProperty("timestamp", System.currentTimeMillis());
        logEntry.addProperty("actor", currentActor());
        logEntry.addProperty("uuid", getClientUuidString());
        logEntry.addProperty("source", "MOD_1.21.8");
        logEntry.addProperty("action", action);
        logEntry.addProperty("detail", detail);

        JsonObject body = new JsonObject();
        body.addProperty("action", "audit");
        body.add("entry", logEntry);
        postProxy(body);
    }

    public static CompletableFuture<Boolean> pullRoomAsync() {
        if (!isConnectionAllowed()) {
            ProxDataState.get().setSyncStatus("OFFLINE (AMAN)");
            return CompletableFuture.completedFuture(false);
        }
        String encodedRoom = URLEncoder.encode(ProxConfigManager.get().roomCode, StandardCharsets.UTF_8);
        String url = PROXY_BASE_URL + "?action=room&roomCode=" + encodedRoom;

        ProxDataState.get().setSyncStatus("SYNCING");
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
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
                LOGGER.warn("Proxy GET room failed: {}", ex.getMessage());
                ProxDataState.get().setSyncStatus("NET ERR");
                return false;
            });
    }

    public static CompletableFuture<List<RoomSummary>> fetchActiveRoomsAsync() {
        if (!isConnectionAllowed()) {
            return CompletableFuture.completedFuture(List.of());
        }
        String url = PROXY_BASE_URL + "?action=rooms";
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(resp -> {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) return List.<RoomSummary>of();
                JsonElement el = JsonParser.parseString(resp.body());
                if (!el.isJsonArray()) return List.<RoomSummary>of();
                List<RoomSummary> list = new ArrayList<>();
                for (JsonElement item : el.getAsJsonArray()) {
                    if (!item.isJsonObject()) continue;
                    JsonObject obj = item.getAsJsonObject();
                    String code = getStringOrNull(obj, "roomCode");
                    Long updatedAt = getLongOrNull(obj, "updatedAt");
                    String actor = getStringOrNull(obj, "lastActor");
                    if (code != null && !code.isBlank()) {
                        list.add(new RoomSummary(code, updatedAt != null ? updatedAt : 0L, actor != null ? actor : "-"));
                    }
                }
                return list;
            })
            .exceptionally(ex -> List.of());
    }

    public static CompletableFuture<JsonObject> fetchUserRegulationAsync(String ign) {
        if (ign == null || ign.isBlank()) {
            return CompletableFuture.completedFuture(new JsonObject());
        }
        String url = PROXY_BASE_URL + "?action=user_reg&ign=" + URLEncoder.encode(ign.trim(), StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(resp -> {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) return new JsonObject();
                JsonElement el = JsonParser.parseString(resp.body());
                return el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
            })
            .exceptionally(ex -> new JsonObject());
    }

    public static CompletableFuture<JsonObject> fetchAllUserRegulationsAsync() {
        if (!isConnectionAllowed()) {
            return CompletableFuture.completedFuture(new JsonObject());
        }
        String url = PROXY_BASE_URL + "?action=all_user_regs";
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(resp -> {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) return new JsonObject();
                JsonElement el = JsonParser.parseString(resp.body());
                return el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
            })
            .exceptionally(ex -> new JsonObject());
    }

    public static CompletableFuture<Boolean> pushUserRegulationAsync(String ign, JsonArray itemsArray) {
        if (ign == null || ign.isBlank()) {
            return CompletableFuture.completedFuture(false);
        }
        JsonObject body = new JsonObject();
        body.addProperty("action", "user_reg_save");
        body.addProperty("ign", ign);
        body.addProperty("updatedBy", currentActor());
        body.add("items", itemsArray);

        return postProxy(body)
            .thenApply(resp -> {
                boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
                if (!ok) {
                    LOGGER.warn("Gagal simpan regulasi pribadi (HTTP {}): {}", resp.statusCode(), resp.body());
                }
                return ok;
            })
            .exceptionally(ex -> {
                LOGGER.warn("Error koneksi simpan regulasi pribadi: {}", ex.getMessage());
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

        JsonObject body = new JsonObject();
        body.addProperty("action", "boss_timer");
        body.addProperty("roomCode", ProxConfigManager.get().roomCode);
        body.addProperty("bossKey", bossKey);
        body.addProperty("killedAt", timer.killedAt);
        body.addProperty("spawnAt", timer.spawnAt);
        body.addProperty("updatedBy", actor);

        logAuditAsync("BOSS_TIMER_SET", timer.displayName + " diatur ke " + minutes + "m " + seconds + "s oleh " + actor);

        return postProxy(body)
            .thenApply(response -> {
                boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
                ProxDataState.get().setSyncStatus(ok ? "SYNCED" : "ERR " + response.statusCode());
                if (ok) ProxDataState.get().setLastSyncAt(System.currentTimeMillis());
                return ok;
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

        ProxDataState.get().setSyncStatus("SYNCING");
        JsonObject payload = ProxDataState.get().buildEconomyJson(currentActor());

        JsonObject body = new JsonObject();
        body.addProperty("action", "economy_push");
        body.addProperty("roomCode", ProxConfigManager.get().roomCode);
        body.add("payload", payload);

        return postProxy(body)
            .thenApply(response -> {
                boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
                ProxDataState.get().setSyncStatus(ok ? "SYNCED" : "ECO ERR " + response.statusCode());
                if (ok) ProxDataState.get().setLastSyncAt(System.currentTimeMillis());
                return ok;
            })
            .exceptionally(ex -> {
                ProxDataState.get().setSyncStatus("NET ERR");
                return false;
            });
    }

    public static CompletableFuture<Boolean> pullEconomyAsync() {
        if (!isConnectionAllowed()) {
            return CompletableFuture.completedFuture(false);
        }
        String url = PROXY_BASE_URL + "?action=economy";

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(response -> {
                if (response.statusCode() < 200 || response.statusCode() >= 300) return false;
                String body = response.body();
                if (body == null || body.isBlank() || "null".equals(body.trim())) return false;
                JsonElement el = JsonParser.parseString(body);
                if (!el.isJsonObject()) return false;
                JsonObject root = el.getAsJsonObject();
                long remoteAt = (root.has("updatedAt") && root.get("updatedAt").isJsonPrimitive())
                    ? root.get("updatedAt").getAsLong() : 0L;
                if (remoteAt > ProxDataState.get().getEconomyUpdatedAt()) {
                    ProxDataState.get().applyRemoteEconomy(root, remoteAt);
                }
                return true;
            })
            .exceptionally(ex -> false);
    }

    public static CompletableFuture<Boolean> sendReceiptToDiscordAsync(String actorName) {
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
        footer.addProperty("text", "LimitCY Studio • PROX HUB");
        embed.add("footer", footer);

        logAuditAsync("RECEIPT_SENT_DISCORD", actorName + " mengirim nota (" + rows.size() + " item)");
        return postDiscordEmbedViaProxy(embed);
    }

    public static CompletableFuture<Boolean> sendSplitLootToDiscordAsync(
        String actorName, double totalPool, double taxPercent, double taxAmount, int members, double perPerson
    ) {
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
        footer.addProperty("text", "LimitCY Studio • PROX HUB");
        embed.add("footer", footer);

        logAuditAsync("SPLIT_LOOT_DISCORD", actorName + " membagikan V$" + String.format("%.2f", totalPool));
        return postDiscordEmbedViaProxy(embed);
    }

    private static void addEmbedField(JsonArray fields, String name, String value, boolean inline) {
        JsonObject f = new JsonObject();
        f.addProperty("name", name);
        f.addProperty("value", value);
        f.addProperty("inline", inline);
        fields.add(f);
    }

    private static CompletableFuture<Boolean> postDiscordEmbedViaProxy(JsonObject embed) {
        JsonObject body = new JsonObject();
        body.addProperty("action", "discord");
        body.add("embed", embed);

        return postProxy(body)
            .thenApply(resp -> resp.statusCode() >= 200 && resp.statusCode() < 300)
            .exceptionally(ex -> {
                LOGGER.warn("Gagal mengirim Discord via proxy: {}", ex.getMessage());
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