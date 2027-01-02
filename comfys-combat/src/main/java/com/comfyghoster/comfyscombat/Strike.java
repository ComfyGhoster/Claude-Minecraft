package com.comfyghoster.comfyscombat;

// Cada golpe del combate cuerpo a cuerpo (a mano y con espada). Lo usan el cliente (cuándo se puede encadenar el siguiente) y
// el servidor (cuándo golpea y cómo). Tiempos en ticks (20 = 1 segundo):
// - length: lo que dura su animación
// - impact: en qué tick de la animación llega el golpe (el servidor golpea entonces). Si hay varios impactos (el remate de
//   esgrima, el tajo en cruz), es el último
// - power: qué daño y aturdimiento usa (golpe normal, final de combo, patada, tajo de espada...)
// - knockback: empujón (0,4 = el de un golpe normal de Minecraft)
// - lift: impulso hacia arriba (la patada usa el de la configuración)
// - wide: si alcanza a todos los que estén justo delante (si no, solo al enemigo al que se apunta)
// - impacts / angles: (espada) los ticks de cada impacto y hacia dónde va cada uno, en grados a la izquierda de donde se mira
// - reachBonus: (espada) alcance extra, para las estocadas
public enum Strike {
    JAB(6, 2, Power.NORMAL, 0.3f, 0.0f, false),
    CROSS(7, 3, Power.NORMAL, 0.3f, 0.0f, false),
    HOOK(10, 4, Power.FINISHER, 0.9f, 0.0f, true),
    RIGHT_HOOK(7, 3, Power.NORMAL, 0.3f, 0.0f, false),
    UPPERCUT(11, 5, Power.FINISHER, 0.4f, 0.45f, true),
    ELBOW(8, 4, Power.NORMAL, 0.35f, 0.0f, false),
    DOUBLE_PALM(11, 5, Power.FINISHER, 1.3f, 0.1f, true),
    PALM(7, 3, Power.NORMAL, 0.4f, 0.0f, false),
    RISING_KICK(16, 6, Power.KICK, 0.2f, 0.0f, true),
    // Golpes sueltos (no forman parte de los combos): el martillazo en el aire (los dos puños juntos de arriba abajo) y la
    // patada voladora al golpear corriendo (los dos pies por delante)
    AIR_SMASH(9, 4, Power.AIR_SMASH, 0.5f, 0.0f, false),
    DROPKICK(12, 4, Power.DROPKICK, 1.1f, 0.1f, true),

    // ---- Espadas
    // Tajo de derecha a izquierda y revés de izquierda a derecha: barren a los de delante
    SLASH_R(8, 3, Power.SLASH, 0.35f, 0.0f, true),
    SLASH_L(8, 3, Power.SLASH, 0.35f, 0.0f, true),
    // Tajo desde arriba: remate fuerte a un enemigo
    OVERHEAD(12, 5, Power.HEAVY, 0.9f, 0.0f, false),
    // Tajo ascendente desde abajo: levanta un poco
    RISING_SLASH(10, 4, Power.HEAVY, 0.3f, 0.4f, false),
    // Estocadas de esgrima: más alcance, a un solo enemigo
    THRUST(7, 3, Power.STAB, 0.3f, 0.0f, false, new int[] { 3 }, new int[] { 0 }, 0.6),
    LUNGE_STAB(9, 4, Power.STAB, 0.5f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 0.9),
    // Dos tajos seguidos, de un lado y de vuelta
    X_SLASH(14, 7, Power.HEAVY, 0.9f, 0.0f, true, new int[] { 3, 7 }, new int[] { 0, 0 }, 0.0),
    // Ráfaga de esgrima: 6 estocadas muy rápidas en abanico (en V) delante; cada una alcanza a los de su dirección
    FLURRY(16, 12, Power.FLURRY, 0.1f, 0.0f, true, new int[] { 2, 4, 6, 8, 10, 12 }, new int[] { -38, 38, -18, 20, -6, 0 }, 0.5),
    // Estocada al caer de un salto corriendo con la espada (como Link en Ocarina of Time): recta, estrecha y más larga que una
    // estocada normal; golpea a todos los que estén en línea delante. No va en ningún combo: la lanza JumpStabController
    // (22 ticks: el impacto es en el 2, al tocar el suelo; luego se queda tumbado y se levanta)
    JUMP_STAB(22, 2, Power.LEAP, 0.9f, 0.0f, true, new int[] { 2 }, new int[] { 0 }, 1.7),

    // ---- Estilo ÁGIL (a mano, con las piernas; lo usa quien tenga ese estilo, p. ej. el elfo de Comfy's Tales)
    // Patada frontal recta
    FRONT_KICK(8, 3, Power.NORMAL, 0.45f, 0.0f, false),
    // Patada circular: la pierna barre de lado a lado delante del cuerpo
    ROUNDHOUSE(9, 4, Power.NORMAL, 0.6f, 0.0f, true),
    // Barrido bajo: se agacha y la pierna barre por el suelo; tira a los de delante
    LOW_SWEEP(10, 4, Power.NORMAL, 0.25f, 0.0f, true),
    // Barrido giratorio (remate): una vuelta entera con la pierna estirada, golpea a todos los de alrededor delante
    SPIN_SWEEP(13, 5, Power.FINISHER, 1.0f, 0.0f, true),
    // Patada de voltereta atrás: patada hacia arriba que levanta al enemigo (impacto 1) y, ya en el aire, barrido de pierna hacia
    // delante al caer (impacto 2)
    BACKFLIP_KICK(22, 14, Power.KICK, 0.3f, 0.0f, true, new int[] { 7, 14 }, new int[] { 0, 0 }, 0.4),
    // Golpe en el aire de este estilo: lo mismo que el martillazo (misma mecánica y rebote) pero con las dos piernas
    AIR_STOMP(9, 4, Power.AIR_SMASH, 0.5f, 0.0f, false),
    // Golpe en el aire de este estilo cuando NO se cae desde suficiente altura para el martillazo: la patada giratoria (una vuelta
    // entera) pero que solo golpea a los de delante (no en radio), sin rebote. Va como un combo de un solo golpe (Combo.AGILE_AIR_KICK)
    AIR_SPIN_KICK(11, 7, Power.NORMAL, 0.6f, 0.0f, true),

    // ---- Golpes según hacia dónde se mira y en el aire (cada uno es un combo de un solo golpe que elige el cliente: nunca
    // salen al azar). Con el estilo ágil, hacia arriba es la patada alta (RISING_KICK) y hacia abajo el barrido bajo (LOW_SWEEP)
    // Espada mirando ARRIBA: tajo vertical hacia el cielo; alcanza lo que está por encima y lo lanza por los aires
    SKY_SLASH(12, 5, Power.HEAVY, 0.3f, 0.6f, true, new int[] { 5 }, new int[] { 0 }, 0.3),
    // Espada mirando ABAJO: tajo con las dos manos de arriba abajo hasta el suelo; a lo que está bajo (más daño a los pequeños)
    GROUND_SLASH(12, 5, Power.HEAVY, 0.45f, 0.0f, true),
    // Espada en el AIRE: tajo en diagonal, de abajo a la izquierda hasta arriba a la derecha (en vez del combo)
    AIR_SLASH(9, 4, Power.SLASH, 0.35f, 0.0f, true),
    // Espada en el aire mirando ABAJO: estocada en picado. Cae clavando la espada; el golpe llega al tocar el suelo (o lo que
    // haya debajo) y, si acierta, rebota. La longitud es la de la animación al caer
    PLUNGE(10, 1, Power.LEAP, 0.6f, 0.0f, true),
    // A mano mirando ARRIBA: uppercut saltando, con el brazo estirado hacia el cielo; lanza por los aires
    SKY_UPPERCUT(12, 5, Power.FINISHER, 0.3f, 0.6f, true),
    // A mano mirando ABAJO: martillo con los dos puños contra el suelo (más daño a los pequeños)
    HAMMER_FIST(12, 5, Power.FINISHER, 0.4f, 0.0f, true),
    // Espada tras CORRER un rato (sprintAttackSeconds) y golpear en el suelo: barrido horizontal de izquierda a derecha con un
    // dash hacia delante. Sirve para abrir camino: empuja fuerte a los de delante (y hacia el lado al que va el barrido). Es un
    // golpe a media altura: a los mobs pequeños o a los que están en el suelo casi no les llega (StrikeShape)
    DASH_SLASH(12, 5, Power.SLASH, 1.4f, 0.1f, true),
    // Atacando mientras se desliza (Comfy's Movements): barrida de patada baja con un alcance algo mayor que el normal; golpea y empuja
    // lejos a varios enemigos a la vez
    SLIDE_KICK(12, 4, Power.FINISHER, 1.3f, 0.05f, true),
    // Atacando tras el doble salto: las dos piernas juntas y estiradas salen disparadas en diagonal hacia abajo y hacia delante; si
    // acierta, rebota (como el martillazo)
    DIVE_KICK(14, 6, Power.DROPKICK, 1.0f, 0.0f, true),
    // Espada (o hacha) en el AIRE tras saltar, mirando bastante ARRIBA: barrido hacia el cielo con un solo brazo (el otro abierto al
    // costado y las piernas abiertas en estrella). Alcanza más alto que nada (voladores, enemigos en pleno salto), los lanza hacia
    // arriba y al jugador le da un pequeño impulso hacia arriba. Uno por salto. Lo lanza AirRisingController (Combo.SKY_SWEEP)
    AIR_RISING(14, 5, Power.HEAVY, 0.25f, 0.55f, true, new int[] { 5 }, new int[] { 0 }, 0.7),

    // ---- DESDE LA GUARDIA CON ESPADA (Combo.GUARD_BREAK...SWORD_RIPOSTE): se dan cubierto con la espada (clic derecho mantenido + clic izquierdo)
    // Estocada rápida desde la guardia: la espada sale recta del pecho, sin abrirse
    GUARD_THRUST(6, 2, Power.STAB, 0.35f, 0.0f, false, new int[] { 2 }, new int[] { 0 }, 0.55),
    // Rompeguardias: tajo ascendente corto y seco que levanta el arma o el escudo del rival (le quita la guardia un rato)
    GUARD_BREAKER(10, 4, Power.HEAVY, 0.45f, 0.3f, false),
    // Golpe de pomo: un golpe corto con la empuñadura que empuja lejos
    POMMEL_STRIKE(7, 3, Power.SLASH, 1.15f, 0.05f, false),
    // Corte bajo: barrido a las piernas, agachado
    LOW_CUT(9, 4, Power.SLASH, 0.35f, 0.0f, true),
    // Contraataque (riposte): tras bloquear un golpe, una estocada de castigo (más daño y aturde si llega a tiempo)
    RIPOSTE(8, 3, Power.HEAVY, 0.7f, 0.0f, false, new int[] { 3 }, new int[] { 0 }, 0.45),

    // ---- CON ESCUDO en la otra mano (Combo.SHIELD_*): golpes con el escudo, poco daño pero MUCHO EMPUJE (ver isShield)
    // Golpe de escudo de frente
    SHIELD_BASH_HIT(9, 4, Power.HEAVY, 1.9f, 0.12f, false),
    // Carga con el escudo corriendo: se lanza con el escudo por delante y arrolla a los de delante
    SHIELD_CHARGE(14, 6, Power.HEAVY, 2.4f, 0.15f, true),
    // Escudo hacia arriba: golpe ascendente con el canto que levanta
    SHIELD_UPPER(10, 4, Power.HEAVY, 1.2f, 0.45f, false),

    // ---- ESPADA SEGÚN LA POSTURA (clic izquierdo sin guardia, opción swordStanceStyle; Combo.GREAT_CUTS...SWORD_RUN_CUT). La esgrima de
    // antes queda para los ataques desde la guardia. OJO: van ANTES del hacha (isAxe) y son un número PAR de golpes (el lado de cada golpe
    // en DuelClient sale de si su número es par o impar: así los del hacha no cambian de lado)
    // Quieto, a DOS MANOS: tajos anchos y pesados. Diagonal descendente (de arriba a la derecha hasta abajo a la izquierda)
    TWO_HAND_DIAGONAL(10, 4, Power.SLASH, 0.5f, 0.0f, true),
    // Barrido horizontal de vuelta (de izquierda a derecha, a la altura del pecho)
    TWO_HAND_SWEEP(10, 4, Power.SLASH, 0.55f, 0.0f, true),
    // Remate vertical: sube la espada por encima de la cabeza y la deja caer con todo el peso (rompe el equilibrio: aturde como un remate)
    TWO_HAND_CLEAVE(13, 6, Power.HEAVY, 1.0f, 0.0f, false),
    // Remate ascendente: desde abajo a la derecha hasta arriba, levantando al enemigo
    TWO_HAND_RISING(11, 5, Power.HEAVY, 0.3f, 0.4f, false),
    // En movimiento, a UNA MANO: cortes rápidos que salen del costado. De fuera a dentro (de la derecha hacia el centro)
    QUICK_CUT_IN(6, 2, Power.SLASH, 0.25f, 0.0f, true),
    // Revés rápido (de dentro a fuera, vuelve al costado)
    QUICK_CUT_OUT(6, 2, Power.SLASH, 0.25f, 0.0f, true),
    // Remate a una mano: la espada sube desde el costado en diagonal, con un pequeño salto del cuerpo
    QUICK_RISE(8, 3, Power.SLASH, 0.35f, 0.25f, false),
    // Corriendo: tajo al pasar, desde la cadera (de abajo atrás hasta delante arriba), con el impulso de la carrera
    RUNNING_CUT(9, 4, Power.SLASH, 0.6f, 0.0f, true),

    // ---- HACHA (Combo.LUMBERJACK...AXE_RIPOSTE): golpes más LENTOS y más FUERTES que los de espada (más empuje, más pausa de impacto, rompen guardias).
    // Todos los golpes de hacha van desde AXE_SWING_R hasta el final: NO añadir golpes de otra cosa detrás (ver isAxe)
    // Hachazo de derecha a izquierda y de vuelta: barridos anchos y pesados, con el cuerpo entero
    AXE_SWING_R(13, 6, Power.SLASH, 0.75f, 0.0f, true),
    AXE_SWING_L(13, 6, Power.SLASH, 0.75f, 0.0f, true),
    // Hachazo vertical: sube el hacha con las dos manos por encima de la cabeza y la deja caer con todo el peso; rompe la guardia
    AXE_CHOP(18, 9, Power.HEAVY, 1.25f, 0.0f, false),
    // Hachazo ascendente: desde abajo, con las dos manos; lanza por los aires
    AXE_RISING(16, 8, Power.HEAVY, 0.4f, 0.62f, false),
    // Torbellino: una vuelta entera con el hacha estirada; dos impactos (al empezar y al cerrar la vuelta) a todos los de delante
    AXE_WHIRL(22, 12, Power.HEAVY, 1.4f, 0.1f, true, new int[] { 6, 12 }, new int[] { 0, 0 }, 0.3),
    // Golpe al suelo: salta un poco y clava el hacha en el suelo; la onda alcanza a los de alrededor delante y los levanta un poco
    AXE_SMASH(20, 10, Power.HEAVY, 0.9f, 0.32f, true),
    // Hachazo en el aire: en diagonal hacia abajo
    AXE_AIR(14, 6, Power.SLASH, 0.55f, 0.0f, true),
    // Hachazo corto: rápido, recto al frente de arriba abajo (antes, un golpe con el mango: de ahí el nombre); empuja y rompe la guardia (abre al enemigo para el hachazo)
    HAFT_BASH(9, 4, Power.SLASH, 1.2f, 0.05f, false),
    // Hachazo con salto tras correr: salta hacia delante con el hacha en alto y cae partiendo lo que haya delante
    AXE_LEAP(20, 10, Power.HEAVY, 1.15f, 0.0f, true, new int[] { 10 }, new int[] { 0 }, 0.9),

    // ---- PICO (Combo.PICK_*): golpes con la PUNTA, secos y cortos; el remate la clava y la arranca. Daño según el del pico (menos que la
    // espada). OJO: los golpes nuevos van siempre AL FINAL (después del hacha): así no cambia el número de ninguno de antes
    // Picotazo: la punta baja en arco corto desde el hombro hasta el pecho del enemigo
    PICK_PECK(10, 4, Power.SLASH, 0.35f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 0.3),
    // Picotazo de vuelta: el mismo arco cruzado, desde el otro lado
    PICK_PECK_BACK(10, 4, Power.SLASH, 0.35f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 0.3),
    // De arriba abajo: el pico sube por detrás de la cabeza con las dos manos y cae de punta; rompe la guardia
    PICK_OVERHEAD(14, 7, Power.HEAVY, 0.9f, 0.0f, false),
    // Remate: CLAVA el pico (impacto 1) y lo ARRANCA tirando hacia sí (impacto 2: acerca al enemigo y lo levanta un poco)
    PICK_IMPALE(22, 7, Power.HEAVY, 0.4f, 0.0f, false, new int[] { 7, 15 }, new int[] { 0, 0 }, 0.2),

    // ---- PALA (Combo.SHOVEL_*): golpes de PLANO que empujan mucho; el remate es una palada que lanza tierra
    // Paletazo: la pala de plano, de lado, como una raqueta
    SHOVEL_SLAP(11, 5, Power.SLASH, 0.8f, 0.05f, true),
    // Barrido bajo: agachado, la pala barre a ras de suelo (más daño a los pequeños)
    SHOVEL_SWEEP(12, 5, Power.SLASH, 0.5f, 0.0f, true),
    // Empujón con la punta: recto al frente, con el cuerpo detrás
    SHOVEL_THRUST(10, 4, Power.STAB, 1.0f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 0.5),
    // Palada: la clava en el suelo delante y la levanta de golpe lanzando tierra (partículas del bloque) y empujando lejos
    SHOVEL_SCOOP(19, 9, Power.HEAVY, 1.5f, 0.3f, true),

    // ---- AZADA (Combo.HOE_*): tajos CURVOS como una guadaña; engancha y atrae; el remate es una vuelta entera
    // Siega: de fuera a dentro, en arco, con la hoja por delante
    HOE_REAP(11, 5, Power.SLASH, 0.3f, 0.0f, true),
    // Siega de vuelta: de dentro a fuera
    HOE_REAP_BACK(11, 5, Power.SLASH, 0.3f, 0.0f, true),
    // Gancho: barre por delante y tira hacia sí: acerca a los enganchados (sin empujarlos)
    HOE_HOOK(14, 7, Power.SLASH, 0.0f, 0.0f, true),
    // Remate giratorio: una vuelta entera con la azada estirada; dos impactos (al empezar y al cerrar la vuelta)
    HOE_SPIN(20, 11, Power.HEAVY, 1.1f, 0.12f, true, new int[] { 6, 11 }, new int[] { 0, 0 }, 0.4),

    // ---- ESCUDO EN LA MANO PRINCIPAL (Combo.SHIELD_SMASH...): golpes con el canto, poco daño y mucho empuje; rompen la guardia
    // Empujón de canto: el escudo sale de frente con el hombro detrás
    SHIELD_EDGE(10, 4, Power.HEAVY, 1.7f, 0.1f, false),
    // Revés con el canto: el escudo barre de vuelta, cruzado
    SHIELD_BACKHAND(11, 5, Power.HEAVY, 1.2f, 0.05f, false),
    // LA PUERTA: lo agarra con las dos manos, lo sube por encima de la cabeza y lo estampa contra la cabeza del enemigo. El escudo se
    // astilla (partículas y crujido de madera), el enemigo queda lento y mareado; el escudo pierde durabilidad y no bloquea un rato
    SHIELD_DOOR(26, 13, Power.HEAVY, 0.5f, 0.0f, false),

    // ---- REMATES AL SUELO (mirando ABAJO a un enemigo DERRIBADO o tirado: Combo.*_GROUND) y LANZADORES de las herramientas (mirando ARRIBA).
    // OJO: van AL FINAL, así no cambia el número de ninguno de antes (viajan por la red). Los de pico, pala, azada, hacha y escudo se
    // apuntan a mano en isPick, isShovel, isHoe, isAxe e isShieldHand (sus rangos de antes no los cubren)
    // Patadas y pisotones: son de PIERNA (valen con cualquier cosa en la mano, con su daño de patada; ver isGroundKick)
    // Pisotón: levanta mucho la rodilla y baja el pie con todo el peso sobre el que está en el suelo
    GROUND_STOMP(11, 5, Power.FINISHER, 0.15f, 0.0f, false),
    // Puntapié bajo: la punta del pie al enemigo tirado (o a las espinillas del que está de pie)
    GROUND_TOE_KICK(9, 4, Power.NORMAL, 0.7f, 0.04f, false),
    // Patada que aparta: la pierna se recoge y sale de plano a ras de suelo; hace rodar y aleja al tirado
    GROUND_PUNT(12, 5, Power.FINISHER, 1.5f, 0.12f, false),
    // Doble pisotón saltando: un saltito y los dos pies caen juntos dos veces
    JUMP_STOMP(16, 12, Power.FINISHER, 0.2f, 0.0f, false, new int[] { 6, 12 }, new int[] { 0, 0 }, 0.0),
    // Puñetazo al suelo: hinca una rodilla y clava el puño en el enemigo tirado
    GROUND_POUND(12, 6, Power.FINISHER, 0.3f, 0.0f, false),
    // Espada: estocada hacia abajo con las dos manos en la empuñadura, la punta al suelo
    GROUND_STAB(13, 6, Power.HEAVY, 0.2f, 0.0f, false, new int[] { 6 }, new int[] { 0 }, 0.2),
    // Hacha: hachazo vertical al suelo, por encima de la cabeza y con todo el peso
    AXE_GROUND_CHOP(17, 9, Power.HEAVY, 0.4f, 0.0f, false),
    // Pico: lo clava de punta en el suelo, sobre el tirado
    PICK_GROUND_STRIKE(14, 7, Power.HEAVY, 0.3f, 0.0f, false),
    // Pala: la hinca a ras de suelo bajo el tirado y la levanta lanzando tierra
    SHOVEL_GROUND_SCOOP(16, 7, Power.HEAVY, 1.2f, 0.22f, true),
    // Azada: azadazo de arriba abajo, la hoja curva clavándose en el suelo
    HOE_GROUND_STRIKE(14, 7, Power.HEAVY, 0.3f, 0.0f, false),
    // Escudo en la mano: lo sube con las dos manos y lo deja caer de canto, aplastando
    SHIELD_CRUSH(16, 8, Power.HEAVY, 0.3f, 0.0f, false),
    // Lanzadores de las herramientas (mirando arriba): golpe ascendente que levanta al enemigo para seguir el combo en el aire
    PICK_UPPER(12, 5, Power.HEAVY, 0.3f, 0.55f, false),
    SHOVEL_UPPER(13, 6, Power.HEAVY, 0.4f, 0.6f, true),
    HOE_UPPER(12, 5, Power.HEAVY, 0.3f, 0.55f, true),
    SHIELD_UPPERCUT(11, 5, Power.HEAVY, 0.8f, 0.55f, false),

    // ---- MAZO (Combo.MACE_*): los golpes MÁS PESADOS de todos, a dos manos. Preparación larga (se carga el peso del mazo), golpe que sigue
    // de largo con todo el cuerpo y vuelta lenta. Los fuertes DERRIBAN (isMaceKnockdown). OJO: van AL FINAL (sus números viajan por la red)
    // Mazazo de lado (de derecha a izquierda y de vuelta): barridos anchos que empujan mucho
    MACE_SWING_R(15, 7, Power.SLASH, 0.7f, 0.0f, true),
    MACE_SWING_L(15, 7, Power.SLASH, 0.7f, 0.0f, true),
    // Mazazo vertical: el mazo sube con las dos manos muy por detrás de la cabeza y cae con todo el peso; DERRIBA y rompe la guardia
    MACE_OVERHEAD(20, 10, Power.HEAVY, 0.5f, 0.0f, false),
    // El LANZADOR: agachado, el mazo abajo y atrás, y lo sube de golpe por delante: manda al enemigo MUY alto (para el remate bumerán)
    MACE_UPPER(17, 8, Power.HEAVY, 0.25f, 1.05f, false),
    // Golpe al suelo: salta un poco con el mazo en alto y lo hunde en el suelo delante; la onda alcanza a los de delante y los DERRIBA
    MACE_SLAM(20, 10, Power.HEAVY, 0.8f, 0.3f, true),
    // En el aire (sin caer lo bastante para el golpe aplastante de Minecraft): mazazo en diagonal hacia abajo
    MACE_AIR(14, 6, Power.SLASH, 0.6f, 0.0f, true),
    // Remate al suelo (mirando abajo a un derribado): por encima de la cabeza y abajo, hundiéndolo contra el suelo
    MACE_GROUND_SMASH(18, 9, Power.HEAVY, 0.3f, 0.0f, false),
    // El remate BUMERÁN: lanza el mazo girando al enemigo que está en el aire (sale en el tick 7), lo golpea y vuelve a las manos (lo recoge
    // en el 24). El golpe llega cuando el mazo le alcanza (MaceToss), no en "impact"
    MACE_TOSS(30, 7, Power.HEAVY, 0.4f, 0.0f, false),

    // ---- A MANO, EL ESTILO QUE FLUYE (Combo.FLOW_*; client.FlowAnimations): los golpes sin guardia. Palmas, vueltas enteras y patadas altas; el
    // boxeo queda para la guardia
    // Palma en espiral con zancada
    FLOW_PALM(8, 3, Power.NORMAL, 0.4f, 0.0f, false),
    // Revés con el puño tras una vuelta entera: barre a los de delante
    FLOW_BACKFIST(11, 5, Power.NORMAL, 0.5f, 0.0f, true),
    // Patada de media luna, por delante de la cara
    FLOW_CRESCENT(10, 4, Power.NORMAL, 0.45f, 0.0f, true),
    // Remates: la patada lateral que aparta, el talonazo girando y la mariposa (en el aire, a todos los de delante)
    FLOW_SIDE_KICK(12, 5, Power.FINISHER, 1.4f, 0.05f, false),
    FLOW_HEEL(13, 7, Power.FINISHER, 1.0f, 0.0f, true),
    FLOW_BUTTERFLY(15, 8, Power.FINISHER, 0.9f, 0.2f, true),
    // ---- BOXEO: el golpe al cuerpo, agachándose de lado (Combo.BOX_*; client.BoxingAnimations)
    BODY_SHOT(8, 4, Power.NORMAL, 0.25f, 0.0f, false),

    // ---- TRIDENTE, el estilo MAREA (Combo.TIDE_*; client.TideAnimations): golpes largos que fluyen uno en otro como el agua, con las dos manos en el
    // asta. Cada acierto sube la marea y el remate la suelta en una ola (Tide). Llegan algo más lejos que la espada
    // Barridos: el asta cruza por delante de lado a lado, como una ola que va y que vuelve
    TIDE_SWEEP_R(13, 6, Power.SLASH, 0.18f, 0.0f, true, new int[] { 6 }, new int[] { 0 }, 0.6),
    TIDE_SWEEP_L(13, 6, Power.SLASH, 0.18f, 0.0f, true, new int[] { 6 }, new int[] { 0 }, 0.6),
    // Estocada larga: la punta sale recta, con todo el cuerpo detrás
    TIDE_THRUST(11, 5, Power.STAB, 0.3f, 0.0f, false, new int[] { 5 }, new int[] { 0 }, 1.4),
    // Remolino: una vuelta entera con el tridente abierto; dos impactos
    TIDE_TWIRL(19, 12, Power.SLASH, 0.22f, 0.0f, true, new int[] { 7, 12 }, new int[] { 0, 0 }, 0.6),
    // Marejada: de abajo arriba, lanza por los aires
    TIDE_RISE(14, 7, Power.HEAVY, 0.3f, 0.6f, true, new int[] { 7 }, new int[] { 0 }, 0.6),
    // ROMPIENTE, el remate: sube el tridente y lo estrella contra el suelo; de ahí sale la ola
    TIDE_CRASH(21, 11, Power.HEAVY, 0.7f, 0.1f, true, new int[] { 11 }, new int[] { 0 }, 0.4),
    // Mirando abajo a un derribado: lo clava
    TIDE_GROUND_STAB(15, 7, Power.HEAVY, 0.2f, 0.0f, false),
    // En el aire: cae en diagonal
    TIDE_AIR(12, 5, Power.SLASH, 0.5f, 0.0f, true, new int[] { 5 }, new int[] { 0 }, 0.5),
    // Deslizándose: clava las puntas en el suelo delante y, agarrado al asta, patea de frente con las dos piernas. Los dos impactos, rectos al frente
    TIDE_SLIDE(20, 5, Power.HEAVY, 0.9f, 0.15f, false, new int[] { 5, 10 }, new int[] { 0, 0 }, 0.5),
    // LAS ESTOCADAS: el filo del tridente está en las puntas, así que los golpes normales pinchan, uno a uno. Al pecho, a las piernas, a la cabeza y doble
    TIDE_STAB(9, 4, Power.STAB, 0.16f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 1.2),
    TIDE_STAB_LOW(10, 4, Power.STAB, 0.16f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 1.2),
    TIDE_STAB_HIGH(10, 4, Power.STAB, 0.16f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 1.1),
    TIDE_STAB_DOUBLE(14, 4, Power.STAB, 0.2f, 0.0f, false, new int[] { 4, 9 }, new int[] { 0, 0 }, 1.3),

    // ---- QUITARSE AL ZOMBI DE ENCIMA, según lo que se lleve (ShakeOff, client.ShakeAnimations): no van en ningún combo de ataque ni hacen daño; los pide
    // Comfy's Scary Monsters cuando te sueltas. En el impacto el zombi sale despedido. NO cambiar el orden: es el número de golpe de Combo.SHAKE_OFF
    SHAKE_SWORD(18, 8, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_AXE(21, 9, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_MACE(22, 10, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_TRIDENT(20, 9, Power.STAB, 0.0f, 0.0f, false),
    SHAKE_PICK(21, 9, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_SHOVEL(19, 8, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_HOE(21, 11, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_SHIELD(18, 7, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_BOW(18, 7, Power.HEAVY, 0.0f, 0.0f, false),
    SHAKE_FISTS(23, 10, Power.FINISHER, 0.0f, 0.0f, false),

    // ---- EL LIBRO (Combo.BOOK_*): sus golpes son los del escudo en la mano y el bofetón de la pala. Este es el remate raro: lo lanza (BookToss)
    BOOK_TOSS(22, 7, Power.HEAVY, 0.5f, 0.1f, false);

    public enum Power { NORMAL, FINISHER, KICK, AIR_SMASH, DROPKICK, SLASH, HEAVY, STAB, FLURRY, LEAP }

    // Con qué se pelea: a puñetazos o con espada
    public enum Kind { FIST, SWORD }

    // Estilos de combate a mano: qué combos usa quien pelea sin arma. Comfy's Combat no sabe de razas: otros mods (Comfy's Tales)
    // le dicen qué estilo lleva cada jugador (CombatApi.setFightingStyle). NO cambiar el orden: viaja por la red
    public enum Style {
        DEFAULT("default"), AGILE("agile");

        public final String id;

        Style(String id) {
            this.id = id;
        }

        public static Style byId(String id) {
            for (Style style : values()) {
                if (style.id.equalsIgnoreCase(id)) {
                    return style;
                }
            }
            return DEFAULT;
        }

        public static Style byOrdinal(int ordinal) {
            Style[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : DEFAULT;
        }
    }


    // ¿Es un golpe de hacha? (todos los del hacha van seguidos, de AXE_SWING_R a AXE_LEAP)
    public boolean isAxe() {
        return (ordinal() >= AXE_SWING_R.ordinal() && ordinal() <= AXE_LEAP.ordinal()) || this == AXE_GROUND_CHOP;
    }

    // ¿Es de quitarse a un enemigo de encima?
    public boolean isShake() {
        return ordinal() >= SHAKE_SWORD.ordinal() && ordinal() <= SHAKE_FISTS.ordinal();
    }

    // ¿Es un golpe de MAZO? (todos seguidos, de MACE_SWING_R a MACE_TOSS)
    public boolean isMace() {
        return ordinal() >= MACE_SWING_R.ordinal() && ordinal() <= MACE_TOSS.ordinal();
    }

    // ¿Es un golpe del TRIDENTE? (todos seguidos, de TIDE_SWEEP_R a TIDE_STAB_DOUBLE)
    public boolean isTide() {
        return ordinal() >= TIDE_SWEEP_R.ordinal() && ordinal() <= TIDE_STAB_DOUBLE.ordinal();
    }

    // ¿Pega con el MANGO del tridente y no con las puntas? (los barridos y el remolino, que son los remates): hace menos daño (tridentShaftDamage)
    public boolean isShaftHit() {
        return this == TIDE_SWEEP_R || this == TIDE_SWEEP_L || this == TIDE_TWIRL;
    }

    // ¿Es un golpe de mazo que DERRIBA? (el vertical, el golpe al suelo y el remate al suelo)
    public boolean isMaceKnockdown() {
        return this == MACE_OVERHEAD || this == MACE_SLAM || this == MACE_GROUND_SMASH;
    }

    // ¿Es un golpe de pico, de pala o de azada?
    public boolean isPick() {
        return (ordinal() >= PICK_PECK.ordinal() && ordinal() <= PICK_IMPALE.ordinal()) || this == PICK_GROUND_STRIKE || this == PICK_UPPER;
    }

    public boolean isShovel() {
        return (ordinal() >= SHOVEL_SLAP.ordinal() && ordinal() <= SHOVEL_SCOOP.ordinal()) || this == SHOVEL_GROUND_SCOOP
                || this == SHOVEL_UPPER;
    }

    public boolean isHoe() {
        return (ordinal() >= HOE_REAP.ordinal() && ordinal() <= HOE_SPIN.ordinal()) || this == HOE_GROUND_STRIKE || this == HOE_UPPER;
    }

    // ¿Es un REMATE AL SUELO (de los combos de mirar abajo a un derribado)? Hacen más daño al que está tirado y, al que está de pie, le dan
    // en las piernas y lo frenan (Knockdown.groundBonus / afterGroundHit)
    public boolean isGroundFinisher() {
        return isGroundKick() || this == GROUND_POUND || this == GROUND_STAB || this == AXE_GROUND_CHOP || this == PICK_GROUND_STRIKE
                || this == SHOVEL_GROUND_SCOOP || this == HOE_GROUND_STRIKE || this == SHIELD_CRUSH || this == MACE_GROUND_SMASH
                || this == TIDE_GROUND_STAB;
    }

    // ¿Es una patada o un pisotón de los remates al suelo? Valen con cualquier cosa en la mano (el arma sigue sujeta mientras se patea)
    public boolean isGroundKick() {
        return this == GROUND_STOMP || this == GROUND_TOE_KICK || this == GROUND_PUNT || this == JUMP_STOMP;
    }

    // ¿Es un LANZADOR (golpe hacia arriba que levanta al enemigo)? Contra uno que ya está en el aire (saltando, lanzado) hace más daño: sirve
    // de antiaéreo. Y a un derribado lo levanta del suelo (se acaba su derribo)
    public boolean isLauncher() {
        return this == SKY_SLASH || this == SKY_UPPERCUT || this == AXE_RISING || this == RISING_KICK || this == AIR_RISING
                || this == PICK_UPPER || this == SHOVEL_UPPER || this == HOE_UPPER || this == SHIELD_UPPERCUT || this == MACE_UPPER || this == TIDE_RISE;
    }

    public boolean isTool() {
        return isPick() || isShovel() || isHoe();
    }

    // ¿Es un golpe con el escudo EN LA MANO PRINCIPAL?
    public boolean isShieldHand() {
        return this == SHIELD_EDGE || this == SHIELD_BACKHAND || this == SHIELD_DOOR || this == SHIELD_CRUSH || this == SHIELD_UPPERCUT;
    }

    // ¿Se da con las DOS MANOS en el mango? (la otra mano agarra el mango durante el golpe: client.TwoHandGrip). El HACHA pelea a UNA mano, como la espada
    // (a dos solo al talar o picar: ToolSwing). La vuelta de la azada va con el brazo estirado y el otro libre; el escudo no tiene mango
    public boolean twoHanded() {
        // (el mazo, siempre a dos manos; menos al lanzarlo de bumerán, que sale de una mano)
        return (isTool() && this != HOE_SPIN) || (isMace() && this != MACE_TOSS) || isTide()
                || this == SHAKE_MACE || this == SHAKE_TRIDENT || this == SHAKE_PICK || this == SHAKE_SHOVEL;
    }

    // ¿Es un golpe con el ESCUDO? (poco daño, mucho empuje)
    public boolean isShield() {
        return this == SHIELD_BASH_HIT || this == SHIELD_CHARGE || this == SHIELD_UPPER;
    }

    // ¿Rompe la guardia del golpeado? (el rompeguardias y los golpes de escudo)
    public boolean breaksGuard() {
        return this == GUARD_BREAKER || isShield() || isShieldHand() || this == HAFT_BASH || this == AXE_CHOP || this == AXE_SMASH
                || this == AXE_LEAP || this == PICK_OVERHEAD || this == MACE_OVERHEAD || this == MACE_SLAM || this == TIDE_CRASH;
    }

    // ¿Es del estilo que fluye? ¿Y de sus patadas?
    public boolean isFlow() {
        return ordinal() >= FLOW_PALM.ordinal() && ordinal() <= FLOW_BUTTERFLY.ordinal();
    }

    public boolean isFlowKick() {
        return ordinal() >= FLOW_CRESCENT.ordinal() && ordinal() <= FLOW_BUTTERFLY.ordinal();
    }

    // ¿Golpea hacia abajo? (hace más daño a los enemigos pequeños: arañas, slimes, lepismas, crías...)
    public boolean isDownward() {
        return this == GROUND_SLASH || this == HAMMER_FIST || this == LOW_SWEEP || this == PLUNGE || this == SHOVEL_SWEEP
                || this == PICK_OVERHEAD || this == MACE_SLAM || this == TIDE_CRASH;
    }

    // Ticks de pausa tras el último golpe de un combo antes de poder empezar otro
    public static final int RECOVERY_TICKS = 4;

    public final int length;
    public final int impact;
    public final Power power;
    public final float knockback;
    public final float lift;
    public final boolean wide;
    public final Kind kind;
    // Siempre al menos un impacto (el de "impact")
    private final int[] impacts;
    private final int[] angles;
    public final double reachBonus;

    Strike(int length, int impact, Power power, float knockback, float lift, boolean wide) {
        this(length, impact, power, knockback, lift, wide, new int[] { impact }, new int[] { 0 }, 0.0);
    }

    Strike(int length, int impact, Power power, float knockback, float lift, boolean wide, int[] impacts, int[] angles,
            double reachBonus) {
        this.length = length;
        this.impact = impact;
        this.power = power;
        this.knockback = knockback;
        this.lift = lift;
        this.wide = wide;
        this.kind = power == Power.SLASH || power == Power.HEAVY || power == Power.STAB || power == Power.FLURRY
                || power == Power.LEAP ? Kind.SWORD : Kind.FIST;
        this.impacts = impacts;
        this.angles = angles;
        this.reachBonus = reachBonus;
    }

    // Desde qué tick de este golpe se puede lanzar el siguiente: tras el impacto se ve al menos la MITAD de la vuelta (y nunca menos de 2
    // ticks). Antes era el tick justo después del impacto: con clics muy rápidos cada golpe cortaba al anterior y casi no se veía ninguno
    public int chainTick() {
        return Math.min(length, impact + Math.max(2, (length - impact + 1) / 2));
    }

    // EN EL AIRE se encadena antes: un salto dura unos 12 ticks y hay que aprovecharlo. Tras el impacto se ve un tercio de la vuelta (y nunca menos
    // de 2 ticks: el golpe se ve igual). Vale también para el servidor (ServerFists.inTime)
    public int airChainTick() {
        return Math.min(chainTick(), impact + Math.max(2, (length - impact + 2) / 3));
    }

    public int impactCount() {
        return impacts.length;
    }

    // El tick (de la animación) del impacto número "index"
    public int impactTick(int index) {
        return impacts[index];
    }

    // Grados a la izquierda de donde mira hacia los que va el impacto número "index"
    public int impactAngle(int index) {
        return angles[index];
    }

    // ¿Este golpe deja una estela de pierna (y levanta hojas)? Con cuánto de las piernas se barre
    // Tajos de espada que barren hacia los costados (poco alcance delante, mucho a los lados)
    public boolean isSwordSweep() {
        return this == SLASH_R || this == SLASH_L || this == X_SLASH || this == DASH_SLASH || this == AXE_SWING_R || this == AXE_SWING_L
                || this == AXE_WHIRL || this == TWO_HAND_SWEEP || this == QUICK_CUT_IN || this == QUICK_CUT_OUT || this == SHOVEL_SLAP
                || this == SHOVEL_SWEEP || this == HOE_REAP || this == HOE_REAP_BACK || this == HOE_HOOK || this == HOE_SPIN
                || this == MACE_SWING_R || this == MACE_SWING_L || this == TIDE_SWEEP_R || this == TIDE_SWEEP_L || this == TIDE_TWIRL;
    }

    public boolean isLegSweep() {
        return this == LOW_SWEEP || this == SPIN_SWEEP || this == ROUNDHOUSE || this == BACKFLIP_KICK || this == AIR_SPIN_KICK;
    }



    // ---- Los combos POR SU NÚMERO (el que viaja por la red; los combos con nombre están en Combo)

    // El golpe "step" del combo número "combo", o null si no existe (mensaje de otra versión del mod)
    public static Strike of(int combo, int step) {
        Combo c = Combo.byId(combo);
        return c == null ? null : c.strike(step);
    }

    public static boolean isLast(int combo, int step) {
        Combo c = Combo.byId(combo);
        return c == null || c.isLast(step);
    }

    // Uno más que el número de combo más alto (para recorrerlos todos: Combo.byId da null en los que falten)
    public static int comboCount() {
        return Combo.idLimit();
    }

    public static int comboLength(int combo) {
        Combo c = Combo.byId(combo);
        return c == null ? 0 : c.length();
    }

    // Con qué se pelea en este combo (null si no existe)
    public static Kind kindOf(int combo) {
        Combo c = Combo.byId(combo);
        return c == null ? null : c.kind();
    }

    // Los números de los combos del sorteo para lo que se lleva en la mano (ver Combo.drawable)
    public static int[] combosOf(Kind kind, Style style, boolean axe) {
        return Combo.drawable(kind, style, axe).stream().mapToInt(c -> c.id).toArray();
    }

    // Las preguntas de Combo, por número (false si el número no existe)
    private static boolean is(int combo, java.util.function.Predicate<Combo> test) {
        Combo c = Combo.byId(combo);
        return c != null && test.test(c);
    }

    public static boolean isMaceCombo(int combo) {
        return is(combo, Combo::isMace);
    }

    public static boolean isAxeCombo(int combo) {
        return is(combo, Combo::isAxe);
    }

    public static boolean isSwordGuard(int combo) {
        return is(combo, Combo::isSwordGuard);
    }

    public static boolean needsShield(int combo) {
        return is(combo, Combo::needsShield);
    }

    public static boolean keepsGuard(int combo) {
        return is(combo, Combo::keepsGuard);
    }

    public static boolean isBackflipFinisher(int combo) {
        return is(combo, Combo::isBackflipFinisher);
    }

    public static boolean isWaterCombo(int combo) {
        return is(combo, Combo::isWater);
    }

    public static boolean isUniversal(int combo) {
        return is(combo, Combo::isUniversal);
    }

    // ¿Es de un solo golpe o de un gesto, que elige el cliente (no entra en el sorteo)?
    public static boolean isSingleCombo(int combo) {
        return is(combo, Combo::isPicked);
    }

    public static Style styleOf(int combo) {
        Combo c = Combo.byId(combo);
        return c == null ? Style.DEFAULT : c.style();
    }

    // Con el hacha en la mano, el combo que toca en lugar de este (ver Combo.forAxe)
    public static int forAxe(int combo) {
        Combo c = Combo.byId(combo);
        return c == null ? combo : c.forAxe().id;
    }

    // La pisada en diagonal: viaja como la patada en picado (DIVE_KICK) con este número en el campo del combo (0 = la patada normal)
    public static final int DIAGONAL_STOMP_VARIANT = 1;
}
