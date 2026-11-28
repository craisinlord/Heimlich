package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.GuardedLevel;
import com.craisinlord.heimlich.neoforge.guard.LevelGuards;
import com.craisinlord.heimlich.neoforge.guard.Structures;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin implements GuardedLevel {
    @Unique
    private LevelGuards heimlich$guards;

    @Override
    public LevelGuards heimlich$guards() {
        if (heimlich$guards == null) {
            heimlich$guards = new LevelGuards((ServerLevel) (Object) this);
        }
        return heimlich$guards;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void heimlich$tickGuards(BooleanSupplier haveTime, CallbackInfo info) {
        heimlich$guards().tick();
        Structures.tick((ServerLevel) (Object) this);
    }
}
