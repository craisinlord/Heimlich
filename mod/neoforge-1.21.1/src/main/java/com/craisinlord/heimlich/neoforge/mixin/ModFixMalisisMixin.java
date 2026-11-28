package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.mostlyharmless.malisisdoorsreborn.block.hatch.RustyHatchBlock", remap = false)
public abstract class ModFixMalisisMixin {
    @WrapOperation(method = "resolveOrigin", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private static BlockState heimlich$originState(BlockGetter getter, BlockPos pos, Operation<BlockState> original) {
        return ModFixes.away(getter, pos) ? Blocks.AIR.defaultBlockState() : original.call(getter, pos);
    }

    @WrapOperation(method = "resolveOrigin", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"), require = 0)
    private static BlockEntity heimlich$originEntity(BlockGetter getter, BlockPos pos, Operation<BlockEntity> original) {
        return ModFixes.away(getter, pos) ? null : original.call(getter, pos);
    }

    @WrapOperation(method = "shapeFor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private BlockState heimlich$shapeState(BlockGetter getter, BlockPos pos, Operation<BlockState> original) {
        return ModFixes.away(getter, pos) ? Blocks.AIR.defaultBlockState() : original.call(getter, pos);
    }

    @WrapOperation(method = "shapeFor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"), require = 0)
    private BlockEntity heimlich$shapeEntity(BlockGetter getter, BlockPos pos, Operation<BlockEntity> original) {
        return ModFixes.away(getter, pos) ? null : original.call(getter, pos);
    }
}
