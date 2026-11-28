package com.craisinlord.heimlich.neoforge.mixin;

import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.craisinlord.heimlich.neoforge.guard.SameFiles;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftblibrary.snbt.SNBT", remap = false)
public abstract class FtbSnbtMixin {
    @Shadow(remap = false)
    public static List<String> writeLines(CompoundTag nbt) {
        throw new AssertionError();
    }

    @WrapMethod(method = "write(Ljava/nio/file/Path;Lnet/minecraft/nbt/CompoundTag;)Z", remap = false)
    private static boolean heimlich$sameFile(Path path, CompoundTag nbt, Operation<Boolean> original) {
        if (Guards.on(Guards.Guard.FTB_QUESTS) && SameFiles.unchanged(path, writeLines(nbt))) {
            return true;
        }
        return original.call(path, nbt);
    }
}
