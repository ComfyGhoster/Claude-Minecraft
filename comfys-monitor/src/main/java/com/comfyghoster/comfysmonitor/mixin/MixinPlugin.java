package com.comfyghoster.comfysmonitor.mixin;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

// Decide qué parches se usan. Los de Veil y Lodestone (librerías de otros autores) solo si esas librerías están: si no, Mixin escribiría en
// el registro de todo el mundo un aviso "Error loading class" que asusta y no significa nada
public class MixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!mixinClassName.endsWith("VeilPostSpanMixin") && !mixinClassName.endsWith("LodestonePostSpanMixin")) {
            return true;
        }
        try {
            // (la misma pregunta que hace Mixin; ModLauncher no admite pedir la clase "sin transformar")
            return MixinService.getService().getBytecodeProvider().getClassNode(targetClassName.replace('/', '.')) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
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
