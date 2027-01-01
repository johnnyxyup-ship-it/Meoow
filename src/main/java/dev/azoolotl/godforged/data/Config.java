package dev.azoolotl.godforged.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.azoolotl.godforged.GodForged;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Simple JSON config in config/godforged.json. Reloadable with /godforged reload. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static int maxPiglins = 5;
    public static boolean ascensionBreaksBlocks = true;
    public static boolean cratersBreakBlocks = true;
    public static int blockBreakCapPerAction = 1800;
    public static int blockBreakCapPerTick = 140;
    public static int orbitalBlockCap = 7000;
    public static int vfxRange = 80;
    // --- registry / rituals
    public static int ritualAbandonMinutes = 30;   // a paused ritual collapses (and frees its gem) after this long without a core
    // --- Mirage
    public static int mirageCloneCount = 4;
    public static int mirageCloneSeconds = 15;
    public static double mirageCloneDamage = 6.0;
    public static double mirageEvadeChance = 0.20;
    public static int mirageBreakSeconds = 8;
    // --- Kragon
    public static double kragonArmorDamageShare = 0.12; // share of each armour piece's max durability removed per fang wave
    // --- The Last Shogun
    public static double shogunHealth = 2600;
    public static double shogunDamage = 20;
    public static boolean shogunOathPerPlayer = false;
    // --- The First Forgemaster
    public static boolean bossEnabled = true;
    public static double bossHealth = 1200;
    public static double bossArmor = 15;             // a full iron set: 2 + 6 + 5 + 2 armour points (never rendered)
    public static int bossProtectionLevel = 4;       // Protection IV on every one of the four invisible pieces
    public static double bossDamage = 12;
    public static double bossMoveSpeed = 0.28;
    public static double bossKnockbackResistance = 0.9;
    public static double bossPlayerScaling = 0.5;   // +50 % health and +25 % damage per extra player (max 6 counted)
    public static int bossArenaRadius = 22;
    public static int bossArenaAltitude = 40;       // arena floats this many blocks above the summon position
    public static double bossRewardMinDamageShare = 0.02; // a player must deal 2 % of the boss's health to earn a core
    public static boolean cameraEffects = true;
    public static double damageScale = 1.0;
    public static boolean reissueGemsOnRespawn = true;

    private static final class Raw {
        int maxPiglins = 5;
        boolean ascensionBreaksBlocks = true;
        boolean cratersBreakBlocks = true;
        int blockBreakCapPerAction = 1800;
        int blockBreakCapPerTick = 140;
        int orbitalBlockCap = 7000;
        int vfxRange = 80;
        int ritualAbandonMinutes = 30;
        int mirageCloneCount = 4;
        int mirageCloneSeconds = 15;
        double mirageCloneDamage = 6.0;
        double mirageEvadeChance = 0.20;
        int mirageBreakSeconds = 8;
        double kragonArmorDamageShare = 0.12;
        int configVersion = 0;
        double shogunHealth = 2600;
        double shogunDamage = 20;
        boolean shogunOathPerPlayer = false;
        boolean bossEnabled = true;
        double bossHealth = 1200;
        double bossArmor = 15;
        int bossProtectionLevel = 4;
        double bossDamage = 12;
        double bossMoveSpeed = 0.28;
        double bossKnockbackResistance = 0.9;
        double bossPlayerScaling = 0.5;
        int bossArenaRadius = 22;
        int bossArenaAltitude = 40;
        double bossRewardMinDamageShare = 0.02;
        boolean cameraEffects = true;
        double damageScale = 1.0;
        boolean reissueGemsOnRespawn = true;
    }

    private Config() {}

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("godforged.json");
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    Raw raw = GSON.fromJson(r, Raw.class);
                    if (raw != null) {
                        if (raw.configVersion < 2) { // 1.5: the Shogun was made much stronger; old files still hold the weak defaults
                            raw.shogunHealth = new Raw().shogunHealth;
                            raw.shogunDamage = new Raw().shogunDamage;
                            raw.configVersion = 2;
                            try (Writer w = Files.newBufferedWriter(file)) {
                                GSON.toJson(raw, w);
                            }
                        }
                        apply(raw);
                    }
                }
            } else {
                Raw fresh = new Raw();
                fresh.configVersion = 2;
                try (Writer w = Files.newBufferedWriter(file)) {
                    GSON.toJson(fresh, w);
                }
            }
        } catch (Exception e) {
            GodForged.LOG.error("Failed to load config, using defaults", e);
        }
    }

    private static void apply(Raw r) {
        maxPiglins = Math.max(1, Math.min(12, r.maxPiglins));
        ascensionBreaksBlocks = r.ascensionBreaksBlocks;
        cratersBreakBlocks = r.cratersBreakBlocks;
        blockBreakCapPerAction = Math.max(50, r.blockBreakCapPerAction);
        blockBreakCapPerTick = Math.max(20, r.blockBreakCapPerTick);
        orbitalBlockCap = Math.max(200, r.orbitalBlockCap);
        vfxRange = Math.max(16, Math.min(160, r.vfxRange));
        ritualAbandonMinutes = Math.max(1, Math.min(1440, r.ritualAbandonMinutes));
        mirageCloneCount = Math.max(1, Math.min(8, r.mirageCloneCount));
        mirageCloneSeconds = Math.max(3, Math.min(120, r.mirageCloneSeconds));
        mirageCloneDamage = Math.max(0, Math.min(100, r.mirageCloneDamage));
        mirageEvadeChance = Math.max(0, Math.min(1, r.mirageEvadeChance));
        mirageBreakSeconds = Math.max(2, Math.min(60, r.mirageBreakSeconds));
        kragonArmorDamageShare = Math.max(0, Math.min(1, r.kragonArmorDamageShare));
        shogunHealth = Math.max(50, Math.min(1_000_000, r.shogunHealth));
        shogunDamage = Math.max(1, Math.min(500, r.shogunDamage));
        shogunOathPerPlayer = r.shogunOathPerPlayer;
        bossEnabled = r.bossEnabled;
        bossHealth = Math.max(50, Math.min(1_000_000, r.bossHealth));
        bossArmor = Math.max(0, Math.min(30, r.bossArmor));
        bossProtectionLevel = Math.max(0, Math.min(5, r.bossProtectionLevel));
        bossDamage = Math.max(1, Math.min(500, r.bossDamage));
        bossMoveSpeed = Math.max(0.05, Math.min(1.0, r.bossMoveSpeed));
        bossKnockbackResistance = Math.max(0, Math.min(1, r.bossKnockbackResistance));
        bossPlayerScaling = Math.max(0, Math.min(2, r.bossPlayerScaling));
        bossArenaRadius = Math.max(16, Math.min(40, r.bossArenaRadius));
        bossArenaAltitude = Math.max(12, Math.min(120, r.bossArenaAltitude));
        bossRewardMinDamageShare = Math.max(0, Math.min(1, r.bossRewardMinDamageShare));
        cameraEffects = r.cameraEffects;
        damageScale = Math.max(0.1, Math.min(5.0, r.damageScale));
        reissueGemsOnRespawn = r.reissueGemsOnRespawn;
    }
}
