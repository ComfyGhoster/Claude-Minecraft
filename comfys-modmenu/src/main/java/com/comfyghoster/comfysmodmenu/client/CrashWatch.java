package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

// VIGILAR EL PRIMER ARRANQUE CON MODS CAMBIADOS. Si la última vez se instalaron o actualizaron mods (hay un changes.txt), abre CrashNotice, que
// espera a que el juego se cierre y avisa si fue por un fallo. Cuando una partida ha ido bien, se olvida y no se abre nada más.
// Es un "plugin de mixins" sin ningún mixin: solo sirve para empezar muy pronto, antes de que carguen Minecraft y los demás mods, porque un mod
// que no va suele fallar justo ahí. Por eso aquí no se puede usar nada de Minecraft
public final class CrashWatch implements IMixinConfigPlugin {
    // Hasta dónde llegó la partida (archivos vacíos; los pone SessionMarks)
    static final List<String> MARKS = List.of("session-menu", "session-played", "session-clean");

    @Override
    public void onLoad(String mixinPackage) {
        try {
            Path folder = Helpers.folder();
            for (String mark : MARKS) {
                Files.deleteIfExists(folder.resolve(mark));
            }
            if (Files.exists(folder.resolve("changes.txt"))) {
                Helpers.start(CrashNotice.class, 64, List.of(folder.toString()));
            }
        } catch (IOException | RuntimeException e) {
            // (sin aviso: el juego sigue igual)
            System.err.println("Comfy's Mod Menu: could not watch this start: " + e);
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return false;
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
