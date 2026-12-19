package com.prox.hub.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ProxDataState {
    public static final long RESPAWN_DURATION_MS = 3_600_000L;

    public static final List<BossDefinition> BOSSES = List.of(
        new BossDefinition("spider_king", "Spider King", "Arachnid Cavern"),
        new BossDefinition("skeleton_king", "Skeleton King", "Forsaken Bone Crypt"),
        new BossDefinition("piglin_king", "Piglin King", "Crimson Bastion"),
        new BossDefinition("blaze_king", "Blaze King", "Infernal Citadel")
    );

    private static final ProxDataState INSTANCE = new ProxDataState();

    private final Map<String, BossTimer> bossTimers = new LinkedHashMap<>();
    private final List<MarketItem> proxRegulationItems = new ArrayList<>();
    private final List<MarketItem> ethariaExchangeItems = new ArrayList<>();
    private final List<CraftingRecipe> craftingRecipes = new ArrayList<>();
    private final List<ReceiptRow> receiptRows = new ArrayList<>();
    private final List<BomOrder> bomOrders = new ArrayList<>();

    private volatile String syncStatus = "BELUM LOGIN";
    private volatile long lastSyncAt = 0L;
    private volatile long economyUpdatedAt = 0L;
    private volatile String ethariaDateLabel = "";

    // Status Verifikasi Akun & Anti-Share UUID
    private volatile boolean accountVerified = false;
    private volatile String verifiedMemberName = "";
    private volatile String accountRole = "GUEST";
    private volatile String accountStatusMsg = "Masukkan PIN Discord lalu klik Simpan & Login PIN";

    private ProxDataState() {
        for (BossDefinition boss : BOSSES) {
            bossTimers.put(boss.key(), new BossTimer(boss.key(), boss.displayName(), boss.location()));
        }
        resetProxDefaults();
        resetEthariaDefaults();
        initCraftingRecipes();
    }

    public static ProxDataState get() {
        return INSTANCE;
    }

    public boolean isAccountVerified() {
        return accountVerified;
    }

    public String getVerifiedMemberName() {
        return verifiedMemberName;
    }

    public String getVerifiedAccountName() {
        return verifiedMemberName;
    }

    public String getAccountRole() {
        return accountRole;
    }

    public String getVerifiedRole() {
        return accountRole;
    }

    public String getAccountStatusMsg() {
        return accountStatusMsg;
    }

    public void setAccountAuthState(boolean verified, String memberName, String role, String statusMsg) {
        this.accountVerified = verified;
        this.verifiedMemberName = memberName == null ? "" : memberName;
        this.accountRole = role == null ? "GUEST" : role;
        this.accountStatusMsg = statusMsg == null ? "" : statusMsg;
    }

    public synchronized void resetProxDefaults() {
        proxRegulationItems.clear();
        proxRegulationItems.add(new MarketItem("Faction Helmet", 280.0, 320.0, "Black Forge Armor"));
        proxRegulationItems.add(new MarketItem("Faction Chestplate", 280.0, 320.0, "Black Forge Armor"));
        proxRegulationItems.add(new MarketItem("Faction Leggings", 280.0, 320.0, "Black Forge Armor"));
        proxRegulationItems.add(new MarketItem("Faction Boots", 280.0, 320.0, "Black Forge Armor"));
        proxRegulationItems.add(new MarketItem("Red Herb Potion", 30.0, 40.0, "Potion & Alkimia"));
        proxRegulationItems.add(new MarketItem("Hearthleaf Tisane", 25.0, 35.0, "Potion & Alkimia"));
        proxRegulationItems.add(new MarketItem("Elixir of Madness", 55.0, 75.0, "Potion & Alkimia"));
        proxRegulationItems.add(new MarketItem("Blaze Rod", 2.2, 9.0, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Ender Pearl", 5.0, 7.0, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Bone", 0.7, 1.5, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Gunpowder", 2.2, 3.5, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Spider Eye", 2.2, 3.5, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("String", 2.2, 3.2, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Rotten Flesh", 2.2, 3.0, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Leather", 3.0, 4.5, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Feather", 3.0, 4.2, "Komoditas Dungeon"));
        proxRegulationItems.add(new MarketItem("Diamond", 5.6, 8.0, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Diamond Shards", 2.8, 4.0, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Gold Ingot", 5.0, 7.0, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Iron Ingot", 4.8, 6.5, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Copper Ingot", 2.3, 3.5, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Coal", 1.8, 2.8, "Mineral & Forge"));
        proxRegulationItems.add(new MarketItem("Wood Bark", 3.85, 5.0, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Wooden Box", 11.0, 14.0, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Fern", 2.2, 3.2, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Red Herb", 1.5, 2.5, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Rinsed Hearthleaf", 2.0, 3.2, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Magic Mushrooms", 2.5, 4.0, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Blue Reagen", 6.0, 9.0, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Honey Bottle", 3.0, 4.5, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Mad Honey Bottle", 5.0, 7.5, "Bahan Crafting"));
        proxRegulationItems.add(new MarketItem("Glass Bottle", 1.0, 2.0, "Bahan Crafting"));
    }

    public synchronized void resetEthariaDefaults() {
        ethariaExchangeItems.clear();
        ethariaExchangeItems.add(new MarketItem("Gunpowder", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Spider Eye", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Blaze Rod", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Fern", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("String", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Rotten Flesh", 2.2, 2.2, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Bone", 1.5, 1.5, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Diamond", 5.6, 5.6, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Gold Ingot", 5.0, 5.0, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Wood Bark", 3.85, 3.85, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Wooden Box", 11.0, 11.0, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Packing Daging Sapi", 3.3, 3.3, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Packing Ayam", 3.3, 3.3, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Leather", 3.0, 3.0, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Egg", 3.4, 3.4, "LOW"));
        ethariaExchangeItems.add(new MarketItem("Feather", 3.0, 3.0, "LOW"));

        ethariaExchangeItems.add(new MarketItem("Iron Ingot", 4.8, 4.8, "MEDIUM"));
        ethariaExchangeItems.add(new MarketItem("Copper Ingot", 2.3, 2.3, "MEDIUM"));
        ethariaExchangeItems.add(new MarketItem("Coal", 1.8, 1.8, "MEDIUM"));
    }

    private void initCraftingRecipes() {
        craftingRecipes.add(new CraftingRecipe(
            "Faction Chestplate", 1, 320.0,
            List.of(
                new RecipeIngredient("Diamond", 6), new RecipeIngredient("Copper Ingot", 6),
                new RecipeIngredient("Iron Ingot", 8), new RecipeIngredient("Gold Ingot", 6),
                new RecipeIngredient("Coal", 16), new RecipeIngredient("Wooden Box", 5),
                new RecipeIngredient("Wood Bark", 5), new RecipeIngredient("String", 5),
                new RecipeIngredient("Leather", 6), new RecipeIngredient("Feather", 6),
                new RecipeIngredient("Bone", 6)
            )
        ));
        craftingRecipes.add(new CraftingRecipe(
            "Golden Apple", 4, 75.0,
            List.of(new RecipeIngredient("Apple", 4), new RecipeIngredient("Gold Ingot", 32))
        ));
        craftingRecipes.add(new CraftingRecipe(
            "Red Herb Potion", 2, 80.0,
            List.of(new RecipeIngredient("Red Herb", 12), new RecipeIngredient("Glass Bottle", 2), new RecipeIngredient("Blaze Rod", 4))
        ));
        craftingRecipes.add(new CraftingRecipe(
            "Diamond Shards", 2, 8.0,
            List.of(new RecipeIngredient("Diamond", 1))
        ));
        craftingRecipes.add(new CraftingRecipe(
            "Hearthleaf Tisane", 2, 70.0,
            List.of(
                new RecipeIngredient("Rinsed Hearthleaf", 6), new RecipeIngredient("Blaze Rod", 2),
                new RecipeIngredient("Wood Bark", 6), new RecipeIngredient("Honey Bottle", 4),
                new RecipeIngredient("Glass Bottle", 2)
            )
        ));
        craftingRecipes.add(new CraftingRecipe(
            "Elixir of Madness", 3, 225.0,
            List.of(
                new RecipeIngredient("Magic Mushrooms", 30), new RecipeIngredient("Blue Reagen", 2),
                new RecipeIngredient("Blaze Rod", 6), new RecipeIngredient("Mad Honey Bottle", 4),
                new RecipeIngredient("Diamond Shards", 8), new RecipeIngredient("Glass Bottle", 3)
            )
        ));
    }

    public synchronized BossTimer getBossTimer(String key) {
        return bossTimers.get(key);
    }

    public synchronized List<BossTimer> getAllBossTimers() {
        return new ArrayList<>(bossTimers.values());
    }

    public synchronized BossTimer resetBoss(String key, String actor) {
        return setCustomBossTimer(key, 60, 0, actor);
    }

    public synchronized BossTimer setCustomBossTimer(String key, int minutes, int seconds, String actor) {
        BossTimer timer = bossTimers.get(key);
        if (timer == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        long durationMs = Math.max(0L, (minutes * 60_000L) + (seconds * 1_000L));
        timer.killedAt = now;
        timer.spawnAt = now + durationMs;
        timer.updatedBy = actor;
        timer.wasOnCooldown = durationMs > 0L;
        timer.spawnAlertPlayed = false;
        return timer;
    }

    public synchronized void clearBossTimer(String key) {
        BossTimer timer = bossTimers.get(key);
        if (timer == null) return;
        timer.killedAt = null;
        timer.spawnAt = null;
        timer.wasOnCooldown = false;
        timer.spawnAlertPlayed = false;
    }

    public synchronized void applyRemoteBossState(String key, Long killedAt, Long spawnAt, String updatedBy) {
        BossTimer timer = bossTimers.get(key);
        if (timer == null) return;
        timer.killedAt = killedAt;
        timer.spawnAt = spawnAt;
        timer.updatedBy = updatedBy;
        long now = System.currentTimeMillis();
        if (spawnAt != null && spawnAt > now) {
            timer.wasOnCooldown = true;
            timer.spawnAlertPlayed = false;
        } else {
            timer.wasOnCooldown = false;
        }
    }

    public synchronized void replaceEthariaHighQuotaItems(List<MarketItem> highItems) {
        ethariaExchangeItems.removeIf(item -> "HIGH".equals(item.tier));
        ethariaExchangeItems.addAll(highItems);
    }

    public synchronized List<MarketItem> getProxRegulationItems() {
        return new ArrayList<>(proxRegulationItems);
    }

    public synchronized List<MarketItem> getEthariaExchangeItems() {
        return new ArrayList<>(ethariaExchangeItems);
    }

    public List<CraftingRecipe> getCraftingRecipes() {
        return Collections.unmodifiableList(craftingRecipes);
    }

    public synchronized List<ReceiptRow> getReceiptRows() {
        return new ArrayList<>(receiptRows);
    }

    public synchronized void addReceiptRow(ReceiptRow row) {
        receiptRows.add(row);
    }

    public synchronized void clearReceiptRows() {
        receiptRows.clear();
    }

    public synchronized boolean removeLastReceiptRow() {
        if (receiptRows.isEmpty()) return false;
        receiptRows.remove(receiptRows.size() - 1);
        return true;
    }

    public synchronized double getReceiptNetTotal() {
        double sell = 0.0;
        double buy = 0.0;
        for (ReceiptRow r : receiptRows) {
            if ("JUAL".equals(r.type())) sell += r.subtotal();
            else buy += r.subtotal();
        }
        return sell - buy;
    }

    public synchronized List<BomOrder> getBomOrders() {
        return new ArrayList<>(bomOrders);
    }

    public synchronized void addBomOrder(BomOrder order) {
        bomOrders.add(order);
    }

    public synchronized void clearBomOrders() {
        bomOrders.clear();
    }

    public synchronized int getReadyBossCount(long now) {
        int count = 0;
        for (BossTimer timer : bossTimers.values()) {
            if (timer.isReady(now)) count++;
        }
        return count;
    }

    public synchronized BossTimer getNextSpawnSpotlight(long now) {
        BossTimer best = null;
        long bestRemaining = Long.MAX_VALUE;
        for (BossTimer timer : bossTimers.values()) {
            if (timer.spawnAt == null) continue;
            long rem = timer.getRemainingMs(now);
            if (rem < bestRemaining) {
                bestRemaining = rem;
                best = timer;
            }
        }
        return best != null ? best : bossTimers.get("spider_king");
    }

    public String getSyncStatus() {
        return syncStatus;
    }

    public void setSyncStatus(String syncStatus) {
        this.syncStatus = syncStatus;
    }

    public long getLastSyncAt() {
        return lastSyncAt;
    }

    public void setLastSyncAt(long lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }

    public static String resolveBossKey(String input) {
        if (input == null) return null;
        String lower = input.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("spider")) return "spider_king";
        if (lower.contains("skeleton")) return "skeleton_king";
        if (lower.contains("piglin")) return "piglin_king";
        if (lower.contains("blaze")) return "blaze_king";
        return null;
    }

    public long getEconomyUpdatedAt() {
        return economyUpdatedAt;
    }

    public void markEconomyEdited() {
        economyUpdatedAt = System.currentTimeMillis();
    }

    public synchronized JsonObject buildEconomyJson(String actor) {
        if (economyUpdatedAt <= 0L) economyUpdatedAt = System.currentTimeMillis();
        JsonObject root = new JsonObject();
        root.addProperty("updatedAt", economyUpdatedAt);
        root.addProperty("updatedBy", actor);
        root.addProperty("ethariaDateLabel", ethariaDateLabel);

        JsonArray prox = new JsonArray();
        for (MarketItem item : proxRegulationItems) {
            JsonObject o = new JsonObject();
            o.addProperty("id", "px_" + slug(item.name));
            o.addProperty("category", item.tier);
            o.addProperty("name", item.name);
            o.addProperty("buyPrice", item.buyPrice);
            o.addProperty("sellPrice", item.sellPrice);
            prox.add(o);
        }
        root.add("proxItems", prox);

        JsonArray etharia = new JsonArray();
        for (MarketItem item : ethariaExchangeItems) {
            JsonObject o = new JsonObject();
            o.addProperty("id", slug(item.name));
            o.addProperty("name", item.name);
            o.addProperty("tier", item.tier);
            o.addProperty("price", item.sellPrice);
            etharia.add(o);
        }
        root.add("ethariaItems", etharia);

        JsonArray recipesArr = new JsonArray();
        for (CraftingRecipe r : craftingRecipes) {
            JsonObject o = new JsonObject();
            o.addProperty("id", slug(r.outputName()));
            o.addProperty("name", r.outputCount() + "x " + r.outputName());
            o.addProperty("outputPerCraft", r.outputCount());
            o.addProperty("sellPriceEach", r.sellPriceEach());
            JsonArray ings = new JsonArray();
            for (RecipeIngredient ing : r.ingredients()) {
                JsonObject io = new JsonObject();
                io.addProperty("name", ing.name());
                io.addProperty("qty", ing.quantity());
                ings.add(io);
            }
            o.add("ingredients", ings);
            recipesArr.add(o);
        }
        root.add("recipes", recipesArr);

        JsonArray ordersArr = new JsonArray();
        for (ReceiptRow row : receiptRows) {
            JsonObject o = new JsonObject();
            o.addProperty("type", row.type());
            o.addProperty("itemName", row.itemName());
            o.addProperty("sourceLabel", row.sourceLabel());
            o.addProperty("stack", row.stack());
            o.addProperty("each", row.each());
            o.addProperty("totalPcs", row.totalPcs());
            o.addProperty("unitPrice", row.unitPrice());
            o.addProperty("subtotal", row.subtotal());
            ordersArr.add(o);
        }
        root.add("orders", ordersArr);
        root.add("receiptRows", ordersArr);

        JsonArray bomArr = new JsonArray();
        for (BomOrder bom : bomOrders) {
            JsonObject o = new JsonObject();
            o.addProperty("recipeId", slug(bom.recipeName()));
            o.addProperty("recipeName", bom.recipeName());
            o.addProperty("batches", bom.batches());
            o.addProperty("totalOutput", bom.totalOutput());
            o.addProperty("estimatedSell", bom.estimatedSell());
            bomArr.add(o);
        }
        root.add("bomOrders", bomArr);

        return root;
    }

    public synchronized void applyRemoteEconomy(JsonObject root, long remoteUpdatedAt) {
        String label = str(root, "ethariaDateLabel");
        if (!label.isEmpty()) ethariaDateLabel = label;

        if (root.has("proxItems") && root.get("proxItems").isJsonArray()) {
            proxRegulationItems.clear();
            for (JsonElement el : root.getAsJsonArray("proxItems")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String category = str(o, "category");
                proxRegulationItems.add(new MarketItem(
                    str(o, "name"), num(o, "buyPrice"), num(o, "sellPrice"),
                    category.isEmpty() ? "Lainnya" : category));
            }
        }

        if (root.has("ethariaItems") && root.get("ethariaItems").isJsonArray()) {
            ethariaExchangeItems.clear();
            for (JsonElement el : root.getAsJsonArray("ethariaItems")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                double price = num(o, "price");
                String tier = str(o, "tier");
                ethariaExchangeItems.add(new MarketItem(
                    str(o, "name"), price, price, tier.isEmpty() ? "LOW" : tier));
            }
        }

        if (root.has("recipes") && root.get("recipes").isJsonArray()) {
            craftingRecipes.clear();
            for (JsonElement el : root.getAsJsonArray("recipes")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String outName = str(o, "name").replaceFirst("^\\d+x\\s+", "");
                int perCraft = Math.max(1, (int) num(o, "outputPerCraft"));
                List<RecipeIngredient> ings = new ArrayList<>();
                if (o.has("ingredients") && o.get("ingredients").isJsonArray()) {
                    for (JsonElement ie : o.getAsJsonArray("ingredients")) {
                        if (!ie.isJsonObject()) continue;
                        JsonObject io = ie.getAsJsonObject();
                        ings.add(new RecipeIngredient(str(io, "name"), (int) num(io, "qty")));
                    }
                }
                craftingRecipes.add(new CraftingRecipe(outName, perCraft, num(o, "sellPriceEach"), List.copyOf(ings)));
            }
        }

        JsonArray orderSource = root.has("orders") && root.get("orders").isJsonArray()
            ? root.getAsJsonArray("orders")
            : (root.has("receiptRows") && root.get("receiptRows").isJsonArray() ? root.getAsJsonArray("receiptRows") : null);
        if (orderSource != null) {
            receiptRows.clear();
            for (JsonElement el : orderSource) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                receiptRows.add(new ReceiptRow(
                    str(o, "type"), str(o, "itemName"), str(o, "sourceLabel"),
                    (int) num(o, "stack"), (int) num(o, "each"),
                    (long) num(o, "totalPcs"), num(o, "unitPrice"), num(o, "subtotal")
                ));
            }
        }

        if (root.has("bomOrders") && root.get("bomOrders").isJsonArray()) {
            bomOrders.clear();
            for (JsonElement el : root.getAsJsonArray("bomOrders")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                bomOrders.add(new BomOrder(
                    str(o, "recipeName"), (int) num(o, "batches"),
                    (int) num(o, "totalOutput"), num(o, "estimatedSell")
                ));
            }
        }
        economyUpdatedAt = remoteUpdatedAt;
    }

    private static String slug(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    private static String str(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) return "";
        return o.get(key).getAsString();
    }

    private static double num(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber()) return 0.0;
        return o.get(key).getAsDouble();
    }

    public record BossDefinition(String key, String displayName, String location) {}

    public static final class MarketItem {
        public String name;
        public double buyPrice;
        public double sellPrice;
        public String tier;

        public MarketItem(String name, double buyPrice, double sellPrice, String tier) {
            this.name = name;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
            this.tier = tier;
        }

        public MarketItem(String name, String tier, double buyPrice, double sellPrice) {
            this(name, buyPrice, sellPrice, tier);
        }

        public String name() { return name; }
        public double priceEach() { return sellPrice; }
        public String tier() { return tier; }
    }

    public record RecipeIngredient(String name, int quantity) {}
    public record CraftingRecipe(String outputName, int outputCount, double sellPriceEach, List<RecipeIngredient> ingredients) {}
    public record ReceiptRow(String type, String itemName, String sourceLabel, int stack, int each, long totalPcs, double unitPrice, double subtotal) {}
    public record BomOrder(String recipeName, int batches, int totalOutput, double estimatedSell) {}

    public static final class BossTimer {
        public final String key;
        public final String displayName;
        public final String location;
        public Long killedAt;
        public Long spawnAt;
        public String updatedBy;
        public boolean wasOnCooldown;
        public boolean spawnAlertPlayed;

        public BossTimer(String key, String displayName, String location) {
            this.key = key;
            this.displayName = displayName;
            this.location = location;
        }

        public long getRemainingMs(long now) {
            if (spawnAt == null) return 0L;
            return Math.max(0L, spawnAt - now);
        }

        public boolean isReady(long now) {
            return spawnAt != null && now >= spawnAt;
        }
    }
}