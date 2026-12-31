package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// EL DESLIZAMIENTO TRAS UN CHOQUE DE ESPADAS, en el servidor (para los mobs; al jugador lo desliza su propio ordenador, ClashSkid):
// sale despedido hacia atrás y resbala por el suelo frenando poco a poco, como sobre las suelas. No le quita el control: solo lo aleja
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ClashSlide {
    // Velocidad inicial (bloques por tick), lo que se conserva cada tick y cuánto dura: unos 3 bloques
    public static final double SPEED = 0.55;
    public static final double DECAY = 0.86;
    public static final int TICKS = 12;

    private static final class Slide {
        final Vec3 dir;
        double speed;
        int left = TICKS;

        Slide(Vec3 dir, double speed) {
            this.dir = dir;
            this.speed = speed;
        }
    }

    private static final Map<Mob, Slide> SLIDES = new WeakHashMap<>();

    private ClashSlide() {
    }

    // power = 1 normal; más si el otro pega mucho más fuerte (sale más lejos)
    public static void start(Mob mob, Vec3 away, double power) {
        Vec3 flat = new Vec3(away.x, 0.0, away.z);
        if (flat.lengthSqr() < 1.0E-4) {
            return;
        }
        mob.getNavigation().stop();
        SLIDES.put(mob, new Slide(flat.normalize(), SPEED * power));
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        SLIDES.entrySet().removeIf(entry -> {
            Mob mob = entry.getKey();
            Slide s = entry.getValue();
            if (!mob.isAlive() || mob.isRemoved() || s.left-- <= 0 || mob.horizontalCollision && s.left < TICKS - 1 || mob.isInWater()) {
                return true;
            }
            // (montado: el que se desliza es la montura, con el jinete encima)
            net.minecraft.world.entity.Entity mover = mob.isPassenger() ? mob.getRootVehicle() : mob;
            Vec3 m = mover.getDeltaMovement();
            mover.setDeltaMovement(s.dir.x * s.speed, m.y, s.dir.z * s.speed);
            mover.hurtMarked = true;
            mob.hurtMarked = true;
            s.speed *= DECAY;
            return false;
        });
    }
}
