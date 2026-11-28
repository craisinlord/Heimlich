package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.core.ContextKind;
import com.craisinlord.heimlich.neoforge.Heimlich;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")
public abstract class ChunkExecutorMixin {
    @WrapMethod(method = "managedBlock")
    private void heimlich$chunkWait(BooleanSupplier done, Operation<Void> original) {
        if (done.getAsBoolean()) {
            original.call(done);
            return;
        }
        boolean pushed = Heimlich.SERVER.push(ContextKind.CHUNK_WAIT, "chunk");
        boolean entered = Heimlich.WAITS.enter();
        try {
            original.call(done);
        } finally {
            Heimlich.SERVER.pop(pushed);
            Heimlich.WAITS.exit(entered);
        }
    }
}
