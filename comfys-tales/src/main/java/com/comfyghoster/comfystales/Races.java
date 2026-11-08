package com.comfyghoster.comfystales;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.Items;

// Todas las razas del mod, en el orden de la lista de la pantalla de elección. Las demás razas mitológicas se añadirán aquí
public final class Races {
    // Animación de la pantalla de elección para "Paso de ciervo": correr a saltitos
    public static final String PREVIEW_RUN = "run";

    // Humano: la raza sin dones (vida normal, sin habilidades ni debilidades). Elegirla es como "no tener raza"
    public static final Race HUMAN = new Race("human", 10, Items.PLAYER_HEAD, 2, List.of());

    public static final Race ELF = new Race("elf", 9, Items.OAK_SAPLING, 2, List.of(
            new Race.Ability("deer_step", Race.Kind.PASSIVE, Items.RABBIT_FOOT, PREVIEW_RUN),
            new Race.Ability("leaf_fall", Race.Kind.PASSIVE, Items.FEATHER, null),
            new Race.Ability("forest_child", Race.Kind.PASSIVE, Items.FERN, null),
            new Race.Ability("roots", Race.Kind.ACTIVE, Items.HANGING_ROOTS, null),
            new Race.Ability("light_soul", Race.Kind.WEAKNESS, Items.IRON_CHESTPLATE, null)));

    public static final List<Race> ALL = List.of(HUMAN, ELF);

    private Races() {
    }

    @Nullable
    public static Race byId(String id) {
        for (Race race : ALL) {
            if (race.id().equals(id)) {
                return race;
            }
        }
        return null;
    }
}
