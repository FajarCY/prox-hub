package com.prox.hub.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ProxConfigManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("prox-hub");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("prox-hub.json");

    public static final long PIN_SESSION_DURATION_MS = 24L * 60L * 60L * 1000L; // 24 jam

    private static ProxConfig current = new ProxConfig();

    private ProxConfigManager() {
    }

    public static ProxConfig get() {
        return current;
    }

    public static boolean isPinSessionValid() {
        return current.pinVerifiedUntil > System.currentTimeMillis();
    }

    public static void grantPinSession24Hours() {
        current.pinVerifiedUntil = System.currentTimeMillis() + PIN_SESSION_DURATION_MS;
        save();
    }

    public static void clearPinSession() {
        current.pinVerifiedUntil = 0L;
        current.verifiedRole = "GUEST";
        current.memberPin = "";
        save();
    }

    public static String getRemainingSessionText() {
        long rem = current.pinVerifiedUntil - System.currentTimeMillis();
        if (rem <= 0L) return "Expired (Wajib Login PIN)";
        long totalMin = rem / 60_000L;
        long hours = totalMin / 60L;
        long mins = totalMin % 60L;
        return hours + "j " + mins + "m tersisa";
    }

    public static void load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                ProxConfig loaded = GSON.fromJson(json, ProxConfig.class);
                if (loaded != null) {
                    if (loaded.firebaseUrl == null) loaded.firebaseUrl = "";
                    if (loaded.discordWebhookUrl == null) loaded.discordWebhookUrl = "";
                    if (loaded.memberUsername == null) loaded.memberUsername = "";
                    if (loaded.roomCode == null || loaded.roomCode.isBlank()) loaded.roomCode = "PROX-MAIN";
                    loaded.autoConnectFirebase = true; // Paksa koneksi cloud selalu aktif
                    loaded.memberPin = ""; // Jangan pernah load PIN mentah dari disk

                    if (loaded.verifiedRole == null || loaded.verifiedRole.isBlank()) loaded.verifiedRole = "GUEST";
                    if (loaded.pinVerifiedUntil < System.currentTimeMillis()) {
                        loaded.pinVerifiedUntil = 0L;
                        loaded.verifiedRole = "GUEST";
                    }
                    if (loaded.hudScale < 0.6f || loaded.hudScale > 2.0f) {
                        loaded.hudScale = 1.0f;
                    }
                    if (loaded.guiScale < 0.6f || loaded.guiScale > 1.6f) {
                        loaded.guiScale = 1.0f;
                    }
                    current = loaded;
                    save();
                }
            } else {
                save();
            }
        } catch (Exception e) {
            LOGGER.warn("Gagal memuat config prox-hub.json, memakai default: {}", e.getMessage());
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            current.autoConnectFirebase = true;
            String tempPin = current.memberPin;
            current.memberPin = ""; // Pastikan PIN tidak ditulis ke file prox-hub.json
            Files.writeString(CONFIG_PATH, GSON.toJson(current), StandardCharsets.UTF_8);
            current.memberPin = tempPin;
        } catch (IOException e) {
            LOGGER.error("Gagal menyimpan config prox-hub.json: {}", e.getMessage());
        }
    }

    public static class ProxConfig {
        // Koneksi cloud selalu aktif otomatis
        public String firebaseUrl = "";
        public String roomCode = "PROX-MAIN";
        public boolean autoConnectFirebase = true;

        // Kredensial Akun Member (dikunci ke UUID Minecraft saat login)
        public String memberUsername = "";
        public transient String memberPin = "";

        // Sesi Lock Screen PIN (berlaku 24 jam sejak verifikasi terakhir)
        public long pinVerifiedUntil = 0L;
        public String verifiedRole = "GUEST";

        // Tampilan & Skala HUD
        public boolean showHud = true;
        public int hudX = 8;
        public int hudY = 8;
        public float hudScale = 1.0f;

        // Tampilan & Skala GUI PROX HUB
        public int panelX = -1;
        public int panelY = -1;
        public float guiScale = 1.0f;
        public boolean transparentUi = false;
        public boolean transparentHud = false;
        public boolean hideSensitiveFields = true;
        public String discordWebhookUrl = "";
    }
}