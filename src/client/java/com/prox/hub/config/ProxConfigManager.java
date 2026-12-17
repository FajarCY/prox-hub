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

    public static final String DEFAULT_WEBHOOK_URL =
        "https://discord.com/api/webhooks/1582803200623251588/gFdvuJys9akpFdC5P3dw8dN7QbEeA1f8wSFRTCgELPvX8QkmkzX20PbXOpwpHwJQjvk9";

    private static ProxConfig current = new ProxConfig();

    private ProxConfigManager() {
    }

    public static ProxConfig get() {
        return current;
    }

    public static void load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                ProxConfig loaded = GSON.fromJson(json, ProxConfig.class);
                if (loaded != null) {
                    if (loaded.discordWebhookUrl == null || loaded.discordWebhookUrl.isBlank()) {
                        loaded.discordWebhookUrl = DEFAULT_WEBHOOK_URL;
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
            Files.writeString(CONFIG_PATH, GSON.toJson(current), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Gagal menyimpan config prox-hub.json: {}", e.getMessage());
        }
    }

    public static class ProxConfig {
        // Aman by default: kosong & tidak langsung tersambung ke Firebase
        public String firebaseUrl = "";
        public String roomCode = "PROX-MAIN";
        public boolean autoConnectFirebase = false;

        // Kredensial Akun Member (dikunci ke UUID Minecraft saat login)
        public String memberUsername = "";
        public String memberPin = "";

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
        public String discordWebhookUrl = DEFAULT_WEBHOOK_URL;
    }
}