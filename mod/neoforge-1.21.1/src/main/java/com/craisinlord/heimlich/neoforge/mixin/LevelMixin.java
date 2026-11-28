package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.core.ContextKind;
import com.craisinlord.heimlich.neoforge.Heimlich;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Level.class)
public abstract class LevelMixin {
    @WrapMethod(method = "guardEntityTick")
    private void heimlich$entity(Consumer<Entity> tick, Entity entity, Operation<Void> original) {
        boolean pushed = Heimlich.SERVER.push(ContextKind.ENTITY, entity);
        try {
            original.call(tick, entity);
        } finally {
            Heimlich.SERVER.pop(pushed);
        }
    }
}
