package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.su5ed.mffs.block.ProjectorBlock", remap = false)
public abstract class ModFixMffsMixin {
    @Inject(method = "getLightEmission", at = @At("HEAD"), cancellable = true, require = 0)
    private void heimlich$noChunkLoad(BlockState state, BlockGetter getter, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (ModFixes.away(getter, pos)) {
            cir.setReturnValue(state.getLightEmission());
        }
    }
}
