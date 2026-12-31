package com.comfyghoster.comfysscarymonsters.stealth;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

// Envoltorio para la tarea de "mirar al jugador cercano" que traen los monstruos (LookAtPlayerGoal). Esa tarea les hace girarse hacia
// ti aunque estés a su espalda, como si te olieran: con el sigilo eso te delataría siempre. Envuelta, solo funciona si el monstruo ya
// te ha notado (o si el sigilo está apagado). Todo lo demás lo hace la tarea original
final class GatedLookGoal extends Goal {
    private final Mob mob;
    private final Goal inner;

    GatedLookGoal(Mob mob, Goal inner) {
        this.mob = mob;
        this.inner = inner;
        setFlags(inner.getFlags());
    }

    private boolean allowed() {
        if (!Stealth.eligible(mob)) {
            return true;
        }
        Stealth.Watch w = Stealth.watch(mob);
        return w != null && w.state != Stealth.State.UNAWARE;
    }

    @Override
    public boolean canUse() {
        return allowed() && inner.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return allowed() && inner.canContinueToUse();
    }

    @Override
    public boolean isInterruptable() {
        return inner.isInterruptable();
    }

    @Override
    public void start() {
        inner.start();
    }

    @Override
    public void stop() {
        inner.stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return inner.requiresUpdateEveryTick();
    }

    @Override
    public void tick() {
        inner.tick();
    }
}
