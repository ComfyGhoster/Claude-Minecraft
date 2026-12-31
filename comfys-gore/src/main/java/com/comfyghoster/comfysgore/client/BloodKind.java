package com.comfyghoster.comfysgore.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysgore.Config;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

// Qué "sangra" cada criatura y de qué color. Se decide por el nombre del tipo (así también acierta con criaturas de otros mods:
// "frost_zombie", "cave_spider"...). Se guarda en un mapa para no repetir la búsqueda cada vez
public record BloodKind(Material material, float r, float g, float b) {
    // BLOOD: gotas, manchas y trozos. GOO: baba (como la sangre pero brillante y sin trozos). DUST: polvo y astillas, sin manchas
    public enum Material {
        BLOOD, GOO, DUST, NONE
    }

    public static final BloodKind NONE = new BloodKind(Material.NONE, 0, 0, 0);
    private static final BloodKind RED = new BloodKind(Material.BLOOD, 0.50f, 0.02f, 0.02f);
    private static final Map<EntityType<?>, BloodKind> CACHE = new ConcurrentHashMap<>();

    public static BloodKind of(LivingEntity entity) {
        if (entity instanceof ArmorStand) {
            return NONE;
        }
        BloodKind kind = CACHE.computeIfAbsent(entity.getType(), BloodKind::byName);
        // "Siempre rojo": todo lo que sangra pasa a sangre roja; el polvo de los esqueletos sigue siendo polvo
        if (!Config.COLOR_BY_CREATURE.get() && kind.material != Material.NONE && kind.material != Material.DUST) {
            return RED;
        }
        return kind;
    }

    private static BloodKind byName(EntityType<?> type) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        // Sin sangre: espíritus y cosas que no tienen cuerpo de carne
        if (has(id, "vex", "allay", "armor_stand", "breeze")) {
            return NONE;
        }
        // Huesos, metal, nieve, fuego: polvo y astillas de su color
        if (has(id, "wither_skeleton", "wither")) {
            return new BloodKind(Material.DUST, 0.10f, 0.10f, 0.11f);
        }
        if (has(id, "skeleton", "stray", "bogged")) {
            return new BloodKind(Material.DUST, 0.86f, 0.84f, 0.76f);
        }
        if (has(id, "iron_golem", "golem")) {
            return has(id, "snow") ? new BloodKind(Material.DUST, 0.95f, 0.97f, 1.0f) : new BloodKind(Material.DUST, 0.72f, 0.70f, 0.66f);
        }
        if (has(id, "blaze")) {
            return new BloodKind(Material.DUST, 0.98f, 0.62f, 0.12f);
        }
        if (has(id, "shulker")) {
            return new BloodKind(Material.GOO, 0.55f, 0.30f, 0.55f);
        }
        // Babas
        if (has(id, "magma_cube")) {
            return new BloodKind(Material.GOO, 0.95f, 0.40f, 0.05f);
        }
        if (has(id, "slime")) {
            return new BloodKind(Material.GOO, 0.42f, 0.78f, 0.30f);
        }
        // Sangres de otros colores
        if (has(id, "creeper")) {
            return new BloodKind(Material.BLOOD, 0.20f, 0.42f, 0.08f);
        }
        if (has(id, "spider")) {
            return new BloodKind(Material.BLOOD, 0.30f, 0.36f, 0.05f);
        }
        if (has(id, "zombie", "husk", "drowned", "zoglin")) {
            // Sangre podrida: granate casi negro (si es marrón parece tierra)
            return new BloodKind(Material.BLOOD, 0.26f, 0.05f, 0.04f);
        }
        if (has(id, "ender", "endermite", "witch")) {
            return new BloodKind(Material.BLOOD, 0.36f, 0.06f, 0.44f);
        }
        if (has(id, "glow_squid", "warden", "sculk")) {
            return new BloodKind(Material.BLOOD, 0.05f, 0.35f, 0.38f);
        }
        if (has(id, "squid", "phantom", "guardian", "elder_guardian")) {
            // Tinta casi negra
            return new BloodKind(Material.BLOOD, 0.05f, 0.06f, 0.12f);
        }
        if (has(id, "bee", "silverfish")) {
            return new BloodKind(Material.BLOOD, 0.75f, 0.62f, 0.10f);
        }
        if (has(id, "ghast")) {
            return new BloodKind(Material.GOO, 0.78f, 0.78f, 0.80f);
        }
        return RED;
    }

    private static boolean has(String id, String... parts) {
        for (String part : parts) {
            if (id.contains(part)) {
                return true;
            }
        }
        return false;
    }

    public boolean bleeds() {
        return material == Material.BLOOD || material == Material.GOO;
    }
}
