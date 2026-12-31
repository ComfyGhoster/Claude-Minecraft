package com.comfyghoster.comfysscarymonsters;

import com.comfyghoster.comfysscarymonsters.attack.CreeperEvents;
import com.comfyghoster.comfysscarymonsters.attack.GrabManager;
import com.comfyghoster.comfysscarymonsters.crawl.CrawlCommand;
import com.comfyghoster.comfysscarymonsters.crawl.CrawlLogic;
import com.comfyghoster.comfysscarymonsters.door.DoorBreaking;
import com.comfyghoster.comfysscarymonsters.door.HouseWatch;
import com.comfyghoster.comfysscarymonsters.door.KnockDirector;
import com.comfyghoster.comfysscarymonsters.horde.HordeEvents;
import com.comfyghoster.comfysscarymonsters.skeleton.SkeletonEvents;
import com.comfyghoster.comfysscarymonsters.roar.ZombieCalls;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysScaryMonsters.MODID)
public class ComfysScaryMonsters {
    public static final String MODID = "comfysscarymonsters";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysScaryMonsters(IEventBus modEventBus, ModContainer container) {
        // config/comfysscarymonsters-common.toml: qué zombis gatean, probabilidades, velocidades...
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        // Sonidos propios (rugido, respuesta, gruñido) y mensajes servidor -> cliente (animación del rugido)
        ModSounds.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
        // Al aparecer un zombi: sus tareas de rugir, acudir a llamadas y gruñir
        NeoForge.EVENT_BUS.addListener(ZombieCalls::onJoin);
        // El agarre: mantener pegado al zombi, mordiscos, sin empujones, soltar si alguien le golpea o si sales del juego
        NeoForge.EVENT_BUS.addListener(GrabManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(GrabManager::onKnockback);
        NeoForge.EVENT_BUS.addListener(GrabManager::onDamaged);
        NeoForge.EVENT_BUS.addListener(GrabManager::onLogout);
        GrabManager.register(NeoForge.EVENT_BUS);
        // Puertas: recuperación de las golpeadas y llamadas nocturnas
        NeoForge.EVENT_BUS.addListener(DoorBreaking::onServerTick);
        NeoForge.EVENT_BUS.addListener(KnockDirector::onServerTick);
        NeoForge.EVENT_BUS.addListener(KnockDirector::onLogout);
        // Te vieron entrar a una casa: los zombis testigos van a esa puerta (llaman y aporrean)
        NeoForge.EVENT_BUS.addListener(HouseWatch::onServerTick);
        NeoForge.EVENT_BUS.addListener(HouseWatch::onLogout);

        // Sigilo: conos de visión, sospecha, oído, búsqueda (y quién puede ponerte de objetivo)
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onGameEvent);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onJump);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onFall);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onDamage);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onJoin);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.stealth.Stealth::onLogout);
        // Creepers: corren y a veces se abalanzan
        NeoForge.EVENT_BUS.addListener(CreeperEvents::onJoin);
        // La explosión del creeper quita un porcentaje de la vida que te queda (nunca te mata)
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.attack.CreeperBlastDamage::onDamage);
        // Grupos y hordas
        NeoForge.EVENT_BUS.addListener(HordeEvents::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(HordeEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(HordeEvents::onLogout);
        // Luna zombie: decidir la noche, mandarla a los clientes, hordas, sustitutos y zombis más fuertes
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.moon.ZombieMoon::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.moon.ZombieMoon::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.moon.ZombieMoon::onLogin);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.moon.ZombieMoon::onLogout);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysscarymonsters.moon.ZombieMoon::onServerStopped);
        // Al cerrar el mundo, olvidar todo lo que se guardaba de él (en un jugador, el mismo programa puede abrir otro mundo después)
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
            CrawlLogic.clear();
            GrabManager.clear();
            DoorBreaking.clear();
            KnockDirector.clear();
            HouseWatch.clear();
            HordeEvents.clear();
            ZombieCalls.clear();
            com.comfyghoster.comfysscarymonsters.skeleton.SkeletonCombatGoal.clear();
            com.comfyghoster.comfysscarymonsters.stealth.Stealth.clear();
        });
        // Esqueletos: combate nuevo y arco a la espalda
        NeoForge.EVENT_BUS.addListener(SkeletonEvents::onJoin);
        NeoForge.EVENT_BUS.addListener(SkeletonEvents::onStartTracking);

        // Eventos del juego (NeoForge.EVENT_BUS = lo que pasa en el mundo, no durante la carga del mod)
        NeoForge.EVENT_BUS.addListener(CrawlLogic::onSize);
        NeoForge.EVENT_BUS.addListener(CrawlLogic::onJoin);
        NeoForge.EVENT_BUS.addListener(CrawlLogic::onDamaged);
        NeoForge.EVENT_BUS.addListener(CrawlLogic::onTick);
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> CrawlCommand.register(event.getDispatcher()));
    }
}
