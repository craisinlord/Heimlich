package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.perigrine3.createcybernetics.event.MansionSmasherChunkLoadHandler", remap = false)
public abstract class ModFixCyberneticsMixin {
    @Inject(method = "findMansionStartInChunk", at = @At("HEAD"), cancellable = true, require = 0)
    private static void heimlich$skipChunksWithoutMansion(ServerLevel level, ChunkPos pos, CallbackInfoReturnable<StructureStart> cir) {
        if (!ModFixes.on()) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        Structure mansion = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(BuiltinStructures.WOODLAND_MANSION);
        if (chunk == null || mansion == null || chunk.getReferencesForStructure(mansion).isEmpty()) {
            ModFixes.count();
            cir.setReturnValue(null);
        }
    }
}
