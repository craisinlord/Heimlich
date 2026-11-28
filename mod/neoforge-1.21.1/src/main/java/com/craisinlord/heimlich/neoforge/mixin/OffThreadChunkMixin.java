package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.OffThread;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
public abstract class OffThreadChunkMixin {
    @Shadow
    @Final
    Thread mainThread;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("HEAD"), cancellable = true)
    private void heimlich$offThread(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<ChunkAccess> info) {
        if (!load || Thread.currentThread() == mainThread || !OffThread.applies()) {
            return;
        }
        ChunkAccess chunk = OffThread.get((ServerChunkCache) (Object) this, x, z, status);
        if (chunk != null) {
            info.setReturnValue(chunk);
        }
    }

    @WrapMethod(method = "lambda$getChunk$0")
    private ChunkAccess heimlich$posted(int x, int z, ChunkStatus status, boolean load, Operation<ChunkAccess> original) {
        long start = System.nanoTime();
        try {
            return original.call(x, z, status, load);
        } finally {
            OffThread.postedRan(System.nanoTime() - start);
        }
    }
}
