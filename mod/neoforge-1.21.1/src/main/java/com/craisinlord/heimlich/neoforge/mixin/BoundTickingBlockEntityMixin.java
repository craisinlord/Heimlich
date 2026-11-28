package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.core.ContextKind;
import com.craisinlord.heimlich.neoforge.Heimlich;
import com.craisinlord.heimlich.neoforge.guard.GuardedLevel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;isTicking(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean heimlich$mayTick(LevelChunk chunk, BlockPos pos, Operation<Boolean> original) {
        return original.call(chunk, pos) && (!(chunk.getLevel() instanceof ServerLevel level) || ((GuardedLevel) level).heimlich$guards().mayTick(blockEntity));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/BlockEntityTicker;tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
    private void heimlich$blockEntity(BlockEntityTicker<?> ticker, Level level, BlockPos pos, BlockState state, BlockEntity blockEntity, Operation<Void> original) {
        boolean pushed = Heimlich.SERVER.push(ContextKind.BLOCK_ENTITY, blockEntity);
        try {
            original.call(ticker, level, pos, state, blockEntity);
        } finally {
            Heimlich.SERVER.pop(pushed);
        }
    }
}
