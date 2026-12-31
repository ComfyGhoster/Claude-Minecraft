package com.comfyghoster.comfyscompat.mixin;

import java.lang.reflect.Field;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.neoforged.neoforge.common.ModConfigSpec;

// ARREGLO WITHER REINCARNATED (crash "Cannot get config value before config is loaded", 2026-12-23).
// En CADA tick del cliente, su música del Wither (HandleWitherMusicEvent.tickMusic) lee el volumen de su config de cliente
// (WRClientConfig.music_volume) sin mirar si esa config ya está cargada. En los momentos en que no lo está (al arrancar, al recargar
// los paquetes o si su archivo de config se rompió), NeoForge lanza una excepción y el juego entero se cierra.
// Aquí, antes de su código, se mira si la config está cargada: si no, ese tick se salta (no suena música del Wither ese instante,
// nada más). La comprobación es por reflexión, para no necesitar el mod al compilar.
// @Pseudo: si Wither Reincarnated no está instalado, este arreglo simplemente no se aplica.
@Pseudo
@Mixin(targets = "com.alexander.witherreincarnated.events.HandleWitherMusicEvent")
public abstract class WitherMusicConfigMixin {
    @Unique
    private static Field comfyscompat$volume;
    @Unique
    private static boolean comfyscompat$looked;

    @Inject(method = "tickMusic", at = @At("HEAD"), cancellable = true, require = 0)
    private static void comfyscompat$onlyWhenLoaded(CallbackInfo ci) {
        try {
            if (!comfyscompat$looked) {
                comfyscompat$looked = true;
                comfyscompat$volume = Class.forName("com.alexander.witherreincarnated.config.WRClientConfig").getField("music_volume");
            }
            if (comfyscompat$volume == null) {
                return;
            }
            Object value = comfyscompat$volume.get(null);
            if (!(value instanceof ModConfigSpec.ConfigValue<?> config)) {
                ci.cancel();
                return;
            }
            config.get();
        } catch (IllegalStateException notLoaded) {
            // Su config aún no está cargada: este tick no se toca la música
            ci.cancel();
        } catch (ReflectiveOperationException | LinkageError e) {
            // Otra versión del mod sin ese campo: se deja como está
        }
    }
}
