package com.craisinlord.heimlich.neoforge.mixin;

import java.util.List;
import net.neoforged.fml.loading.FMLLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class HeimlichMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();
    private static final Set<String> CONSIDERED = ConcurrentHashMap.newKeySet();
    private final boolean off = Boolean.getBoolean("heimlich.off");

    public static int applied() {
        return APPLIED.size();
    }

    public static int expected() {
        return CONSIDERED.size();
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        CONSIDERED.add(mixinClassName);
        return !off;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        List<String> mixins = new java.util.ArrayList<>();
        if (present("hollowmarch")) {
            mixins.add("HollowmarchMixin");
            mixins.add("HollowmarchObeliskMixin");
        }
        if (present("malisisdoorsreborn")) {
            mixins.add("ModFixMalisisMixin");
        }
        if (present("mffs")) {
            mixins.add("ModFixMffsMixin");
        }
        if (present("createcybernetics")) {
            mixins.add("ModFixCyberneticsMixin");
        }
        if (present("weather2")) {
            mixins.add("ModFixWeather2Mixin");
        }
        if (present("alexscaves")) {
            mixins.add("ModFixRelicheirusMixin");
        }
        if (present("ftblibrary")) {
            mixins.add("FtbSnbtMixin");
        }
        if (!off) {
            mixins.forEach(name -> CONSIDERED.add("com.craisinlord.heimlich.neoforge.mixin." + name));
        }
        return mixins.isEmpty() ? null : mixins;
    }

    private static boolean present(String modId) {
        try {
            return FMLLoader.getLoadingModList().getModFileById(modId) != null;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        APPLIED.add(mixinClassName);
    }
}
