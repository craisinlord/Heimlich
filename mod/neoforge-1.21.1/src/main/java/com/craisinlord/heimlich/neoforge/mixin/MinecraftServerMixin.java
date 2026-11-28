package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.core.ContextKind;
import com.craisinlord.heimlich.neoforge.Heimlich;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Unique
    private boolean heimlich$betweenTicks;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void heimlich$stretch(BooleanSupplier haveTime, CallbackInfo info) {
        Heimlich.SERVER.beginStretch();
    }

    @WrapMethod(method = "waitUntilNextTick")
    private void heimlich$allowIdle(Operation<Void> original) {
        heimlich$betweenTicks = true;
        try {
            original.call();
        } finally {
            heimlich$betweenTicks = false;
        }
    }

    @WrapMethod(method = "waitForTasks")
    private void heimlich$idle(Operation<Void> original) {
        if (!heimlich$betweenTicks) {
            original.call();
            return;
        }
        Heimlich.SERVER.idleBegin();
        try {
            original.call();
        } finally {
            Heimlich.SERVER.idleEnd();
        }
    }

    @WrapMethod(method = "saveEverything")
    private boolean heimlich$save(boolean quiet, boolean flush, boolean force, Operation<Boolean> original) {
        boolean pushed = Heimlich.SERVER.push(ContextKind.SAVE, "world");
        try {
            return original.call(quiet, flush, force);
        } finally {
            Heimlich.SERVER.pop(pushed);
        }
    }
}
