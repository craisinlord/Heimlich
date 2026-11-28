package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.github.alexmodguy.alexscaves.server.entity.ai.RelicheirusNibblePewensGoal", remap = false)
public abstract class ModFixRelicheirusMixin extends MoveToBlockGoal {
    private ModFixRelicheirusMixin(PathfinderMob mob, double speed, int range) {
        super(mob, speed, range);
    }

    @Inject(method = "getMoveToTarget", at = @At("HEAD"), cancellable = true, require = 0)
    private void heimlich$skipUnloadedTree(CallbackInfoReturnable<BlockPos> cir) {
        if (ModFixes.away(mob.level(), blockPos)) {
            cir.setReturnValue(blockPos);
        }
    }

    @Inject(method = "isValidTarget", at = @At("HEAD"), cancellable = true, require = 0)
    private void heimlich$rejectUnloadedTarget(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (ModFixes.away(level, pos)) {
            cir.setReturnValue(false);
        }
    }
}
