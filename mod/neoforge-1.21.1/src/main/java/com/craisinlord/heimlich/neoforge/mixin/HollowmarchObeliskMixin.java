package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
        "com.overyourhead.hollowmarch.common.block.obelisk.SeaObeliskBlock$SeaObeliskLogic",
        "com.overyourhead.hollowmarch.common.block.obelisk.LevitationObeliskBlock$LevitationLogic",
        "com.overyourhead.hollowmarch.common.block.obelisk.TravelerObeliskBlock$TravelerObeliskLogic"
}, remap = false)
public abstract class HollowmarchObeliskMixin {
    @WrapOperation(method = "isPlayerInRadius", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private static BlockState heimlich$loadedOnly(Level level, BlockPos pos, Operation<BlockState> original) {
        if (ModFixes.away((LevelReader) level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return original.call(level, pos);
    }
}
