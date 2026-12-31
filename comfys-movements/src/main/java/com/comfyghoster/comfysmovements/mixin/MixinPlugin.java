package com.comfyghoster.comfysmovements.mixin;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.neoforged.fml.loading.LoadingModList;

// Decide qué mixins se aplican al arrancar. Solo uno depende de otro mod: PunchySwimMixin modifica una clase de Punchy Moves, así que solo
// se aplica si Punchy Moves está instalado (sin él, Mixin avisaba en el log de que no encontraba esa clase). Los demás, siempre
public final class MixinPlugin implements IMixinConfigPlugin {
    private static final String PUNCHY_MIXIN = "com.comfyghoster.comfysmovements.mixin.PunchySwimMixin";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (PUNCHY_MIXIN.equals(mixinClassName)) {
            LoadingModList mods = LoadingModList.get();
            return mods != null && mods.getModFileById("punchy_moves") != null;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
