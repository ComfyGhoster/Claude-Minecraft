package com.comfyghoster.comfysscarymonsters.attack;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;

// Tarea de IA SIN "flags" (nunca bloquea a otras, corre a la vez que todo): mientras el creeper persigue a alguien...
// 1) va más deprisa (creeperRunSpeed, siempre por debajo de lo que corre un jugador: lo puedes dejar atrás), y
// 2) le dice a los clientes que dibujen la postura de carrera (MobAnim.CREEPER_RUN: torso derecho y patas tiradas hacia delante)
//    mientras se mueve de verdad o vuela en el abalanzamiento
public class CreeperRunGoal extends Goal {
    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "creeper_run");
    // Se vuelve a avisar a los clientes cada tanto: así lo ve también quien empieza a verlo a mitad (la animación caduca)
    private static final int ANIM_TICKS = 60;
    private static final int REFRESH_TICKS = 40;

    private final Creeper creeper;
    private final CreeperLungeGoal lunge;
    private boolean posed;
    private int sinceSent;

    public CreeperRunGoal(Creeper creeper, CreeperLungeGoal lunge) {
        this.creeper = creeper;
        this.lunge = lunge;
        setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    @Override
    public boolean canUse() {
        return Config.CREEPER_RUN.get() && creeper.getTarget() != null && creeper.getTarget().isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        AttributeInstance speed = creeper.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
            // Sube la velocidad hasta el valor de la config (nunca la baja por debajo de la normal)
            double extra = Config.CREEPER_RUN_SPEED.get() - speed.getBaseValue();
            if (extra > 0.0) {
                speed.addTransientModifier(new AttributeModifier(SPEED_ID, extra, AttributeModifier.Operation.ADD_VALUE));
            }
        }
        posed = false;
        sinceSent = 0;
    }

    @Override
    public void tick() {
        // ¿Corre de verdad? (se mueve a ras de suelo o vuela abalanzándose; sisando quieto no)
        boolean running = lunge.isFlying() || creeper.getDeltaMovement().horizontalDistanceSqr() > 0.0006;
        sinceSent++;
        if (running != posed || (running && sinceSent >= REFRESH_TICKS)) {
            posed = running;
            sinceSent = 0;
            MobAnimPayload.send(creeper, running ? MobAnim.CREEPER_RUN : MobAnim.NONE, running ? ANIM_TICKS : 0);
        }
    }

    @Override
    public void stop() {
        AttributeInstance speed = creeper.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
        }
        if (posed) {
            posed = false;
            MobAnimPayload.send(creeper, MobAnim.NONE, 0);
        }
    }
}
