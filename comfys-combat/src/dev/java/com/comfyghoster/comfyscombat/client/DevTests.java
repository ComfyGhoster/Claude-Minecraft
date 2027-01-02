package com.comfyghoster.comfyscombat.client;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient / runServer): NO van dentro del jar que
// genera "gradlew build". ComfysCombatClient llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo marcador en run/ (por ejemplo run/comfyscombat-giro.txt para DevSpinTest):
//   preview (DevAnimShot), derribo (DevDownedTest), choques (DevClashTest), tumbo (DevTumbleTest), 1vs1 (DevTangleTest),
//   arcocaballo (DevHorseBowTest), golpes (DevStrikeSheet), direccional (DevDirectionalTest), hacha (DevAxeTest), giro (DevSpinTest),
//   duelo (DevDuelTest), arco (DevAirBowTest), arbol (DevTreeTest), martillo (DevHammerTest), espada (DevSwordStyleTest), herramientas (DevToolTest),
//   espadapose (DevSwordPoseTest), herramientapose (DevToolPoseTest), combosherramienta (DevToolComboTest), esgrima (DevFencingTest), cargas (DevParryChargesTest),
//   parry (DevParryTiersTest: parry perfecto/bueno, desgaste de la guardia del atacante, 0 cargas, ángulo y flechas).
// DevRidersTest (jinetes) y DevAirRisingTest (arriba) se apuntan solos con @EventBusSubscriber
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevAnimShot.init();
        DevDownedTest.init();
        DevClashTest.init();
        DevTumbleTest.init();
        DevTangleTest.init();
        DevHorseBowTest.init();
        DevStrikeSheet.init();
        DevDirectionalTest.init();
        DevAxeTest.init();
        DevSpinTest.init();
        // flujo (DevFlowTest): retraso del giro en el aire, luz de las estelas, filo contra puños y pasos de boxeo
        DevFlowTest.init();
        DevDuelTest.init();
        DevAirBowTest.init();
        DevTreeTest.init();
        DevHammerTest.init();
        DevSwordStyleTest.init();
        DevToolTest.init();
        DevSwordPoseTest.init();
        DevToolPoseTest.init();
        DevToolComboTest.init();
        DevFencingTest.init();
        DevParryChargesTest.init();
        DevParryTiersTest.init();
        // embestida (DevRushTest): la embestida cargada corriendo rápido
        DevRushTest.init();
        // barrida (DevKnockdownTest): la patada deslizante derriba, cubrirse agachado, recuperarse al caer y los remates al suelo
        DevKnockdownTest.init();
        // mazo (DevMaceTest): postura, combos, azote cargado, bumerán, lanzamiento libre con su rastro de luz y recogida, y el aplastante
        DevMaceTest.init();
        // picado (DevMaceDiveTest): el mazazo en picado mirando abajo, con su rebote
        DevMaceDiveTest.init();
        // rafaga (DevUpFlurryTest): la ráfaga ascendente de la espada, y que giro, patada, hachazo y azote siguen igual
        DevUpFlurryTest.init();
        // giropose (DevSpinPoseTest): el giro y el gran giro de la espada, en el suelo y en el aire
        DevSpinPoseTest.init();
        // tajazo (DevRunSlashTest): soltar el giro corriendo, y que andando, mirando arriba o con hacha sale lo de siempre
        DevRunSlashTest.init();
        // respeto (DevRespectTest): los demás enemigos respetan los tres duelos
        DevRespectTest.init();
        // mirada (DevLookTest): los combos hacia arriba y abajo solo con la mirada
        DevLookTest.init();
        // aereo (DevAirComboTest): los combos en el aire y el remate según la mirada
        DevAirComboTest.init();
        // trepar (DevClimbTest): el zombi que se sube encima y los duelos que no coinciden
        DevClimbTest.init();
        // hambre (DevHungerTest): daño, mano en la tripa, correr cojeando, tajazo y tropiezo con hambre
        DevHungerTest.init();
        // bajo (DevLowTest): cubrirse, bloquear, parry y atacar agachado y gateando
        DevLowTest.init();
        // golpebajo (DevLowGuardTest): qué golpes para la guardia de pie, agachado y gateando
        DevLowGuardTest.init();
        // rapido (DevFastTest): con clics muy rápidos, cada golpe se tiene que ver entero
        DevFastTest.init();
        DevAirHitTest.init();
        DevBallHitTest.init();
        DevTideTest.init();
        DevTridentTest.init();
        DevStabTest.init();
        DevHungryZombieTest.init();
        // aviso (DevCueTest): el destello y el "clink" del parry perfecto, con un jugador que reacciona a ellos
        DevCueTest.init();
        // contorno (DevOutlineTest): el contorno blanco de día, de noche y con el Brillo de verdad
        DevOutlineTest.init();
        // montar (DevMountTest): el caballo de un zombi, el salto atascado y lanzar el tridente con el clic izquierdo
        DevMountTest.init();
        // tumbocam (DevTumbleCameraTest): la cámara al ser derribado, en primera y tercera persona
        DevTumbleCameraTest.init();
        // mazocorre (DevMaceRunTest): lanzar el mazo corriendo rápido
        DevMaceRunTest.init();
        // apuntar (DevTridentAimTest): apuntar con el tridente quieto, andando, corriendo y lanzando
        DevTridentAimTest.init();
        // manos (DevHandsTest): si tiemblan las manos con el tridente, fotograma a fotograma
        DevHandsTest.init();
    }
}
