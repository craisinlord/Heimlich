package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.craisinlord.heimlich.neoforge.guard.PreWarm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityPortalMixin {
    @Inject(method = "handlePortal", at = @At("HEAD"))
    private void heimlich$prewarmPortal(CallbackInfo info) {
        if ((Object) this instanceof ServerPlayer player && Guards.on(Guards.Guard.PORTALS)) {
            PreWarm.portal(player);
        }
    }
}
