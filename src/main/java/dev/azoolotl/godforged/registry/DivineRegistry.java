package dev.azoolotl.godforged.registry;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.gem.Gems;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

/**
 * The Divine Registry: the single source of truth for "which gems exist in this world". Only ONE legitimate item
 * of each gem may exist. Every acquisition path (Forgemaster Core, ritual, admin command, attunement/transfer)
 * goes through this class. All mutations are synchronized on the class and written to disk immediately
 * (temp file + atomic rename), so a claim is either fully recorded or not at all, even across a crash.
 *
 * <p>Life cycle of one gem: AVAILABLE -> (RESERVED by a ritual) -> CLAIMED (owner + serial) -> AVAILABLE again when
 * released by an admin or when its item is destroyed. Whenever a slot is freed its old serial is REVOKED, so any
 * copy that resurfaces later (hopper, container, dupe glitch) is recognised as counterfeit and destroyed.
 */
public final class DivineRegistry {
    public enum Status { AVAILABLE, RESERVED, CLAIMED }

    public static final class GemRecord {
        public String gem;
        public String status = Status.AVAILABLE.name();
        public String owner;       // UUID of the current owner, or null
        public String serial;      // serial of the one legitimate item
        public String ritualId;    // set while RESERVED
        public boolean legacy;     // claimed through migration; its existing item still has to be stamped
        public long changedAt;
        public List<String> revoked = new ArrayList<>();
    }

    public static final class RitualRecord {
        public String id;
        public String gem;
        public String dim;
        public String starter;
        public int x, y, z;
        public long elapsed;       // ticks of progress; only counts while the core stands
        public long pausedTicks;   // consecutive ticks without a core (resets when repaired)
        public int lastStage = -1; // last broadcast stage index (0..5)
        public boolean manifested;
        public String itemEntity;  // floating gem entity
        public String serial;      // serial given to the manifested gem
        public long manifestedAt;  // game time of manifestation (for entity-loss detection)
        public long total = 12000; // ritual length in ticks: exactly 10 minutes (an admin test may shorten it)
    }

    public static final class Data {
        public int format = 1;
        public Map<String, GemRecord> gems = new LinkedHashMap<>();
        public RitualRecord ritual;
        public List<String> log = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data = new Data();
    private static Path path;

    private DivineRegistry() {}

    // ------------------------------------------------------------------ persistence

    public static synchronized void load(MinecraftServer server) {
        path = server.getSavePath(WorldSavePath.ROOT).resolve("godforged_registry.json");
        data = new Data();
        try {
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path)) {
                    Data d = GSON.fromJson(r, Data.class);
                    if (d != null) data = d;
                }
            }
        } catch (Exception e) {
            // never silently start over: keep the broken file for recovery and say so loudly
            GodForged.LOG.error("godforged_registry.json is unreadable. It was kept as .corrupt; starting EMPTY (every gem available). Restore it by hand if needed.", e);
            try {
                Files.move(path, path.resolveSibling("godforged_registry.json.corrupt-" + System.currentTimeMillis()));
            } catch (Exception ignored) {
            }
            data = new Data();
        }
        ensureAll();
        save();
    }

    private static void ensureAll() {
        for (String id : Gems.ALL.keySet()) rec(id);
    }

    public static synchronized void save() {
        if (path == null) return;
        try {
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(data, w);
            }
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            GodForged.LOG.error("Could not write godforged_registry.json", e);
        }
    }

    private static GemRecord rec(String gem) {
        return data.gems.computeIfAbsent(gem, g -> {
            GemRecord r = new GemRecord();
            r.gem = g;
            return r;
        });
    }

    private static void log(String s) {
        data.log.add(System.currentTimeMillis() + " " + s);
        while (data.log.size() > 60) data.log.remove(0);
        GodForged.LOG.info("[Registry] {}", s);
    }

    private static String serial() {
        return UUID.randomUUID().toString();
    }

    // ------------------------------------------------------------------ queries

    public static synchronized Status status(String gem) {
        return Status.valueOf(rec(gem).status);
    }

    public static synchronized UUID ownerOf(String gem) {
        String o = rec(gem).owner;
        return o == null ? null : UUID.fromString(o);
    }

    public static synchronized String serialOf(String gem) {
        return rec(gem).serial;
    }

    public static synchronized String ritualIdOf(String gem) {
        return rec(gem).ritualId;
    }

    public static synchronized boolean isLegacyFor(String gem, UUID player) {
        GemRecord r = rec(gem);
        return r.legacy && player.toString().equals(r.owner);
    }

    /** True if {@code serial} is THE legitimate item of {@code gem} right now. */
    public static synchronized boolean isCurrent(String gem, String serial) {
        GemRecord r = rec(gem);
        return serial != null && serial.equals(r.serial) && !Status.AVAILABLE.name().equals(r.status);
    }

    public static synchronized Set<String> ownedBy(UUID player) {
        Set<String> out = new LinkedHashSet<>();
        String id = player.toString();
        for (GemRecord r : data.gems.values()) {
            if (Status.CLAIMED.name().equals(r.status) && id.equals(r.owner)) out.add(r.gem);
        }
        return out;
    }

    // ------------------------------------------------------------------ acquisition (all atomic)

    /** Core selection / admin give: AVAILABLE -> CLAIMED. @return the new serial, or null if the slot is not free. */
    public static synchronized String claimAvailable(String gem, UUID player, String why) {
        GemRecord r = rec(gem);
        if (!Status.AVAILABLE.name().equals(r.status)) return null;
        r.status = Status.CLAIMED.name();
        r.owner = player.toString();
        r.serial = serial();
        r.ritualId = null;
        r.legacy = false;
        r.changedAt = System.currentTimeMillis();
        log(gem + " claimed by " + player + " (" + why + ")");
        save();
        return r.serial;
    }

    /** Legacy worlds: an old owner keeps their gem if the slot is still free. */
    public static synchronized String adoptLegacy(String gem, UUID player) {
        String s = claimAvailable(gem, player, "legacy migration");
        if (s != null) {
            rec(gem).legacy = true;
            save();
        }
        return s;
    }

    public static synchronized void markStamped(String gem) {
        rec(gem).legacy = false;
        save();
    }

    public static synchronized boolean reserve(String gem, String ritualId) {
        GemRecord r = rec(gem);
        if (!Status.AVAILABLE.name().equals(r.status)) return false;
        r.status = Status.RESERVED.name();
        r.ritualId = ritualId;
        r.serial = null;
        r.owner = null;
        r.changedAt = System.currentTimeMillis();
        log(gem + " reserved for ritual " + ritualId);
        save();
        return true;
    }

    public static synchronized void cancelReservation(String gem, String ritualId) {
        GemRecord r = rec(gem);
        if (Status.RESERVED.name().equals(r.status) && Objects.equals(r.ritualId, ritualId)) {
            if (r.serial != null) r.revoked.add(r.serial);
            r.status = Status.AVAILABLE.name();
            r.ritualId = null;
            r.serial = null;
            r.changedAt = System.currentTimeMillis();
            log(gem + " reservation released (ritual " + ritualId + ")");
            save();
        }
    }

    /** The ritual finished: the gem gets its serial (it still belongs to nobody until somebody claims it). */
    public static synchronized String manifest(String gem, String ritualId) {
        GemRecord r = rec(gem);
        if (!Status.RESERVED.name().equals(r.status) || !Objects.equals(r.ritualId, ritualId)) return null;
        if (r.serial == null) r.serial = serial();
        log(gem + " manifested by ritual " + ritualId);
        save();
        return r.serial;
    }

    /** First valid claim of a manifested ritual gem wins; every later attempt gets null. */
    public static synchronized String claimManifested(String gem, String ritualId, UUID player) {
        GemRecord r = rec(gem);
        if (!Status.RESERVED.name().equals(r.status) || !Objects.equals(r.ritualId, ritualId) || r.serial == null) return null;
        r.status = Status.CLAIMED.name();
        r.owner = player.toString();
        r.ritualId = null;
        r.changedAt = System.currentTimeMillis();
        log(gem + " claimed by " + player + " (ritual " + ritualId + ")");
        save();
        return r.serial;
    }

    /** Right-click attunement / item transfer: whoever holds the legitimate item may bind it to themselves. */
    public static synchronized boolean attune(String gem, String serial, UUID player) {
        GemRecord r = rec(gem);
        if (!Status.CLAIMED.name().equals(r.status) || serial == null || !serial.equals(r.serial)) return false;
        if (!player.toString().equals(r.owner)) log(gem + " ownership " + r.owner + " -> " + player);
        r.owner = player.toString();
        r.changedAt = System.currentTimeMillis();
        save();
        return true;
    }

    // ------------------------------------------------------------------ releasing

    /** Admin recovery or loss of the item: back to AVAILABLE, old serial revoked. */
    public static synchronized void release(String gem, String why) {
        GemRecord r = rec(gem);
        if (r.serial != null) r.revoked.add(r.serial);
        while (r.revoked.size() > 200) r.revoked.remove(0);
        r.status = Status.AVAILABLE.name();
        r.owner = null;
        r.serial = null;
        r.ritualId = null;
        r.legacy = false;
        r.changedAt = System.currentTimeMillis();
        log(gem + " released (" + why + ")");
        save();
    }

    public static synchronized void reportDestroyed(String gem, String serial, String why) {
        GemRecord r = rec(gem);
        if (serial != null && serial.equals(r.serial)) release(gem, "item lost: " + why);
    }

    // ------------------------------------------------------------------ ritual record

    public static synchronized RitualRecord ritual() {
        return data.ritual;
    }

    public static synchronized void setRitual(RitualRecord r) {
        data.ritual = r;
        save();
    }

    public static synchronized void clearRitual() {
        data.ritual = null;
        save();
    }

    // ------------------------------------------------------------------ reports

    public static synchronized List<String> describe() {
        List<String> out = new ArrayList<>();
        for (GemRecord r : data.gems.values()) {
            String line = r.gem + ": " + r.status;
            if (r.owner != null) line += " owner=" + r.owner;
            if (r.ritualId != null) line += " ritual=" + r.ritualId;
            out.add(line);
        }
        return out;
    }

    public static synchronized List<String> recentLog(int n) {
        int from = Math.max(0, data.log.size() - n);
        return new ArrayList<>(data.log.subList(from, data.log.size()));
    }

    public static synchronized int revokedCount(String gem) {
        return rec(gem).revoked.size();
    }
}
