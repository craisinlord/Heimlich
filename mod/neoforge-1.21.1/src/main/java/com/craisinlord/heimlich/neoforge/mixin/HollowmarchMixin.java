package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.Structures;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.invoke.MethodHandles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {
        "com.overyourhead.hollowmarch.common.worldgen.structure.SultansBazaarMobEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.StoneSpireMobEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.CursedMansionMobEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.CloudbreakerMobEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.DesertObeliskRabbitEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.JungleObeliskAnimalEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.LighthouseSeaLifeEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.PalmHavenAnimalEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.PiratesFallMobEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.RaidCampRaidersEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.SeaObeliskDolphinEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.TravelerObeliskHorseEvents",
        "com.overyourhead.hollowmarch.common.worldgen.structure.TwinKeepMobEvents"
}, remap = false)
public abstract class HollowmarchMixin {
    @WrapMethod(method = {
            "tryQueueMobsIfSultansBazaarStartChunk",
            "trySpawnStoneSpireMobsFromChunk",
            "trySpawnMobsIfCursedMansionStartChunk",
            "trySpawnMobsIfCloudbreakerStartChunk",
            "trySpawnRabbitsIfObeliskStartChunk",
            "trySpawnAnimalsIfObeliskStartChunk",
            "trySpawnSeaLife",
            "trySpawnAnimalsIfPalmHavenStartChunk",
            "trySpawnMobsIfPiratesFallStartChunk",
            "tryPopulateRaidCampStartChunk",
            "trySpawnDolphinsIfObeliskStartChunk",
            "trySpawnHorsesIfObeliskStartChunk",
            "trySpawnMobsIfTwinKeepStartChunk"
    }, require = 0)
    private static boolean heimlich$wholeStructureLoaded(ServerLevel level, ChunkPos pos, Operation<Boolean> original) {
        if (!Structures.ready(MethodHandles.lookup().lookupClass(), "hollowmarch", level, pos)) {
            return false;
        }
        return original.call(level, pos);
    }
}
