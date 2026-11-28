package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "weather2.weathersystem.storm.StormObject", remap = false)
public abstract class ModFixWeather2Mixin {
    @WrapOperation(method = {"initFirstTime", "tickProgression"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"), require = 0)
    private Holder<Biome> heimlich$generatedBiome(Level level, BlockPos pos, Operation<Holder<Biome>> original) {
        if (level instanceof ServerLevel server && ModFixes.away((LevelReader) level, pos)) {
            ServerChunkCache chunks = server.getChunkSource();
            return chunks.getGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()), chunks.randomState().sampler());
        }
        return original.call(level, pos);
    }
}
