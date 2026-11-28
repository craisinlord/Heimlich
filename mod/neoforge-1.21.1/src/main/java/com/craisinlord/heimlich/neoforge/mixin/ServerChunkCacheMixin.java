package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.core.ChunkRequest;
import com.craisinlord.heimlich.neoforge.Heimlich;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Shadow
    @Final
    ServerLevel level;

    @ModifyReturnValue(method = "getChunkFutureMainThread", at = @At("RETURN"))
    private CompletableFuture<ChunkResult<ChunkAccess>> heimlich$request(CompletableFuture<ChunkResult<ChunkAccess>> future, int x, int z, ChunkStatus status, boolean create) {
        if (create && !future.isDone()) {
            Heimlich.SERVER.requestChunk(new ChunkRequest(level.dimension().location().toString(), x, z, status.toString()));
        }
        return future;
    }
}
