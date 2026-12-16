# PROX — Dungeon & Economy Studio (Minecraft 1.21.8 Fabric Mod)

Mod **100% client-side** untuk Minecraft Java Edition **1.21.8** (Fabric Loader & Yarn Mappings) yang berfungsi sebagai pendamping in-game untuk **PROX Web Hub**.

## Fitur Utama

### 1. 4 Kings Boss Timer HUD (Bisa Digeser)
- Menampilkan countdown respawn 1 jam (`3.600.000 ms`) untuk 4 Raja Dungeon:
  - **Spider King** (*Arachnid Cavern* / *Earth Spider*)
  - **Skeleton King** (*Forsaken Bone Crypt*)
  - **Piglin King** (*Crimson Bastion*)
  - **Blaze King** (*Infernal Citadel*)
- Indikator warna otomatis: Putih (normal), Amber (`< 5 menit`), dan `SPAWN!` merah saat siap disertai notifikasi suara `BLOCK_NOTE_BLOCK_BELL`.
- **Draggable HUD:** Posisi HUD (`hudX`, `hudY`) dapat digeser langsung menggunakan mouse melalui tombol **Geser Posisi HUD** di menu GUI.

### 2. GUI Studio (`P`)
Tekan tombol **`P`** (dapat diubah di *Controls → Key Binds*) untuk membuka **PROX Dungeon & Economy Studio**:
- **Tab `Boss Timer`:**
  - *Next Spawn Spotlight*, ringkasan status boss & katalog, tombol **Tes Audio Respawn**, **Geser Posisi HUD**, serta kartu 2x2 dengan tombol **`Reset 1h`** per boss.
- **Tab `Kalkulator`:**
  - 4 mode: **Etharia**, **PROX Jual**, **PROX Beli**, dan **BOM Craft**.
  - Klik item langsung dari daftar, ubah **Harga/Each (`V$`)** secara manual sesuai kebutuhan, atur jumlah **Stack (`x64`)** + **Each (`x1`)**, dan catat transaksi ke **Nota (`JUAL (+)` / `BELI (-)`)** untuk melihat total pemasukan, pengeluaran, dan laba bersih.
  - Mode **BOM Craft** menghitung kebutuhan bahan crafting (*Faction Chestplate*, *Red Herb Potion*, *Diamond Shards*, *Hearthleaf Tisane*, *Elixir of Madness*) dalam format `Stack + Each`.
- **Tab `Bursa`:**
  - Menampilkan daftar lengkap **32 item Regulasi PROX** (Harga Beli & Jual) dan **19+ komoditas Etharia Guild Bursa** (`LOW`, `MEDIUM`, `HIGH`).
  - Klik baris item untuk mengedit harga dan tier secara langsung.
- **Tab `Cloud & HUD`:**
  - Pengaturan **Firebase Realtime Database URL**, **Guild Room Code** (default: `DUNGEON-01`), **Toggle HUD**, dan **Geser Posisi HUD**.

### 3. Sinkronisasi Firebase & Auto-Trigger Chat
- Melakukan polling `GET` setiap 10 detik (200 tick) dan `PATCH` ke `<firebaseUrl>/dungeon_rooms/<roomCode>.json` saat timer di-reset.
- **Deteksi Chat Otomatis (`ClientReceiveMessageEvents.GAME`):** otomatis me-reset timer 1 jam saat pesan server mengandung kata `mengalahkan`, `dikalahkan`, `defeated`, atau `slain` bersama nama boss (`Spider`/`Earth Spider`, `Skeleton`, `Piglin`, `Blaze`).

### 4. Client-Only Commands
Semua perintah berjalan murni di sisi client (`ClientCommandManager`):
- `/prox hud` — Menampilkan atau menyembunyikan Boss Timer HUD.
- `/prox reset <spider|skeleton|piglin|blaze>` — Me-reset timer 1 jam boss terkait dan mengirim update ke Firebase.
- `/prox sync` — Menarik data terbaru dari Firebase secara manual.

---

## Fair-Play & Anti-Cheat
- Tidak membaca isi inventory, chest/container, atau entity radar.
- Semua perhitungan ekonomi dan crafting mengandalkan input manual pengguna di dalam GUI.

---

## Cara Pemasangan
1. Pastikan **Fabric Loader** (`>=0.16.0`) dan **Fabric API** untuk Minecraft **1.21.8** sudah terpasang.
2. Salin file `build/libs/prox-hub-1.2.0.jar` ke folder `.minecraft/mods`.
3. Jalankan Minecraft menggunakan profil Fabric `1.21.8`.
4. Tekan **`P`** di dalam game, buka tab **Cloud & HUD**, lalu isi **Firebase URL** dan **Guild Room Code** (opsional jika hanya ingin timer lokal).

---

## Build dari Source
Membutuhkan Java 21+:

```powershell
cd prox-hub
.\gradlew.bat build --no-daemon
```

Output `.jar` akan tersedia di `prox-hub/build/libs/prox-hub-1.2.0.jar`.
