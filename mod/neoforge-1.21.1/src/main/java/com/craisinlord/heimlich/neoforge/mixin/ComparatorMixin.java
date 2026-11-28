package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.GuardedLevel;
import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.craisinlord.heimlich.neoforge.guard.LevelGuards;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class ComparatorMixin {
    @WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean heimlich$firstRead(Level level, BlockPos pos, Operation<Boolean> original, @Local(argsOnly = true) BlockPos source, @Local(argsOnly = true) Block block) {
        return original.call(level, pos) && !heimlich$postpone(level, pos, source, block);
    }

    @WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 1))
    private BlockState heimlich$secondRead(Level level, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true) BlockPos source, @Local(argsOnly = true) Block block) {
        return heimlich$postpone(level, pos, source, block) ? Blocks.AIR.defaultBlockState() : original.call(level, pos);
    }

    @Unique
    private static boolean heimlich$postpone(Level level, BlockPos pos, BlockPos source, Block block) {
        if (!(level instanceof ServerLevel server) || !Guards.on(Guards.Guard.COMPARATORS) || !server.getServer().isSameThread()) {
            return false;
        }
        LevelGuards guards = ((GuardedLevel) server).heimlich$guards();
        if (!guards.pending(pos)) {
            return false;
        }
        if (!guards.postponeComparator(source, block, pos)) {
            return false;
        }
        Guards.countComparator();
        return true;
    }
}
