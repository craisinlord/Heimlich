package com.craisinlord.heimlich.neoforge.guard;

import com.craisinlord.heimlich.neoforge.guard.Guards.Guard;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class Structures {
    private static final int MAX_DEFER_TICKS = 1200;
    private static final int RELEASE_TICKS = 400;
    private static final int TICKET_TICKS = 600;
    private static final int MAX_REQUESTS = 512;
    private static final int MAX_DEFERRED = 256;
    private static final int MAX_BOX_CHUNKS = 1024;
    private static final int MAX_PARKED = 1024;
    private static final int MAX_FIRST = 4096;
    private static final int PARKED_CHECK_TICKS = 20;
    private static final int PRUNE_TICKS = 200;
    private static final Map<String, Spec> SPECS = Map.ofEntries(
            spec("SultansBazaarMobEvents", "sultans_bazaar", false),
            spec("StoneSpireMobEvents", "stone_spire", false),
            spec("CursedMansionMobEvents", "cursed_mansion", true),
            spec("CloudbreakerMobEvents", "cloudbreaker", true),
            spec("DesertObeliskRabbitEvents", "desert_obelisk", true),
            spec("JungleObeliskAnimalEvents", "jungle_obelisk", true),
            spec("LighthouseSeaLifeEvents", "lighthouse", true),
            spec("PalmHavenAnimalEvents", "palm_haven", true),
            spec("PiratesFallMobEvents", "pirates_fall", true),
            spec("RaidCampRaidersEvents", "raid_camp", true),
            spec("SeaObeliskDolphinEvents", "sea_obelisk", true),
            spec("TravelerObeliskHorseEvents", "traveler_obelisk", true),
            spec("TwinKeepMobEvents", "twin_keep", true));
    private static final TicketType<ChunkPos> TICKET = TicketType.create("heimlich_structure", Comparator.comparingLong(ChunkPos::toLong), TICKET_TICKS);
    private static final Map<Class<?>, Owner> OWNERS = new HashMap<>();
    private static final LinkedHashMap<Key, Deferred> DEFERRED = new LinkedHashMap<>();
    private static final List<Deferred> EVICTED = new ArrayList<>();
    private static final LinkedHashMap<Key, Deferred> PARKED = new LinkedHashMap<>();
    private static final Map<Key, Long> RELEASED = new HashMap<>();
    private static final LinkedHashMap<Key, Long> FIRST = new LinkedHashMap<>();
    private static final Map<ServerLevel, Long2LongOpenHashMap> ASKED = new HashMap<>();
    private static long postponed;

    private Structures() {
    }

    public static boolean ready(Class<?> owner, String namespace, ServerLevel level, ChunkPos pos) {
        if (!Guards.on(Guard.HOLLOWMARCH_STRUCTURES) || !level.getServer().isSameThread()) {
            return true;
        }
        long now = level.getGameTime();
        Key key = new Key(owner, level, pos.toLong());
        Long releasedUntil = RELEASED.get(key);
        if (releasedUntil != null && releasedUntil > now) {
            settle(key);
            return true;
        }
        ServerChunkCache chunks = level.getChunkSource();
        LevelChunk chunk = chunks.getChunkNow(pos.x, pos.z);
        Spec spec = SPECS.get(owner.getSimpleName());
        if (chunk != null && spec != null) {
            Structure structure = structure(level, namespace, spec);
            if (structure != null && chunk.getStartForStructure(structure) == null) {
                if (spec.startChunkOnly) {
                    return false;
                }
                if (chunk.getReferencesForStructure(structure).isEmpty()) {
                    settle(key);
                    return true;
                }
            }
        }
        List<BoundingBox> boxes = new ArrayList<>();
        boolean known = chunk != null && boxes(level, chunks, chunk, namespace, spec, boxes, now);
        if (known && missing(level, chunks, boxes, now, false) == 0) {
            settle(key);
            return true;
        }
        if (known) {
            missing(level, chunks, boxes, now, true);
        }
        Long first = FIRST.get(key);
        if (first == null) {
            first = now;
            FIRST.put(key, first);
            if (FIRST.size() > MAX_FIRST) {
                Iterator<Key> oldest = FIRST.keySet().iterator();
                oldest.next();
                oldest.remove();
            }
        }
        defer(key, namespace, spec, pos, boxes, first);
        postponed++;
        return false;
    }

    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (!RELEASED.isEmpty() && now % PRUNE_TICKS == 0) {
            RELEASED.values().removeIf(until -> until <= now);
        }
        if (DEFERRED.isEmpty() && EVICTED.isEmpty() && PARKED.isEmpty()) {
            return;
        }
        if (!Guards.on(Guard.HOLLOWMARCH_STRUCTURES)) {
            handBack(level);
            return;
        }
        ServerChunkCache chunks = level.getChunkSource();
        Iterator<Deferred> evicted = EVICTED.iterator();
        while (evicted.hasNext()) {
            Deferred entry = evicted.next();
            if (entry.key.level == level) {
                evicted.remove();
                if (chunks.getChunkNow(entry.pos.x, entry.pos.z) != null) {
                    requeue(entry);
                } else {
                    park(entry);
                }
            }
        }
        if (!PARKED.isEmpty() && now % PARKED_CHECK_TICKS == 0) {
            Iterator<Deferred> parked = PARKED.values().iterator();
            while (parked.hasNext()) {
                Deferred entry = parked.next();
                if (entry.key.level == level && chunks.getChunkNow(entry.pos.x, entry.pos.z) != null) {
                    parked.remove();
                    requeue(entry);
                }
            }
        }
        Iterator<Deferred> entries = DEFERRED.values().iterator();
        while (entries.hasNext()) {
            Deferred entry = entries.next();
            if (entry.key.level != level) {
                continue;
            }
            if (!chunks.hasChunk(entry.pos.x, entry.pos.z)) {
                entries.remove();
                park(entry);
                continue;
            }
            boolean loaded = loaded(level, chunks, entry, now);
            boolean expired = now - entry.since >= MAX_DEFER_TICKS;
            if (!loaded && !expired) {
                if (now % 100 == 0 && !entry.boxes.isEmpty()) {
                    missing(level, chunks, entry.boxes, now, true);
                }
                continue;
            }
            if (expired && !loaded) {
                RELEASED.put(entry.key, now + RELEASE_TICKS);
                FIRST.remove(entry.key);
            }
            entries.remove();
            requeue(entry);
        }
    }

    public static long postponed() {
        return postponed;
    }

    public static void reset() {
        postponed = 0;
    }

    public static void forget() {
        DEFERRED.clear();
        EVICTED.clear();
        PARKED.clear();
        ASKED.clear();
        RELEASED.clear();
        FIRST.clear();
        postponed = 0;
    }

    private static void handBack(ServerLevel level) {
        List<Deferred> all = new ArrayList<>(DEFERRED.values());
        all.addAll(EVICTED);
        all.addAll(PARKED.values());
        for (Deferred entry : all) {
            if (entry.key.level == level) {
                DEFERRED.remove(entry.key);
                PARKED.remove(entry.key);
                FIRST.remove(entry.key);
                requeue(entry);
            }
        }
        EVICTED.removeIf(entry -> entry.key.level == level);
    }

    private static boolean loaded(ServerLevel level, ServerChunkCache chunks, Deferred entry, long now) {
        LevelChunk chunk = chunks.getChunkNow(entry.pos.x, entry.pos.z);
        if (chunk == null) {
            return false;
        }
        if (entry.boxes.isEmpty()) {
            List<BoundingBox> boxes = new ArrayList<>();
            if (!boxes(level, chunks, chunk, entry.namespace, entry.spec, boxes, now)) {
                return false;
            }
            entry.boxes = boxes;
            if (boxes.isEmpty()) {
                return true;
            }
        }
        return missing(level, chunks, entry.boxes, now, false) == 0;
    }

    private static void settle(Key key) {
        DEFERRED.remove(key);
        PARKED.remove(key);
        FIRST.remove(key);
        if (!EVICTED.isEmpty()) {
            EVICTED.removeIf(entry -> entry.key.equals(key));
        }
    }

    private static Structure structure(ServerLevel level, String namespace, Spec spec) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .get(ResourceLocation.fromNamespaceAndPath(namespace, spec.path));
    }

    private static boolean boxes(ServerLevel level, ServerChunkCache chunks, LevelChunk chunk, String namespace, Spec spec,
            List<BoundingBox> boxes, long now) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            ResourceLocation id = registry.getKey(entry.getKey());
            if (id == null || !id.getNamespace().equals(namespace)) {
                continue;
            }
            if (spec != null && !id.getPath().equals(spec.path)) {
                continue;
            }
            LongIterator starts = entry.getValue().iterator();
            while (starts.hasNext()) {
                long key = starts.nextLong();
                ChunkHolder holder = chunks.chunkMap.getVisibleChunkIfPresent(key);
                ChunkAccess startChunk = holder == null ? null : holder.getChunkIfPresent(ChunkStatus.STRUCTURE_STARTS);
                if (startChunk == null) {
                    ask(level, key, now);
                    return false;
                }
                StructureStart start = startChunk.getStartForStructure(entry.getKey());
                if (start != null && start.isValid()) {
                    boxes.add(start.getBoundingBox());
                }
            }
        }
        return true;
    }

    private static int missing(ServerLevel level, ServerChunkCache chunks, List<BoundingBox> boxes, long now, boolean ask) {
        int missing = 0;
        int seen = 0;
        for (BoundingBox box : boxes) {
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                    if (++seen > MAX_BOX_CHUNKS) {
                        return missing;
                    }
                    if (chunks.getChunkNow(x, z) == null) {
                        missing++;
                        if (ask) {
                            ask(level, ChunkPos.asLong(x, z), now);
                        } else {
                            return missing;
                        }
                    }
                }
            }
        }
        return missing;
    }

    private static void ask(ServerLevel level, long key, long now) {
        Long2LongOpenHashMap asked = ASKED.computeIfAbsent(level, ignored -> new Long2LongOpenHashMap());
        if (asked.get(key) > now) {
            return;
        }
        if (asked.size() >= MAX_REQUESTS) {
            asked.values().removeIf(until -> until <= now);
            if (asked.size() >= MAX_REQUESTS) {
                return;
            }
        }
        asked.put(key, now + TICKET_TICKS - 100);
        ChunkPos pos = new ChunkPos(key);
        level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
    }

    private static void defer(Key key, String namespace, Spec spec, ChunkPos pos, List<BoundingBox> boxes, long since) {
        Deferred existing = DEFERRED.get(key);
        if (existing != null) {
            if (!boxes.isEmpty()) {
                existing.boxes = boxes;
            }
            return;
        }
        PARKED.remove(key);
        if (DEFERRED.size() >= MAX_DEFERRED) {
            Iterator<Deferred> oldest = DEFERRED.values().iterator();
            EVICTED.add(oldest.next());
            oldest.remove();
        }
        DEFERRED.put(key, new Deferred(key, namespace, spec, pos, boxes, since));
    }

    private static void park(Deferred entry) {
        FIRST.remove(entry.key);
        entry.boxes = new ArrayList<>();
        if (PARKED.containsKey(entry.key)) {
            return;
        }
        if (PARKED.size() >= MAX_PARKED) {
            Iterator<Key> oldest = PARKED.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        PARKED.put(entry.key, entry);
    }

    private static Map.Entry<String, Spec> spec(String owner, String path, boolean startChunkOnly) {
        return Map.entry(owner, new Spec(path, startChunkOnly));
    }

    private record Spec(String path, boolean startChunkOnly) {
    }

    private record Key(Class<?> owner, ServerLevel level, long pos) {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void requeue(Deferred entry) {
        Owner owner = OWNERS.computeIfAbsent(entry.key.owner, Structures::owner);
        if (owner.pending == null) {
            return;
        }
        try {
            Map byLevel = (Map) owner.pending.get(null);
            Object queue = byLevel.computeIfAbsent(entry.key.level.dimension(), ignored -> new Long2IntOpenHashMap());
            if (queue instanceof Long2IntOpenHashMap chunksToCheck) {
                chunksToCheck.put(entry.pos.toLong(), owner.ticks);
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            owner.pending = null;
        }
    }

    private static Owner owner(Class<?> type) {
        Field pending = null;
        int ticks = 80;
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            String name = field.getName();
            if ((name.equals("PENDING") || name.equals("PENDING_CHUNKS")) && Map.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                pending = field;
            } else if (name.equals("MAX_CHECK_TICKS") && field.getType() == int.class) {
                try {
                    field.setAccessible(true);
                    ticks = field.getInt(null);
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }
        return new Owner(pending, ticks);
    }

    private static final class Owner {
        private Field pending;
        private final int ticks;

        private Owner(Field pending, int ticks) {
            this.pending = pending;
            this.ticks = ticks;
        }
    }

    private static final class Deferred {
        private final Key key;
        private final String namespace;
        private final Spec spec;
        private final ChunkPos pos;
        private List<BoundingBox> boxes;
        private final long since;

        private Deferred(Key key, String namespace, Spec spec, ChunkPos pos, List<BoundingBox> boxes, long since) {
            this.key = key;
            this.namespace = namespace;
            this.spec = spec;
            this.pos = pos;
            this.boxes = boxes;
            this.since = since;
        }
    }
}
