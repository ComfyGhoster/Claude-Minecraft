package com.comfyghoster.comfysvoice;

import java.lang.reflect.Method;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Combat en el servidor: con su combate a mano se pelea a puñetazos también llevando
// algo que no es un arma (bloques, comida...). Esos clics son golpes y tienen que sonar.
// Por reflexión (sin depender de Combat al compilar). Va aparte de CombatCompat porque ese usa clases que solo existen en
// el cliente, y esto se usa en el servidor
final class CombatServerCompat {
    private static boolean resolved;
    private static Method fightsWith;

    private CombatServerCompat() {
    }

    // True si Combat dice que con este objeto en la mano se pelea a puñetazos; false si no está o no se puede preguntar
    static boolean fightsWithFists(ItemStack stack) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    fightsWith = Class.forName("com.comfyghoster.comfyscombat.Fists").getMethod("fightsWith", ItemStack.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    // Versión de Combat sin combate a mano con objetos
                }
            }
        }
        if (fightsWith == null) {
            return false;
        }
        try {
            return (boolean) fightsWith.invoke(null, stack);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fightsWith = null;
            return false;
        }
    }
}
