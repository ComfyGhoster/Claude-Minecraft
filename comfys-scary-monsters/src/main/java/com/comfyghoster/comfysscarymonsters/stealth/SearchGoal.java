package com.comfyghoster.comfysscarymonsters.stealth;

import java.util.EnumSet;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

// Tarea de IA: INVESTIGAR y BUSCAR (ver Stealth). Sin perseguir a nadie:
// - Sospecha (vio algo de reojo u oyó un ruido): se gira hacia allí y, si la sospecha es fuerte, va despacio a mirar
// - Buscando (te perdió de vista): va a donde te vio por última vez, mira a un lado y a otro y rebusca por los alrededores hasta que se
//   cansa. Si era un zombi y te metiste en una casa, al llegar se va a la puerta (su mecánica de llamar y aporrearla)
final class SearchGoal extends Goal {
    // Sospecha a partir de la cual se gira a mirar, y a partir de la cual va hasta allí
    private static final float LOOK_AT = 0.1f;
    private static final float WALK_TO = 0.4f;
    private static final double ARRIVED = 1.8;
    // Rebuscando: cada cuánto cambia de sitio (ticks) y hasta dónde se aleja de donde te vio (bloques)
    private static final int LOOK_AROUND_TICKS = 50;
    private static final int SEARCH_RADIUS = 6;

    private final PathfinderMob mob;
    private Vec3 spot;
    // El último "donde te vio" que ya ha tenido en cuenta (si cambia, por ejemplo por un ruido, va al nuevo)
    private Vec3 known;
    private int repath;
    private long arrivedAt = -1;
    private boolean checkedDoor;
    private float baseYaw;

    SearchGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private Stealth.Watch active() {
        if (!Stealth.eligible(mob) || mob.getTarget() != null) {
            return null;
        }
        Stealth.Watch w = Stealth.watch(mob);
        if (w == null) {
            return null;
        }
        if (w.state == Stealth.State.SEARCHING && w.lastKnown != null) {
            return w;
        }
        if (w.state == Stealth.State.SUSPICIOUS && w.investigate != null && w.awareness >= LOOK_AT) {
            return w;
        }
        return null;
    }

    @Override
    public boolean canUse() {
        return active() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return active() != null;
    }

    @Override
    public void start() {
        Stealth.Watch w = Stealth.watch(mob);
        spot = w.state == Stealth.State.SEARCHING ? w.lastKnown : w.investigate;
        known = w.state == Stealth.State.SEARCHING ? w.lastKnown : null;
        repath = 0;
        arrivedAt = -1;
        checkedDoor = false;
    }

    // Gira el cuerpo (y con él la cabeza) hacia el punto, unos 15 grados por tick
    private void turnBodyTowards(Vec3 point) {
        double dx = point.x - mob.getX();
        double dz = point.z - mob.getZ();
        if (dx * dx + dz * dz < 1.0e-4) {
            return;
        }
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float yaw = Mth.approachDegrees(mob.yBodyRot, want, 15.0f);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        spot = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Stealth.Watch w = active();
        if (w == null) {
            return;
        }
        boolean searching = w.state == Stealth.State.SEARCHING;
        // Investigando, mira siempre a lo último que notó
        if (!searching) {
            spot = w.investigate;
        } else if (w.lastKnown != known) {
            // Acaba de empezar a buscar, o un ruido le ha dicho dónde mirar ahora
            known = w.lastKnown;
            spot = known;
            arrivedAt = -1;
            repath = 0;
            checkedDoor = false;
        }
        if (spot == null) {
            return;
        }
        double dist = mob.position().distanceTo(spot);
        boolean walk = searching || w.awareness >= WALK_TO;
        if (dist > ARRIVED && walk) {
            if (--repath <= 0) {
                repath = 15;
                mob.getNavigation().moveTo(spot.x, spot.y, spot.z, searching ? 1.0 : 0.75);
            }
            mob.getLookControl().setLookAt(spot.x, spot.y + 1.2, spot.z);
            arrivedAt = -1;
            return;
        }
        if (!walk) {
            // Solo sospecha un poco: se queda quieto y se gira hacia allí (con todo el cuerpo: la cabeza sola no llega a mirar atrás)
            mob.getNavigation().stop();
            turnBodyTowards(spot);
            mob.getLookControl().setLookAt(spot.x, spot.y + 1.2, spot.z);
            return;
        }
        // Ha llegado: mira a un lado y a otro
        if (arrivedAt < 0) {
            arrivedAt = mob.tickCount;
            baseYaw = mob.getYHeadRot();
            mob.getNavigation().stop();
        }
        if (searching && !checkedDoor) {
            checkedDoor = true;
            if (Stealth.trySiege(mob, w)) {
                return;
            }
        }
        long since = mob.tickCount - arrivedAt;
        float yaw = (baseYaw + 75.0f * Mth.sin(since * 0.09f)) * Mth.DEG_TO_RAD;
        mob.getLookControl().setLookAt(mob.getX() - Mth.sin(yaw) * 4.0, mob.getEyeY(), mob.getZ() + Mth.cos(yaw) * 4.0);
        // Buscando, tras mirar un rato, se va a otro sitio cercano
        // (el cuerpo acompaña a la cabeza, para que al mirar a un lado y a otro barra de verdad con su cono)
        mob.setYBodyRot(Mth.approachDegrees(mob.yBodyRot, mob.getYHeadRot(), 6.0f));
        // (si no encuentra a dónde ir, vuelve a probar cada medio segundo, no en cada tick)
        if (searching && since > LOOK_AROUND_TICKS && since % 10 == 0 && w.lastKnown != null) {
            Vec3 next = LandRandomPos.getPosTowards(mob, SEARCH_RADIUS, 3, w.lastKnown);
            if (next != null) {
                spot = next;
                arrivedAt = -1;
                repath = 0;
            }
        }
    }
}
