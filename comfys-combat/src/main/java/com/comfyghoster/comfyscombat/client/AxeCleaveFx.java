package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.SpinAction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Lo que se ve al soltar el hachazo cargado (el tuyo o el de otro jugador): la estela del hacha bajando de arriba abajo, del color
// del aura de carga, y la marca en el suelo donde cae. El polvo, los trozos de bloque y el estruendo los manda el servidor
public final class AxeCleaveFx {
    private AxeCleaveFx() {
    }

    public static void start(Entity player, SpinAction action) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(player instanceof LivingEntity living)) {
            return;
        }
        boolean great = action.isGreat();
        SwingTrails.cleave(living, great);
        // Donde cae el hacha (delante, a casi dos bloques)
        float yaw = living.getYRot() * ((float) Math.PI / 180.0f);
        Vec3 impact = player.position().add(-Math.sin(yaw) * 1.8, 0.0, Math.cos(yaw) * 1.8);
        double radius = great ? 2.2 : 1.4;
        SweepMarks.add(level, impact, radius);
        LeavesCompat.spin(impact, radius);
    }
}
