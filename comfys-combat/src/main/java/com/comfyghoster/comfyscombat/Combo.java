package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.Strike.*;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// TODOS LOS COMBOS, cada uno con su NOMBRE. Un combo es una lista de golpes (Strike) que se encadenan con clics seguidos; los "golpes
// sueltos" (mirar arriba, atacar en el aire, tras correr...) son combos de un solo golpe.
// - id: el número del combo. Es lo que viaja por la red (FistPayload, FistAnimPayload, DuelFxPayload) y lo que usan otros mods (Comfy's
//   Companions, por MobCombat). NUNCA cambiar el id de un combo que ya existe ni reutilizar uno: un combo nuevo lleva el siguiente número
//   libre (ahora, el 112) y puede ir en cualquier sitio de la lista, así que añadir uno no mueve a los demás
// - pool: DRAW = entra en el sorteo (al empezar a golpear sale uno al azar de los de lo que se lleva en la mano, nunca el mismo dos veces
//   seguidas); PICK = nunca sale al azar, lo elige el cliente por un gesto (mirar arriba, cubrirse, nadar...)
// - who: de qué estilo es a mano (DEFAULT o AGILE, ver Strike.Style) o ANY = lo puede hacer cualquiera, sea del estilo que sea
// Los grupos (hacha, boxeo, agua, escudo...) están al final, en conjuntos con nombre
public enum Combo {
    // ==== A MANO, estilo normal (sorteo)
    // Boxeo: jab, directo y gancho
    BOXER(0, Pool.DRAW, Who.DEFAULT, JAB, CROSS, HOOK),
    // Uppercut: jab, crochet y uppercut que levanta un poco
    UPPERCUT_CHAIN(1, Pool.DRAW, Who.DEFAULT, JAB, RIGHT_HOOK, UPPERCUT),
    // Codazo: directo, codazo giratorio y palmada doble que empuja lejos
    ELBOW_PALM(2, Pool.DRAW, Who.DEFAULT, CROSS, ELBOW, DOUBLE_PALM),
    // Taijutsu: jab, directo, palma y patada alta que lanza por los aires
    TAIJUTSU(3, Pool.DRAW, Who.DEFAULT, JAB, CROSS, PALM, RISING_KICK),
    // (los tres siguientes no lanzan al enemigo por los aires)
    // Ráfaga: jab, directo, otro jab y gancho
    PUNCH_FLURRY(12, Pool.DRAW, Who.DEFAULT, JAB, CROSS, JAB, HOOK),
    // Castigo: directo, crochet, codazo y palmada doble
    PUNISHER(13, Pool.DRAW, Who.DEFAULT, CROSS, RIGHT_HOOK, ELBOW, DOUBLE_PALM),
    // Cuerpo a cuerpo: palma, codazo y gancho
    CLOSE_QUARTERS(14, Pool.DRAW, Who.DEFAULT, PALM, ELBOW, HOOK),

    // ==== A MANO, estilo ágil: con las piernas (sorteo)
    // Barrido bajo: patada frontal, barrido bajo y barrido giratorio
    LOW_SWEEPER(8, Pool.DRAW, Who.AGILE, FRONT_KICK, LOW_SWEEP, SPIN_SWEEP),
    // Voltereta: patada circular, patada frontal y patada de voltereta atrás con barrido hacia delante
    BACKFLIP_CHAIN(9, Pool.DRAW, Who.AGILE, ROUNDHOUSE, FRONT_KICK, BACKFLIP_KICK),
    // Remolino: barrido bajo, patada circular y barrido giratorio
    WHIRLPOOL(10, Pool.DRAW, Who.AGILE, LOW_SWEEP, ROUNDHOUSE, SPIN_SWEEP),
    // Torbellino: patada frontal, circular, barrido bajo y barrido giratorio
    TORNADO_KICKS(15, Pool.DRAW, Who.AGILE, FRONT_KICK, ROUNDHOUSE, LOW_SWEEP, SPIN_SWEEP),
    // Patadas rápidas: dos frontales seguidas, circular y barrido giratorio
    QUICK_KICKS(16, Pool.DRAW, Who.AGILE, FRONT_KICK, FRONT_KICK, ROUNDHOUSE, SPIN_SWEEP),
    // La patada giratoria en el aire del estilo ágil (golpear sin tocar el suelo)
    AGILE_AIR_KICK(11, Pool.PICK, Who.AGILE, AIR_SPIN_KICK),

    // ==== ESPADA (sorteo)
    // Tajo: derecha, revés y tajo desde arriba
    SWORD_SLASHES(4, Pool.DRAW, Who.DEFAULT, SLASH_R, SLASH_L, OVERHEAD),
    // Cruz: revés, tajo y dos tajos en cruz que barren
    SWORD_CROSS(5, Pool.DRAW, Who.DEFAULT, SLASH_L, SLASH_R, X_SLASH),
    // Esgrima: estocada, estocada con zancada y ráfaga en abanico
    FENCING(6, Pool.DRAW, Who.DEFAULT, THRUST, LUNGE_STAB, FLURRY),
    // Ascendente: tajo, revés, tajo que sube y remate desde arriba (el remate da una vuelta entera)
    ASCENDING(7, Pool.DRAW, Who.DEFAULT, SLASH_R, SLASH_L, RISING_SLASH, OVERHEAD),
    // Estocada cruzada: estocada, revés y tajos en cruz
    STAB_CROSS(17, Pool.DRAW, Who.DEFAULT, THRUST, SLASH_R, X_SLASH),
    // Finta: revés, estocada, tajo y remate desde arriba (el remate da una vuelta entera)
    FEINT(18, Pool.DRAW, Who.DEFAULT, SLASH_L, THRUST, SLASH_R, OVERHEAD),
    // Zancada cruzada: zancada, revés y tajos en cruz
    LUNGE_CROSS(19, Pool.DRAW, Who.DEFAULT, LUNGE_STAB, SLASH_L, X_SLASH),

    // ==== GOLPES SUELTOS según hacia dónde se mira, en el aire o tras correr (los elige el cliente)
    SWORD_UP(20, Pool.PICK, Who.DEFAULT, SKY_SLASH),
    SWORD_DOWN(21, Pool.PICK, Who.DEFAULT, GROUND_SLASH),
    FIST_UP(22, Pool.PICK, Who.DEFAULT, SKY_UPPERCUT),
    FIST_DOWN(23, Pool.PICK, Who.DEFAULT, HAMMER_FIST),
    AGILE_UP(24, Pool.PICK, Who.AGILE, RISING_KICK),
    AGILE_DOWN(25, Pool.PICK, Who.AGILE, LOW_SWEEP),
    // Espada en el aire: tajo en diagonal
    SWORD_AIR(26, Pool.PICK, Who.DEFAULT, AIR_SLASH),
    // El barrido con dash tras correr
    SWORD_DASH(27, Pool.PICK, Who.DEFAULT, DASH_SLASH),
    // La estocada directa al correr con espada
    SWORD_RUN(28, Pool.PICK, Who.DEFAULT, LUNGE_STAB),
    // Según la velocidad de la cámara al atacar: tajos horizontales de espada, ganchos a mano y la patada circular del estilo ágil (los
    // verticales usan los de mirar arriba/abajo)
    FLICK_SLASH_R(29, Pool.PICK, Who.DEFAULT, SLASH_R),
    FLICK_SLASH_L(30, Pool.PICK, Who.DEFAULT, SLASH_L),
    FLICK_HOOK(31, Pool.PICK, Who.DEFAULT, HOOK),
    FLICK_RIGHT_HOOK(32, Pool.PICK, Who.DEFAULT, RIGHT_HOOK),
    FLICK_AGILE(33, Pool.PICK, Who.AGILE, ROUNDHOUSE),
    // En diagonal según el movimiento de la cámara: hacia arriba y hacia abajo, con espada, a mano y del estilo ágil
    SWORD_DIAG_UP(46, Pool.PICK, Who.ANY, RISING_SLASH),
    SWORD_DIAG_DOWN(47, Pool.PICK, Who.ANY, X_SLASH),
    FIST_DIAG_UP(48, Pool.PICK, Who.ANY, UPPERCUT),
    FIST_DIAG_DOWN(49, Pool.PICK, Who.ANY, ELBOW),
    // (las dos del estilo ágil solo las elige quien pelea con ese estilo, pero el servidor se las acepta a cualquiera)
    AGILE_DIAG_UP(50, Pool.PICK, Who.ANY, FRONT_KICK),
    AGILE_DIAG_DOWN(51, Pool.PICK, Who.ANY, SPIN_SWEEP),
    // Patada hacia atrás en el aire (salto + atrás + ataque)
    BACK_KICK(34, Pool.PICK, Who.ANY, BACKFLIP_KICK),
    // La patada de voltereta hacia DELANTE: mirar abajo, subir la cámara de golpe y atacar
    FORWARD_FLIP(52, Pool.PICK, Who.ANY, BACKFLIP_KICK),
    // El barrido al cielo en el aire: con espada o con hacha (es el mismo golpe), uno por salto (client.AirRisingController)
    SKY_SWEEP(79, Pool.PICK, Who.ANY, AIR_RISING),

    // ==== ESPADA SEGÚN LA POSTURA (clic izquierdo sin guardia, con la opción swordStanceStyle): los elige el cliente según cómo está el
    // personaje al empezar a golpear (client.SwordStyle). La esgrima del sorteo (SWORD_SLASHES...LUNGE_CROSS) queda para la guardia
    // Quieto, a dos manos: diagonal descendente, barrido horizontal de vuelta y remate vertical con todo el peso
    GREAT_CUTS(80, Pool.PICK, Who.ANY, TWO_HAND_DIAGONAL, TWO_HAND_SWEEP, TWO_HAND_CLEAVE),
    // Quieto, a dos manos (la otra cadena): barrido, diagonal y remate ascendente que levanta
    GREAT_RISING(81, Pool.PICK, Who.ANY, TWO_HAND_SWEEP, TWO_HAND_DIAGONAL, TWO_HAND_RISING),
    // En movimiento (o con algo en la otra mano), a una mano: corte de fuera a dentro, revés y remate ascendente
    SIDE_CUTS(82, Pool.PICK, Who.ANY, QUICK_CUT_IN, QUICK_CUT_OUT, QUICK_RISE),
    // La otra cadena a una mano: revés, corte, revés y remate
    SIDE_FLURRY(83, Pool.PICK, Who.ANY, QUICK_CUT_OUT, QUICK_CUT_IN, QUICK_CUT_OUT, QUICK_RISE),
    // Corriendo: el tajo al pasar (en vez de la estocada de la carrera)
    SWORD_RUN_CUT(84, Pool.PICK, Who.ANY, RUNNING_CUT),

    // ==== EN EL AGUA (nadando; distintos de los de la superficie)
    WATER_FIST(35, Pool.PICK, Who.DEFAULT, JAB, CROSS, DOUBLE_PALM),
    WATER_AGILE(36, Pool.PICK, Who.AGILE, FRONT_KICK, FRONT_KICK, ROUNDHOUSE),
    WATER_SWORD(37, Pool.PICK, Who.DEFAULT, SLASH_R, SLASH_L, THRUST),

    // ==== Los que acaban en la patada de voltereta hacia atrás: si el remate acierta, rebota, y dando clic otra vez en el aire sale la
    // pisada en diagonal (que acaba en otro mortal hacia atrás). Ya no salen al sorteo: la voltereta es solo el golpe suelto de mirar
    // arriba y saltar
    // Estilo ágil: barrido bajo, patada frontal, patada circular y la voltereta
    BACKFLIP_FINISH_AGILE(38, Pool.PICK, Who.AGILE, LOW_SWEEP, FRONT_KICK, ROUNDHOUSE, BACKFLIP_KICK),
    // A mano: jab, directo y la patada de voltereta
    BACKFLIP_FINISH_FIST(39, Pool.PICK, Who.DEFAULT, JAB, CROSS, BACKFLIP_KICK),

    // ==== BOXEO: a puño, SOLO cubierto (manteniendo el clic derecho). Para cualquier estilo
    // Doble jab y directo
    BOX_DOUBLE_JAB(40, Pool.PICK, Who.ANY, JAB, JAB, CROSS),
    // Uno-dos y gancho
    BOX_ONE_TWO_HOOK(41, Pool.PICK, Who.ANY, JAB, CROSS, HOOK),
    // Doble jab, directo y gancho
    BOX_DOUBLE_JAB_HOOK(42, Pool.PICK, Who.ANY, JAB, JAB, CROSS, HOOK),
    // Directo, gancho y directo
    BOX_CROSS_HOOK_CROSS(43, Pool.PICK, Who.ANY, CROSS, HOOK, CROSS),
    // Jab, crochet y uppercut
    BOX_UPPERCUT(44, Pool.PICK, Who.ANY, JAB, RIGHT_HOOK, UPPERCUT),
    // Doble jab, crochet y directo
    BOX_DOUBLE_JAB_RIGHT(45, Pool.PICK, Who.ANY, JAB, JAB, RIGHT_HOOK, CROSS),

    // ==== Desde la GUARDIA CON ESPADA (cubierto con la espada + clic izquierdo) y el contraataque tras bloquear
    // Rompeguardias: estocada, revés y el golpe que rompe la guardia
    GUARD_BREAK(53, Pool.PICK, Who.ANY, GUARD_THRUST, SLASH_L, GUARD_BREAKER),
    // Pomo: dos estocadas y el golpe con el pomo
    GUARD_POMMEL(54, Pool.PICK, Who.ANY, GUARD_THRUST, GUARD_THRUST, POMMEL_STRIKE),
    // Corte bajo: corte bajo con vuelta, estocada y remate desde arriba
    GUARD_LOW_CUT(55, Pool.PICK, Who.ANY, LOW_CUT, GUARD_THRUST, OVERHEAD),
    // Contraataque tras bloquear
    SWORD_RIPOSTE(56, Pool.PICK, Who.ANY, Strike.RIPOSTE, SLASH_R, GUARD_BREAKER),

    // ==== Con ESCUDO en la otra mano (si se lleva escudo, salen en vez de los de espada)
    // Empujón y tajo
    SHIELD_BASH_SLASH(57, Pool.PICK, Who.ANY, SHIELD_BASH_HIT, SLASH_R),
    // Tajo, empujón y estocada
    SHIELD_SANDWICH(58, Pool.PICK, Who.ANY, SLASH_R, SHIELD_BASH_HIT, THRUST),
    // Empujón, revés, escudazo hacia arriba y remate desde arriba
    SHIELD_UPPER_CHAIN(59, Pool.PICK, Who.ANY, SHIELD_BASH_HIT, SLASH_L, SHIELD_UPPER, OVERHEAD),
    // La carga con escudo corriendo
    SHIELD_RUSH(60, Pool.PICK, Who.ANY, Strike.SHIELD_CHARGE),
    // Cubierto con el escudo levantado
    SHIELD_GUARD(61, Pool.PICK, Who.ANY, SHIELD_BASH_HIT, GUARD_THRUST, SHIELD_BASH_HIT),
    // Su contraataque tras bloquear
    SHIELD_RIPOSTE(62, Pool.PICK, Who.ANY, Strike.RIPOSTE, SHIELD_BASH_HIT, SLASH_R),

    // ==== HACHA: más lentos y más fuertes que los de espada (sorteo)
    // Leñador: hachazo, revés y hachazo vertical
    LUMBERJACK(63, Pool.DRAW, Who.ANY, AXE_SWING_R, AXE_SWING_L, AXE_CHOP),
    // Rompehuesos: revés, golpe de mango (rompe la guardia) y ascendente que lanza
    BONEBREAKER(64, Pool.DRAW, Who.ANY, AXE_SWING_L, HAFT_BASH, AXE_RISING),
    // Torbellino: hachazo, revés y la vuelta entera
    AXE_WHIRLWIND(65, Pool.DRAW, Who.ANY, AXE_SWING_R, AXE_SWING_L, AXE_WHIRL),
    // Terremoto: golpe de mango, hachazo y golpe al suelo
    EARTHQUAKE(66, Pool.DRAW, Who.ANY, HAFT_BASH, AXE_SWING_R, AXE_SMASH),
    // Golpes sueltos del hacha: los mismos gestos que con espada, pero con sus golpes (ver forAxe)
    AXE_UP(67, Pool.PICK, Who.ANY, AXE_RISING),
    AXE_DOWN(68, Pool.PICK, Who.ANY, AXE_SMASH),
    AXE_IN_AIR(69, Pool.PICK, Who.ANY, AXE_AIR),
    AXE_DASH(70, Pool.PICK, Who.ANY, AXE_WHIRL),
    AXE_RUN(71, Pool.PICK, Who.ANY, AXE_LEAP),
    AXE_FLICK_R(72, Pool.PICK, Who.ANY, AXE_SWING_R),
    AXE_FLICK_L(73, Pool.PICK, Who.ANY, AXE_SWING_L),
    AXE_WATER(74, Pool.PICK, Who.ANY, AXE_SWING_R, AXE_SWING_L, HAFT_BASH),
    AXE_DIAG_UP(75, Pool.PICK, Who.ANY, AXE_RISING),
    AXE_DIAG_DOWN(76, Pool.PICK, Who.ANY, AXE_CHOP),
    // Desde la guardia con el hacha y su contraataque tras bloquear
    AXE_GUARD(77, Pool.PICK, Who.ANY, HAFT_BASH, AXE_SWING_L, AXE_CHOP),
    AXE_RIPOSTE(78, Pool.PICK, Who.ANY, HAFT_BASH, AXE_CHOP),

    // ==== PICO (sorteo): picotazos con la punta, de arriba abajo y el remate de clavar y arrancar
    // Minero: picotazo, picotazo de vuelta, de arriba abajo y clavar y arrancar
    PICK_MINER(85, Pool.DRAW, Who.ANY, PICK_PECK, PICK_PECK_BACK, PICK_OVERHEAD, PICK_IMPALE),
    // Barrena: picotazo, de arriba abajo y clavar y arrancar
    PICK_DRILL(86, Pool.DRAW, Who.ANY, PICK_PECK, PICK_OVERHEAD, PICK_IMPALE),
    // ==== PALA (sorteo): de plano, barrido bajo, empujón con la punta y la palada que lanza tierra
    // Cavador: paletazo, barrido bajo y palada
    SHOVEL_DIGGER(87, Pool.DRAW, Who.ANY, SHOVEL_SLAP, SHOVEL_SWEEP, SHOVEL_SCOOP),
    // Empujador: paletazo, empujón con la punta, barrido bajo y palada
    SHOVEL_PUSHER(88, Pool.DRAW, Who.ANY, SHOVEL_SLAP, SHOVEL_THRUST, SHOVEL_SWEEP, SHOVEL_SCOOP),
    // ==== AZADA (sorteo): siega curva, de vuelta, el gancho que atrae y el remate giratorio
    // Cosecha: siega, siega de vuelta, gancho y vuelta entera
    HOE_HARVEST(89, Pool.DRAW, Who.ANY, HOE_REAP, HOE_REAP_BACK, HOE_HOOK, HOE_SPIN),
    // Segador: siega, gancho y vuelta entera
    HOE_REAPER(90, Pool.DRAW, Who.ANY, HOE_REAP, HOE_HOOK, HOE_SPIN),
    // ==== ESCUDO EN LA MANO PRINCIPAL: empujón de canto, revés y LA PUERTA (el escudo sobre la cabeza del enemigo)
    SHIELD_SMASH(91, Pool.DRAW, Who.ANY, SHIELD_EDGE, SHIELD_BACKHAND, SHIELD_DOOR),
    // El mismo sin la puerta, mientras el escudo se recupera de la anterior (no puede bloquear): empujón, revés y otro empujón
    SHIELD_BASHER(92, Pool.PICK, Who.ANY, SHIELD_EDGE, SHIELD_BACKHAND, SHIELD_EDGE),
    // ==== Golpes sueltos de las herramientas y del escudo: los gestos de espada (mirar arriba o abajo, en el aire, tras correr, mover la
    // cámara...) dan uno de estos (ver forWeapon)
    SHIELD_SINGLE(93, Pool.PICK, Who.ANY, SHIELD_EDGE),
    PICK_SINGLE(94, Pool.PICK, Who.ANY, PICK_PECK),
    PICK_SINGLE_DOWN(95, Pool.PICK, Who.ANY, PICK_OVERHEAD),
    SHOVEL_SINGLE(96, Pool.PICK, Who.ANY, SHOVEL_SLAP),
    SHOVEL_SINGLE_DOWN(97, Pool.PICK, Who.ANY, SHOVEL_SWEEP),
    HOE_SINGLE(98, Pool.PICK, Who.ANY, HOE_REAP),
    HOE_SINGLE_DOWN(99, Pool.PICK, Who.ANY, HOE_HOOK),

    // ==== COMBOS HACIA ABAJO: en el suelo, mirando ABAJO; si el enemigo está DERRIBADO (Knockdown.isDown) son remates. Mezclan el
    // arma con PATADAS y PISOTONES (valen con cualquier cosa en la mano). Los elige el cliente (ComboPicker.lookCombo)
    // A mano: pisotón, pisotón y puñetazo al suelo
    FIST_GROUND(100, Pool.PICK, Who.DEFAULT, GROUND_STOMP, GROUND_STOMP, GROUND_POUND),
    // Estilo ágil (piernas): pisotón, puntapié y doble pisotón saltando
    AGILE_GROUND(101, Pool.PICK, Who.AGILE, GROUND_STOMP, GROUND_TOE_KICK, JUMP_STOMP),
    // Espada: estocada abajo, pisotón y patada que lo aparta
    SWORD_GROUND(102, Pool.PICK, Who.ANY, GROUND_STAB, GROUND_STOMP, GROUND_PUNT),
    // Hacha: hachazo al suelo y patada
    AXE_GROUND(103, Pool.PICK, Who.ANY, AXE_GROUND_CHOP, GROUND_PUNT),
    // Pico: picotazo al suelo y pisotón
    PICK_GROUND(104, Pool.PICK, Who.ANY, PICK_GROUND_STRIKE, GROUND_STOMP),
    // Pala: palada a ras de suelo (lanza tierra) y puntapié
    SHOVEL_GROUND(105, Pool.PICK, Who.ANY, SHOVEL_GROUND_SCOOP, GROUND_TOE_KICK),
    // Azada: azadazo al suelo y patada
    HOE_GROUND(106, Pool.PICK, Who.ANY, HOE_GROUND_STRIKE, GROUND_PUNT),
    // Escudo en la mano: lo deja caer aplastando y pisotón
    SHIELD_GROUND(107, Pool.PICK, Who.ANY, SHIELD_CRUSH, GROUND_STOMP),
    // ==== LANZADORES de las herramientas y del escudo (mirando ARRIBA; antes daban su golpe rápido)
    PICK_UP(108, Pool.PICK, Who.ANY, PICK_UPPER),
    SHOVEL_UP(109, Pool.PICK, Who.ANY, SHOVEL_UPPER),
    HOE_UP(110, Pool.PICK, Who.ANY, HOE_UPPER),
    SHIELD_UP(111, Pool.PICK, Who.ANY, SHIELD_UPPERCUT),

    // ==== MAZO: los más pesados de todos (sorteo). Los fuertes derriban; algunos lanzan por los aires y rematan con el MAZO BUMERÁN
    // Aplastador: mazazo, revés y mazazo vertical que derriba
    MACE_CRUSHER(112, Pool.DRAW, Who.ANY, MACE_SWING_R, MACE_SWING_L, MACE_OVERHEAD),
    // Caída del cielo: revés, el lanzador que lo manda muy alto y el mazo lanzado de bumerán que lo remata en el aire
    MACE_SKYFALL(113, Pool.DRAW, Who.ANY, MACE_SWING_L, MACE_UPPER, MACE_TOSS),
    // Terremoto: mazazo, mazazo vertical y golpe al suelo
    MACE_QUAKE(114, Pool.DRAW, Who.ANY, MACE_SWING_R, MACE_OVERHEAD, MACE_SLAM),
    // Golpes sueltos del mazo (los gestos de espada, con sus golpes: ver forMace). Mirando arriba: el lanzador y, con otro clic, el bumerán
    MACE_UP(115, Pool.PICK, Who.ANY, MACE_UPPER, MACE_TOSS),
    MACE_DOWN(116, Pool.PICK, Who.ANY, MACE_SLAM),
    MACE_IN_AIR(117, Pool.PICK, Who.ANY, MACE_AIR),
    MACE_DASH(118, Pool.PICK, Who.ANY, MACE_SWING_R),
    MACE_RUN(119, Pool.PICK, Who.ANY, MACE_OVERHEAD),
    MACE_FLICK_R(120, Pool.PICK, Who.ANY, MACE_SWING_R),
    MACE_FLICK_L(121, Pool.PICK, Who.ANY, MACE_SWING_L),
    MACE_WATER(122, Pool.PICK, Who.ANY, MACE_SWING_R, MACE_SWING_L),
    MACE_DIAG_UP(123, Pool.PICK, Who.ANY, MACE_UPPER, MACE_TOSS),
    MACE_DIAG_DOWN(124, Pool.PICK, Who.ANY, MACE_OVERHEAD),
    // Remate al suelo (mirando abajo a un derribado): lo hunde con el mazo, pisotón y la patada que lo aparta
    MACE_GROUND(125, Pool.PICK, Who.ANY, MACE_GROUND_SMASH, GROUND_STOMP, GROUND_PUNT),

    // ==== COMBOS HACIA ARRIBA: en el suelo, mirando ARRIBA (upAttackDegrees). Acaban con el lanzador de cada arma (el del mazo es MACE_UP)
    SWORD_SKY(126, Pool.PICK, Who.ANY, RISING_SLASH, THRUST, SKY_SLASH),
    FIST_SKY(127, Pool.PICK, Who.DEFAULT, UPPERCUT, PALM, SKY_UPPERCUT),
    AGILE_SKY(128, Pool.PICK, Who.AGILE, FRONT_KICK, RISING_KICK),
    AXE_SKY(129, Pool.PICK, Who.ANY, HAFT_BASH, AXE_RISING),
    PICK_SKY(130, Pool.PICK, Who.ANY, PICK_PECK, PICK_UPPER),
    SHOVEL_SKY(131, Pool.PICK, Who.ANY, SHOVEL_THRUST, SHOVEL_UPPER),
    HOE_SKY(132, Pool.PICK, Who.ANY, HOE_HOOK, HOE_UPPER),
    SHIELD_SKY(133, Pool.PICK, Who.ANY, SHIELD_EDGE, SHIELD_UPPERCUT),

    // ==== COMBOS AÉREOS: a un enemigo que está en el aire, quedándose los dos suspendidos (AirCombo y client.AirComboClient). El último golpe
    // es variable: mirando al frente, este remate, que lo despide; mirando arriba, el lanzador; mirando abajo, el que lo estrella (*_SPIKE)
    SWORD_SKYFIGHT(134, Pool.PICK, Who.ANY, SLASH_R, SLASH_L, RISING_SLASH, X_SLASH),
    FIST_SKYFIGHT(135, Pool.PICK, Who.DEFAULT, FLOW_PALM, FLOW_BACKFIST, FLOW_CRESCENT, DOUBLE_PALM),
    AGILE_SKYFIGHT(136, Pool.PICK, Who.AGILE, FRONT_KICK, ROUNDHOUSE, FRONT_KICK, AIR_SPIN_KICK),
    AXE_SKYFIGHT(137, Pool.PICK, Who.ANY, AXE_SWING_R, AXE_SWING_L, HAFT_BASH, AXE_AIR),
    PICK_SKYFIGHT(138, Pool.PICK, Who.ANY, PICK_PECK, PICK_PECK_BACK, PICK_PECK, PICK_OVERHEAD),
    SHOVEL_SKYFIGHT(139, Pool.PICK, Who.ANY, SHOVEL_SLAP, SHOVEL_THRUST, SHOVEL_SLAP, SHOVEL_SCOOP),
    HOE_SKYFIGHT(140, Pool.PICK, Who.ANY, HOE_REAP, HOE_REAP_BACK, HOE_REAP, HOE_SPIN),
    SHIELD_SKYFIGHT(141, Pool.PICK, Who.ANY, SHIELD_EDGE, SHIELD_BACKHAND, SHIELD_EDGE, SHIELD_BACKHAND),
    MACE_SKYFIGHT(142, Pool.PICK, Who.ANY, MACE_SWING_R, MACE_SWING_L, MACE_AIR),
    // El remate que estrella al enemigo contra el suelo (mirando abajo en el aire)
    SWORD_SPIKE(143, Pool.PICK, Who.ANY, OVERHEAD),
    FIST_SPIKE(144, Pool.PICK, Who.DEFAULT, HAMMER_FIST),
    AGILE_SPIKE(145, Pool.PICK, Who.AGILE, AIR_SPIN_KICK),
    AXE_SPIKE(146, Pool.PICK, Who.ANY, AXE_CHOP),
    PICK_SPIKE(147, Pool.PICK, Who.ANY, PICK_OVERHEAD),
    SHOVEL_SPIKE(148, Pool.PICK, Who.ANY, SHOVEL_SLAP),
    HOE_SPIKE(149, Pool.PICK, Who.ANY, HOE_HOOK),
    SHIELD_SPIKE(150, Pool.PICK, Who.ANY, SHIELD_BACKHAND),
    MACE_SPIKE(151, Pool.PICK, Who.ANY, MACE_AIR),
    // El remate del mazo mirando arriba: solo el lanzador (MACE_UP sigue con el bumerán; aquí el siguiente clic salta a por el enemigo)
    MACE_FINISH_UP(152, Pool.PICK, Who.ANY, MACE_UPPER),

    // ==== A MANO, EL ESTILO QUE FLUYE (opción flowingFists): lo que sale al golpear SIN guardia. Los elige el cliente (ComboPicker). El boxeo de
    // siempre queda para la guardia, y los combos de sorteo de arriba, para los mobs y para quien apague la opción
    // Río: palma, media luna y talonazo girando
    FLOW_RIVER(153, Pool.PICK, Who.ANY, FLOW_PALM, FLOW_CRESCENT, FLOW_HEEL),
    // Grulla: media luna, revés girando y patada lateral
    FLOW_CRANE(154, Pool.PICK, Who.ANY, FLOW_CRESCENT, FLOW_BACKFIST, FLOW_SIDE_KICK),
    // Loto: palma, barrido bajo y mariposa
    FLOW_LOTUS(155, Pool.PICK, Who.ANY, FLOW_PALM, LOW_SWEEP, FLOW_BUTTERFLY),
    // Viento: revés girando, palma, media luna y mariposa
    FLOW_WIND(156, Pool.PICK, Who.ANY, FLOW_BACKFIST, FLOW_PALM, FLOW_CRESCENT, FLOW_BUTTERFLY),
    // Tormenta: palma, revés girando, barrido bajo y talonazo girando
    FLOW_STORM(157, Pool.PICK, Who.ANY, FLOW_PALM, FLOW_BACKFIST, LOW_SWEEP, FLOW_HEEL),
    // Según la cámara: hacia la derecha, el revés; hacia la izquierda y en diagonal hacia arriba, la media luna; hacia abajo, el barrido bajo
    FLOW_FLICK_R(158, Pool.PICK, Who.ANY, FLOW_BACKFIST),
    FLOW_FLICK_L(159, Pool.PICK, Who.ANY, FLOW_CRESCENT),
    FLOW_DIAG_DOWN(160, Pool.PICK, Who.ANY, LOW_SWEEP),
    // ==== BOXEO (cubierto) con golpes al cuerpo
    // Abajo y arriba: jab, golpe al cuerpo y gancho
    BOX_BODY_HEAD(161, Pool.PICK, Who.ANY, JAB, BODY_SHOT, HOOK),
    // Uno-dos, al cuerpo y uppercut
    BOX_LIVER(162, Pool.PICK, Who.ANY, JAB, CROSS, BODY_SHOT, UPPERCUT),

    // ==== TRIDENTE, MAREA (sorteo): estocadas sueltas que suben la marea y un remate con el mango o de arriba abajo que la suelta en una ola (Tide)
    // Flujo: al pecho, a las piernas, a la cabeza y un barrido ancho con el mango
    TIDE_FLOW(163, Pool.DRAW, Who.ANY, TIDE_STAB, TIDE_STAB_LOW, TIDE_STAB_HIGH, TIDE_SWEEP_R),
    // Corriente: al pecho, doble, larga y el remolino
    TIDE_CURRENT(164, Pool.DRAW, Who.ANY, TIDE_STAB, TIDE_STAB_DOUBLE, TIDE_THRUST, TIDE_TWIRL),
    // Resaca: baja, alta, larga y la rompiente
    TIDE_SURGE(165, Pool.DRAW, Who.ANY, TIDE_STAB_LOW, TIDE_STAB_HIGH, TIDE_THRUST, TIDE_CRASH),
    // Los gestos (los de espada, con los golpes del tridente: ver forTrident)
    TIDE_SKY(166, Pool.PICK, Who.ANY, TIDE_STAB_HIGH, TIDE_RISE),
    TIDE_GROUND(167, Pool.PICK, Who.ANY, TIDE_GROUND_STAB, GROUND_STOMP, GROUND_PUNT),
    TIDE_IN_AIR(168, Pool.PICK, Who.ANY, TIDE_AIR),
    TIDE_RUN(169, Pool.PICK, Who.ANY, TIDE_THRUST),
    TIDE_FLICK_R(170, Pool.PICK, Who.ANY, TIDE_SWEEP_R),
    TIDE_FLICK_L(171, Pool.PICK, Who.ANY, TIDE_SWEEP_L),
    TIDE_WATER(172, Pool.PICK, Who.ANY, TIDE_STAB, TIDE_STAB_DOUBLE, TIDE_THRUST),
    TIDE_DIAG_UP(173, Pool.PICK, Who.ANY, TIDE_RISE),
    TIDE_DOWN(174, Pool.PICK, Who.ANY, TIDE_CRASH),
    TIDE_SKYFIGHT(175, Pool.PICK, Who.ANY, TIDE_STAB, TIDE_STAB_HIGH, TIDE_STAB_DOUBLE, TIDE_TWIRL),
    TIDE_SPIKE(176, Pool.PICK, Who.ANY, TIDE_AIR),
    TIDE_UP(177, Pool.PICK, Who.ANY, TIDE_RISE),
    // Cubierto: dos estocadas, sin bajar la guardia
    TIDE_GUARD(178, Pool.PICK, Who.ANY, TIDE_STAB, TIDE_THRUST),
    // Deslizándose: el tridente clavado y la patada de frente; con más clics, encadena la estocada y la rompiente
    TIDE_SLIDING(179, Pool.PICK, Who.ANY, TIDE_SLIDE, TIDE_THRUST, TIDE_CRASH),

    // Quitarse al zombi de encima: no es un combo, es la lista (cada "golpe" es el de un arma: ShakeOff)
    SHAKE_OFF(180, Pool.PICK, Who.ANY, SHAKE_SWORD, SHAKE_AXE, SHAKE_MACE, SHAKE_TRIDENT, SHAKE_PICK, SHAKE_SHOVEL, SHAKE_HOE, SHAKE_SHIELD,
            SHAKE_BOW, SHAKE_FISTS),

    // ==== EL LIBRO (el Atlas): se cierra de golpe y pega con las tapas y el canto
    // Lección: revés, canto y encima de la cabeza a dos manos
    BOOK_LESSON(181, Pool.DRAW, Who.ANY, SHIELD_BACKHAND, SHIELD_EDGE, SHIELD_CRUSH),
    // Portazo: bofetón con la tapa, revés y gancho de abajo arriba
    BOOK_SLAM(182, Pool.DRAW, Who.ANY, SHOVEL_SLAP, SHIELD_BACKHAND, SHIELD_UPPERCUT),
    // Capítulo a capítulo: canto, canto, bofetón y remate
    BOOK_CHAPTERS(183, Pool.DRAW, Who.ANY, SHIELD_EDGE, SHIELD_EDGE, SHOVEL_SLAP, SHIELD_CRUSH),
    // Silencio en la biblioteca: gancho, bofetón y revés
    BOOK_HUSH(184, Pool.DRAW, Who.ANY, SHIELD_UPPERCUT, SHOVEL_SLAP, SHIELD_BACKHAND),
    // Ida y vuelta: revés, bofetón, revés, bofetón
    BOOK_PAGES(185, Pool.DRAW, Who.ANY, SHIELD_BACKHAND, SHOVEL_SLAP, SHIELD_BACKHAND, SHOVEL_SLAP),
    // Fin: bofetón, canto y se lo TIRA. Sale muy pocas veces (Config.BOOK_THROW_CHANCE): hay que ir a recogerlo
    BOOK_THE_END(186, Pool.PICK, Who.ANY, SHOVEL_SLAP, SHIELD_EDGE, BOOK_TOSS),
    // Los golpes sueltos de los gestos: de lado, hacia abajo y hacia arriba
    BOOK_SINGLE(187, Pool.PICK, Who.ANY, SHIELD_BACKHAND),
    BOOK_DOWN(188, Pool.PICK, Who.ANY, SHIELD_CRUSH),
    BOOK_UP(189, Pool.PICK, Who.ANY, SHIELD_UPPERCUT);

    // ¿Sale al azar o lo elige el cliente por un gesto?
    public enum Pool {
        DRAW, PICK
    }

    // De qué estilo de combate a mano es (ANY = de cualquiera)
    public enum Who {
        DEFAULT, AGILE, ANY
    }

    public final int id;
    public final Pool pool;
    public final Who who;
    private final Strike[] strikes;

    Combo(int id, Pool pool, Who who, Strike... strikes) {
        this.id = id;
        this.pool = pool;
        this.who = who;
        this.strikes = strikes;
    }

    // ---- Los grupos
    private static final Set<Combo> AXE = EnumSet.of(LUMBERJACK, BONEBREAKER, AXE_WHIRLWIND, EARTHQUAKE, AXE_UP, AXE_DOWN, AXE_IN_AIR,
            AXE_DASH, AXE_RUN, AXE_FLICK_R, AXE_FLICK_L, AXE_WATER, AXE_DIAG_UP, AXE_DIAG_DOWN, AXE_GUARD, AXE_RIPOSTE, AXE_GROUND, AXE_SKY,
            AXE_SKYFIGHT, AXE_SPIKE);
    private static final Set<Combo> PICK = EnumSet.of(PICK_MINER, PICK_DRILL, PICK_SINGLE, PICK_SINGLE_DOWN, PICK_GROUND, PICK_UP, PICK_SKY,
            PICK_SKYFIGHT, PICK_SPIKE);
    private static final Set<Combo> SHOVEL = EnumSet.of(SHOVEL_DIGGER, SHOVEL_PUSHER, SHOVEL_SINGLE, SHOVEL_SINGLE_DOWN, SHOVEL_GROUND, SHOVEL_UP,
            SHOVEL_SKY, SHOVEL_SKYFIGHT, SHOVEL_SPIKE);
    private static final Set<Combo> HOE = EnumSet.of(HOE_HARVEST, HOE_REAPER, HOE_SINGLE, HOE_SINGLE_DOWN, HOE_GROUND, HOE_UP, HOE_SKY,
            HOE_SKYFIGHT, HOE_SPIKE);
    private static final Set<Combo> SHIELD_HAND = EnumSet.of(SHIELD_SMASH, SHIELD_BASHER, SHIELD_SINGLE, SHIELD_GROUND, SHIELD_UP, SHIELD_SKY,
            SHIELD_SKYFIGHT, SHIELD_SPIKE);
    private static final Set<Combo> MACE = EnumSet.of(MACE_CRUSHER, MACE_SKYFALL, MACE_QUAKE, MACE_UP, MACE_DOWN, MACE_IN_AIR, MACE_DASH,
            MACE_RUN, MACE_FLICK_R, MACE_FLICK_L, MACE_WATER, MACE_DIAG_UP, MACE_DIAG_DOWN, MACE_GROUND, MACE_SKYFIGHT, MACE_SPIKE, MACE_FINISH_UP);
    private static final Set<Combo> TIDE = EnumSet.range(TIDE_FLOW, TIDE_SLIDING);
    private static final Set<Combo> BOOK = EnumSet.range(BOOK_LESSON, BOOK_UP);
    private static final Set<Combo> SKYFIGHT = EnumSet.of(SWORD_SKYFIGHT, FIST_SKYFIGHT, AGILE_SKYFIGHT, AXE_SKYFIGHT, PICK_SKYFIGHT, SHOVEL_SKYFIGHT,
            HOE_SKYFIGHT, SHIELD_SKYFIGHT, MACE_SKYFIGHT, TIDE_SKYFIGHT);
    private static final Set<Combo> SPIKE = EnumSet.of(SWORD_SPIKE, FIST_SPIKE, AGILE_SPIKE, AXE_SPIKE, PICK_SPIKE, SHOVEL_SPIKE, HOE_SPIKE,
            SHIELD_SPIKE, MACE_SPIKE, TIDE_SPIKE);
    // Los golpes sueltos de mirar arriba
    private static final Set<Combo> UP_SINGLE = EnumSet.of(SWORD_UP, FIST_UP, AGILE_UP, AXE_UP, PICK_UP, SHOVEL_UP, HOE_UP, SHIELD_UP,
            MACE_FINISH_UP, TIDE_UP);
    // Los combos hacia arriba
    private static final Set<Combo> SKYWARD = EnumSet.of(SWORD_SKY, FIST_SKY, AGILE_SKY, AXE_SKY, PICK_SKY, SHOVEL_SKY, HOE_SKY, SHIELD_SKY,
            MACE_UP, MACE_DIAG_UP, TIDE_SKY);
    // Los combos hacia abajo (a un derribado, remates con más daño)
    private static final Set<Combo> GROUND = EnumSet.of(FIST_GROUND, AGILE_GROUND, SWORD_GROUND, AXE_GROUND, PICK_GROUND, SHOVEL_GROUND,
            HOE_GROUND, SHIELD_GROUND, MACE_GROUND, TIDE_GROUND);

    // Hacia dónde se mira en este combo: 1 arriba, -1 abajo, 0 los demás
    public int look() {
        return SKYWARD.contains(this) ? 1 : GROUND.contains(this) ? -1 : 0;
    }

    // ¿Es un combo aéreo (los dos suspendidos)? ¿Y el remate que estrella al enemigo contra el suelo?
    public boolean isSkyfight() {
        return SKYFIGHT.contains(this);
    }

    public boolean isSpike() {
        return SPIKE.contains(this);
    }

    // ¿El golpe número "step" es el remate de mirar ARRIBA, el que manda al enemigo alto para seguirlo?
    public boolean sendsUp(int step) {
        Strike strike = strike(step);
        return strike != null && strike.isLauncher() && (UP_SINGLE.contains(this) || SKYWARD.contains(this));
    }

    // Los combos aéreos y sus remates, para lo que se lleva en la mano y el estilo (con hacha, herramientas... los cambia forWeapon)
    public static Combo skyfight(Kind kind, Style style) {
        return kind == Kind.SWORD ? SWORD_SKYFIGHT : style == Style.AGILE ? AGILE_SKYFIGHT : FIST_SKYFIGHT;
    }

    public static Combo spike(Kind kind, Style style) {
        return kind == Kind.SWORD ? SWORD_SPIKE : style == Style.AGILE ? AGILE_SPIKE : FIST_SPIKE;
    }

    public boolean isMace() {
        return MACE.contains(this);
    }

    public boolean isGround() {
        return GROUND.contains(this);
    }
    // Los de boxeo (de ellos sale uno al azar al atacar cubierto a mano)
    public static final List<Combo> BOXING_COMBOS = List.of(BOX_DOUBLE_JAB, BOX_ONE_TWO_HOOK, BOX_DOUBLE_JAB_HOOK, BOX_CROSS_HOOK_CROSS,
            BOX_UPPERCUT, BOX_DOUBLE_JAB_RIGHT, BOX_BODY_HEAD, BOX_LIVER);
    // Los del estilo que fluye, y los que también le van al estilo ágil (casi todo piernas)
    public static final List<Combo> FLOW_COMBOS = List.of(FLOW_RIVER, FLOW_CRANE, FLOW_LOTUS, FLOW_WIND, FLOW_STORM);
    public static final List<Combo> AGILE_FLOW_COMBOS = List.of(LOW_SWEEPER, BACKFLIP_CHAIN, WHIRLPOOL, TORNADO_KICKS, QUICK_KICKS, FLOW_RIVER, FLOW_CRANE,
            FLOW_LOTUS);
    private static final Set<Combo> BOXING = EnumSet.copyOf(BOXING_COMBOS);
    private static final Set<Combo> WATER = EnumSet.of(WATER_FIST, WATER_AGILE, WATER_SWORD);
    private static final Set<Combo> SWORD_GUARD = EnumSet.of(GUARD_BREAK, GUARD_POMMEL, GUARD_LOW_CUT, SWORD_RIPOSTE, AXE_GUARD,
            AXE_RIPOSTE, TIDE_GUARD);
    // Los que se dan desde la guardia (sin el contraataque): de ellos sale uno al azar al atacar cubierto con la espada
    public static final List<Combo> SWORD_GUARD_OPENERS = List.of(GUARD_BREAK, GUARD_POMMEL, GUARD_LOW_CUT);
    private static final Set<Combo> SHIELD = EnumSet.of(SHIELD_BASH_SLASH, SHIELD_SANDWICH, SHIELD_UPPER_CHAIN, SHIELD_RUSH, SHIELD_GUARD,
            SHIELD_RIPOSTE);
    // Los de espada y escudo que se dan atacando normal (de ellos sale uno al azar)
    public static final List<Combo> SHIELD_MIX = List.of(SHIELD_BASH_SLASH, SHIELD_SANDWICH, SHIELD_UPPER_CHAIN);
    private static final Set<Combo> BACKFLIP_FINISHERS = EnumSet.of(BACKFLIP_FINISH_AGILE, BACKFLIP_FINISH_FIST);
    // Espada según la postura: quieto a dos manos, en movimiento a una mano (de cada lista sale uno, nunca el mismo dos veces seguidas)
    public static final List<Combo> TWO_HANDED = List.of(GREAT_CUTS, GREAT_RISING);
    public static final List<Combo> ONE_HANDED = List.of(SIDE_CUTS, SIDE_FLURRY);
    // La ESGRIMA (los combos de espada del sorteo de siempre): con el estilo según la postura, salen al atacar desde la guardia, junto a
    // los de la guardia (SWORD_GUARD_OPENERS). Dados así, el servidor no baja la guardia (ServerFists)
    public static final List<Combo> FENCING_COMBOS = List.of(SWORD_SLASHES, SWORD_CROSS, FENCING, ASCENDING, STAB_CROSS, FEINT, LUNGE_CROSS);
    private static final Set<Combo> FENCING_SET = EnumSet.copyOf(FENCING_COMBOS);

    // ¿Es un combo de esgrima (de los del sorteo de espada)?
    public boolean isFencing() {
        return FENCING_SET.contains(this);
    }

    // Todos por su número
    private static final Combo[] BY_ID;

    static {
        int max = 0;
        for (Combo combo : values()) {
            max = Math.max(max, combo.id);
        }
        BY_ID = new Combo[max + 1];
        for (Combo combo : values()) {
            if (BY_ID[combo.id] != null) {
                throw new IllegalStateException("Two combos with the id " + combo.id + ": " + BY_ID[combo.id] + " and " + combo);
            }
            BY_ID[combo.id] = combo;
        }
    }

    // El combo con este número, o null (número de otra versión del mod)
    public static Combo byId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }

    // Uno más que el número más alto (para recorrer todos los números: algunos pueden faltar)
    public static int idLimit() {
        return BY_ID.length;
    }

    public int length() {
        return strikes.length;
    }

    // El golpe número "step", o null si no tiene tantos
    public Strike strike(int step) {
        return step >= 0 && step < strikes.length ? strikes[step] : null;
    }

    public boolean isLast(int step) {
        return step == strikes.length - 1;
    }

    // Con qué se pelea en este combo (lo dice su primer golpe)
    public Kind kind() {
        return strikes[0].kind;
    }

    public Style style() {
        return who == Who.AGILE ? Style.AGILE : Style.DEFAULT;
    }

    // ¿Lo puede hacer cualquiera, sea del estilo que sea?
    public boolean isUniversal() {
        return who == Who.ANY;
    }

    // ¿Es de un solo golpe o de un gesto, que elige el cliente (no entra en el sorteo)?
    public boolean isPicked() {
        return pool == Pool.PICK;
    }

    public boolean isAxe() {
        return AXE.contains(this);
    }

    // Con qué arma es este combo (los de espada, también los de espada y escudo en la otra mano; null = a mano)
    public Weapons.Weapon weapon() {
        if (kind() != Kind.SWORD) {
            return null;
        }
        if (AXE.contains(this)) {
            return Weapons.Weapon.AXE;
        }
        if (PICK.contains(this)) {
            return Weapons.Weapon.PICKAXE;
        }
        if (SHOVEL.contains(this)) {
            return Weapons.Weapon.SHOVEL;
        }
        if (HOE.contains(this)) {
            return Weapons.Weapon.HOE;
        }
        if (SHIELD_HAND.contains(this)) {
            return Weapons.Weapon.SHIELD;
        }
        if (MACE.contains(this)) {
            return Weapons.Weapon.MACE;
        }
        if (TIDE.contains(this)) {
            return Weapons.Weapon.TRIDENT;
        }
        if (BOOK.contains(this)) {
            return Weapons.Weapon.BOOK;
        }
        return Weapons.Weapon.SWORD;
    }

    // ¿Se puede dar este combo con esta arma? El suyo y, la carga con escudo (no usa la hoja) y el barrido al cielo, con espada o hacha
    public boolean allowedWith(Weapons.Weapon held) {
        if (held == null) {
            return false;
        }
        if ((this == SHIELD_RUSH || this == SKY_SWEEP) && (held == Weapons.Weapon.SWORD || held == Weapons.Weapon.AXE)) {
            return true;
        }
        return weapon() == held;
    }

    // Con un arma que no es la espada en la mano, el combo que toca en lugar de uno de espada (los gestos tienen la suya). null = ninguno
    // propio: el cliente saca entonces uno del sorteo de esa arma
    public Combo forWeapon(Weapons.Weapon held) {
        if (held == null || held == Weapons.Weapon.SWORD || weapon() == held) {
            return this;
        }
        if (held == Weapons.Weapon.AXE) {
            Combo axe = forAxe();
            return axe.weapon() == held ? axe : null;
        }
        if (held == Weapons.Weapon.MACE) {
            return forMace();
        }
        if (held == Weapons.Weapon.TRIDENT) {
            return forTrident();
        }
        if (held == Weapons.Weapon.BOOK) {
            return switch (this) {
                case SWORD_GROUND, SWORD_SPIKE, SWORD_DOWN, SWORD_AIR, SWORD_DIAG_DOWN -> BOOK_DOWN;
                case SWORD_SKY, SWORD_UP, SWORD_DIAG_UP -> BOOK_UP;
                case SWORD_DASH, SWORD_RUN, SWORD_RUN_CUT, FLICK_SLASH_R, FLICK_SLASH_L, SHIELD_RUSH -> BOOK_SINGLE;
                // (los demás, uno de los suyos del sorteo)
                default -> null;
            };
        }
        // El remate al suelo y el lanzador de mirar arriba: los de cada herramienta y del escudo
        if (this == SWORD_GROUND) {
            return switch (held) {
                case PICKAXE -> PICK_GROUND;
                case SHOVEL -> SHOVEL_GROUND;
                case HOE -> HOE_GROUND;
                case SHIELD -> SHIELD_GROUND;
                default -> null;
            };
        }
        if (this == SWORD_SKYFIGHT) {
            return switch (held) {
                case PICKAXE -> PICK_SKYFIGHT;
                case SHOVEL -> SHOVEL_SKYFIGHT;
                case HOE -> HOE_SKYFIGHT;
                case SHIELD -> SHIELD_SKYFIGHT;
                default -> null;
            };
        }
        if (this == SWORD_SPIKE) {
            return switch (held) {
                case PICKAXE -> PICK_SPIKE;
                case SHOVEL -> SHOVEL_SPIKE;
                case HOE -> HOE_SPIKE;
                case SHIELD -> SHIELD_SPIKE;
                default -> null;
            };
        }
        if (this == SWORD_SKY) {
            return switch (held) {
                case PICKAXE -> PICK_SKY;
                case SHOVEL -> SHOVEL_SKY;
                case HOE -> HOE_SKY;
                case SHIELD -> SHIELD_SKY;
                default -> null;
            };
        }
        if (this == SWORD_UP) {
            return switch (held) {
                case PICKAXE -> PICK_UP;
                case SHOVEL -> SHOVEL_UP;
                case HOE -> HOE_UP;
                case SHIELD -> SHIELD_UP;
                default -> null;
            };
        }
        // (cada herramienta y el escudo: los gestos hacia abajo, su golpe de arriba abajo o bajo; los demás gestos, su golpe rápido)
        boolean down = this == SWORD_DOWN || this == SWORD_AIR || this == SWORD_DIAG_DOWN;
        boolean gesture = down || this == SWORD_UP || this == SWORD_DASH || this == SWORD_RUN || this == SWORD_RUN_CUT || this == FLICK_SLASH_R
                || this == FLICK_SLASH_L || this == SWORD_DIAG_UP || this == SHIELD_RUSH;
        if (!gesture) {
            return null;
        }
        return switch (held) {
            case PICKAXE -> down ? PICK_SINGLE_DOWN : PICK_SINGLE;
            case SHOVEL -> down ? SHOVEL_SINGLE_DOWN : SHOVEL_SINGLE;
            case HOE -> down ? HOE_SINGLE_DOWN : HOE_SINGLE;
            case SHIELD -> SHIELD_SINGLE;
            default -> null;
        };
    }

    public boolean isBoxing() {
        return BOXING.contains(this);
    }

    public boolean isWater() {
        return WATER.contains(this);
    }

    // ¿Es de la guardia con espada (o con hacha), o su contraataque?
    public boolean isSwordGuard() {
        return SWORD_GUARD.contains(this);
    }

    // ¿Hace falta un escudo en la otra mano?
    public boolean needsShield() {
        return SHIELD.contains(this);
    }

    // ¿Se hace cubierto (la guardia no se baja en el servidor)?
    public boolean keepsGuard() {
        return isBoxing() || isSwordGuard() || this == SHIELD_GUARD || this == SHIELD_RIPOSTE;
    }

    public boolean isBackflipFinisher() {
        return BACKFLIP_FINISHERS.contains(this);
    }

    // Con el hacha en la mano, el combo que toca en lugar de uno de espada: los gestos (mirar arriba o abajo, en el aire, tras correr, mover
    // la cámara, nadar, en diagonal, cubierto) tienen su versión de hacha
    public Combo forAxe() {
        return switch (this) {
            case SWORD_UP -> AXE_UP;
            case SWORD_SKY -> AXE_SKY;
            case SWORD_SKYFIGHT -> AXE_SKYFIGHT;
            case SWORD_SPIKE -> AXE_SPIKE;
            case SWORD_DOWN -> AXE_DOWN;
            case SWORD_GROUND -> AXE_GROUND;
            case SWORD_AIR -> AXE_IN_AIR;
            case SWORD_DASH -> AXE_DASH;
            case SWORD_RUN -> AXE_RUN;
            case FLICK_SLASH_R -> AXE_FLICK_R;
            case FLICK_SLASH_L -> AXE_FLICK_L;
            case WATER_SWORD -> AXE_WATER;
            case SWORD_DIAG_UP -> AXE_DIAG_UP;
            case SWORD_DIAG_DOWN -> AXE_DIAG_DOWN;
            case GUARD_BREAK, GUARD_POMMEL, GUARD_LOW_CUT, SHIELD_GUARD -> AXE_GUARD;
            case SWORD_RIPOSTE, SHIELD_RIPOSTE -> AXE_RIPOSTE;
            // (los combos de espada del sorteo, por si llegara alguno)
            case SWORD_SLASHES, STAB_CROSS -> LUMBERJACK;
            case SWORD_CROSS, FEINT -> BONEBREAKER;
            case FENCING, LUNGE_CROSS -> AXE_WHIRLWIND;
            case ASCENDING -> EARTHQUAKE;
            default -> this;
        };
    }

    // Con el MAZO en la mano, el combo que toca en lugar de uno de espada (null = ninguno propio: sale uno del sorteo del mazo)
    public Combo forMace() {
        return switch (this) {
            case SWORD_UP, SWORD_SKY -> MACE_UP;
            case SWORD_SKYFIGHT -> MACE_SKYFIGHT;
            case SWORD_SPIKE -> MACE_SPIKE;
            case SWORD_DOWN -> MACE_DOWN;
            case SWORD_GROUND -> MACE_GROUND;
            case SWORD_AIR -> MACE_IN_AIR;
            case SWORD_DASH -> MACE_DASH;
            case SWORD_RUN, SWORD_RUN_CUT, SHIELD_RUSH -> MACE_RUN;
            case FLICK_SLASH_R -> MACE_FLICK_R;
            case FLICK_SLASH_L -> MACE_FLICK_L;
            case WATER_SWORD -> MACE_WATER;
            case SWORD_DIAG_UP -> MACE_DIAG_UP;
            case SWORD_DIAG_DOWN -> MACE_DIAG_DOWN;
            default -> isMace() ? this : null;
        };
    }

    // Con el TRIDENTE en la mano, el combo que toca en lugar de uno de espada (null = uno del sorteo del tridente)
    public Combo forTrident() {
        return switch (this) {
            case SWORD_UP -> TIDE_UP;
            case SWORD_SKY -> TIDE_SKY;
            case SWORD_SKYFIGHT -> TIDE_SKYFIGHT;
            case SWORD_SPIKE -> TIDE_SPIKE;
            case SWORD_DOWN, SWORD_DIAG_DOWN -> TIDE_DOWN;
            case SWORD_GROUND -> TIDE_GROUND;
            case SWORD_AIR -> TIDE_IN_AIR;
            case FLICK_SLASH_L -> TIDE_FLICK_L;
            case SWORD_DASH, SWORD_RUN, SWORD_RUN_CUT, SHIELD_RUSH -> TIDE_RUN;
            case FLICK_SLASH_R -> TIDE_FLICK_R;
            case WATER_SWORD -> TIDE_WATER;
            case SWORD_DIAG_UP -> TIDE_DIAG_UP;
            case GUARD_BREAK, GUARD_POMMEL, GUARD_LOW_CUT, SHIELD_GUARD, SWORD_RIPOSTE, SHIELD_RIPOSTE -> TIDE_GUARD;
            default -> TIDE.contains(this) ? this : null;
        };
    }

    // El golpe suelto hacia arriba (direction = 1) o hacia abajo (-1) para lo que se lleva en la mano y el estilo
    public static Combo directional(Kind kind, Style style, int direction) {
        if (kind == Kind.SWORD) {
            return direction > 0 ? SWORD_UP : SWORD_DOWN;
        }
        if (style == Style.AGILE) {
            return direction > 0 ? AGILE_UP : AGILE_DOWN;
        }
        return direction > 0 ? FIST_UP : FIST_DOWN;
    }

    // El combo hacia arriba para lo que se lleva en la mano y el estilo
    public static Combo skyward(Kind kind, Style style) {
        if (kind == Kind.SWORD) {
            return SWORD_SKY;
        }
        return style == Style.AGILE ? AGILE_SKY : FIST_SKY;
    }

    // El combo hacia abajo (remates si el enemigo está derribado) para lo que se lleva en la mano y el estilo. Con hacha, herramientas o escudo, el
    // cliente lo cambia luego por el suyo (forAxe / forWeapon), como los demás gestos de espada
    public static Combo ground(Kind kind, Style style) {
        if (kind == Kind.SWORD) {
            return SWORD_GROUND;
        }
        return style == Style.AGILE ? AGILE_GROUND : FIST_GROUND;
    }

    // El golpe en diagonal (direction = 1 hacia arriba, -1 hacia abajo) para lo que se lleva en la mano y el estilo
    public static Combo diagonal(Kind kind, Style style, int direction) {
        if (kind == Kind.SWORD) {
            return direction > 0 ? SWORD_DIAG_UP : SWORD_DIAG_DOWN;
        }
        if (style == Style.AGILE) {
            return direction > 0 ? AGILE_DIAG_UP : AGILE_DIAG_DOWN;
        }
        return direction > 0 ? FIST_DIAG_UP : FIST_DIAG_DOWN;
    }

    // Uno al azar de la lista, nunca el mismo que el anterior (si sale el mismo, se toma el siguiente de la lista)
    public static Combo pickAvoiding(List<Combo> list, int previousId, java.util.Random random) {
        int next = random.nextInt(list.size());
        if (list.get(next).id == previousId) {
            next = (next + 1) % list.size();
        }
        return list.get(next);
    }

    // Los combos del sorteo para lo que se lleva en la mano: a mano, los del estilo; con espada (axe = false) o con hacha (axe = true), los
    // de cada una. En orden de número
    public static List<Combo> drawable(Kind kind, Style style, boolean axe) {
        if (kind == Kind.SWORD) {
            return drawable(axe ? Weapons.Weapon.AXE : Weapons.Weapon.SWORD);
        }
        List<Combo> result = new ArrayList<>();
        for (Combo combo : BY_ID) {
            if (combo != null && combo.pool == Pool.DRAW && combo.kind() == kind && combo.style() == style) {
                result.add(combo);
            }
        }
        return result;
    }

    // Los combos del sorteo de un arma (espada, hacha, pico, pala, azada o escudo en la mano), en orden de número
    public static List<Combo> drawable(Weapons.Weapon weapon) {
        List<Combo> result = new ArrayList<>();
        for (Combo combo : BY_ID) {
            if (combo != null && combo.pool == Pool.DRAW && combo.kind() == Kind.SWORD && combo.weapon() == weapon) {
                result.add(combo);
            }
        }
        return result;
    }
}
