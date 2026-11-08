package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;

// En el juego base, los monstruos solo aparecen de forma natural con poca luz (Monster.checkMonsterSpawnRules pregunta
// isDarkEnoughToSpawn). Como los zombis del mod ya no se queman con el sol, aquí dejamos que, con cierta probabilidad
// (zombiesDaySpawnChance), aparezcan también de día, saltándonos solo la comprobación de oscuridad. El resto de reglas
// (dificultad, bloque donde pisan, etc.) siguen igual
@Mixin(Monster.class)
public abstract class MonsterDaySpawnMixin {
    @Inject(method = "checkMonsterSpawnRules", at = @At("HEAD"), cancellable = true)
    private static void comfysscarymonsters$daySpawn(EntityType<? extends Monster> type, ServerLevelAccessor level,
            MobSpawnType spawnType, BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (spawnType != MobSpawnType.NATURAL || !Config.ZOMBIES_SUN_IMMUNE.get() || !Config.isScaryZombie(type)) {
            return;
        }
        double chance = Config.ZOMBIES_DAY_SPAWN_CHANCE.get();
        if (chance <= 0.0 || random.nextDouble() >= chance) {
            return;
        }
        cir.setReturnValue(level.getDifficulty() != Difficulty.PEACEFUL && Mob.checkMobSpawnRules(type, level, spawnType, pos, random));
    }
}
