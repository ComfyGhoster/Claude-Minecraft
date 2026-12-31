#version 150

// Comfy's Atmosphere: DESENFOQUE DE PROFUNDIDAD. Lo que esta a la distancia enfocada (la de lo que miras al centro) se ve nitido y lo
// que queda mas cerca o mas lejos se difumina, mas cuanto mas se aleja del enfoque. Se promedian puntos en un disco (espiral), y los
// puntos nitidos no "manchan" a los borrosos. Sin ternarios (Veil los rompe)
uniform sampler2D Sampler0;     // la imagen
uniform sampler2D Sampler1;     // la profundidad
uniform sampler2D Sampler2;     // el enfoque (1 pixel)
uniform vec2 TexelSize;
uniform vec4 Proj;              // z: cerca, w: lejos
uniform vec4 Dof;               // x: fuerza, y: desenfoque maximo en pixeles, z: 1 = enfoque automatico, w: su enfoque en dioptrias (1 / distancia)
uniform vec4 Extra;             // x: distancia al jugador en tercera persona (0 = primera persona), y: ancho / alto de la pantalla, z: patada en primera persona (0 a 1)

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

// La distancia real (en bloques) de un valor de profundidad, con los numeros de la propia matriz de la camara (z = P22, w = P32): asi
// vale aunque otro mod cambie los planos cercano y lejano
// Cuanto se desenfoca algo a la distancia "dist" con el enfoque en "invFocus" dioptrias (1 / distancia; 0 = infinito): el CIRCULO DE
// CONFUSION de una lente, proporcional a la diferencia de 1/distancia. Asi, enfocando lejos, lo lejano NO se emborrona (todo 1/d es casi 0);
// enfocando algo cercano, lo de detras se difumina segun lo lejos que este. Hay una zona nitida alrededor del enfoque (SHARP), y lo que
// esta MAS CERCA que el enfoque se difumina menos cuando se mira lejos (como el ojo)
const float SHARP = 0.12;
float circle(float dist, float invFocus) {
    float diff = 1.0 / max(dist, 0.05) - invFocus;
    float c = max(abs(diff) - SHARP, 0.0) * Dof.x * 3.0;
    float nearScale = mix(0.5, 1.0, clamp(invFocus * 2.0, 0.0, 1.0));
    // Lo que esta MAS LEJOS que el enfoque: en tercera persona (se enfoca al propio jugador, a 4 bloques) NUNCA se difumina: emborronaba
    // todo el paisaje y daba la sensacion de no ver. En primera persona, solo un toque (40 %) al mirar algo cercano
    float farScale = 0.4 * (1.0 - step(0.01, Extra.x));
    c = c * mix(farScale, nearScale, step(0.0, diff));
    return clamp(c, 0.0, 1.0) * Dof.y;
}

// En PRIMERA PERSONA, las manos y brazos del jugador (Comfy's First Person los dibuja con el modelo, a menos de ~0,7 bloques de los
// ojos) nunca se desenfocan, ni manchan lo de alrededor: 0 = es la mano (nitido), 1 = lo demas
float handSharp(float dist) {
    // (durante una PATADA la pierna llega mas lejos, hasta ~1,3 bloques: la zona nitida se alarga mientras dura)
    float edge = 0.8 + Extra.z * 1.0;
    return 1.0 - (1.0 - smoothstep(edge - 0.25 - Extra.z * 0.15, edge, dist)) * (1.0 - step(0.01, Extra.x));
}

// Lo que nunca se desenfoca: el centro de la mira y, en tercera persona, el propio jugador (cerca de su distancia)
float keepSharp(vec2 uv, float dist) {
    vec2 c = (uv - 0.5) * vec2(Extra.y, 1.0);
    float center = smoothstep(0.015, 0.05, length(c));
    float player = 1.0 - (1.0 - smoothstep(0.6, 1.4, abs(dist - Extra.x))) * step(0.01, Extra.x);
    return center * player * handSharp(dist);
}

// Ruido por pixel (interleaved gradient noise): gira el disco de muestras un angulo distinto en cada pixel. Sin el giro, todos los pixeles
// usan el mismo dibujo y en las texturas finas (hojas) aparecen rayas y "pixeles salidos"; con el, el error se vuelve un grano muy fino
float pixelNoise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

const int TAPS = 32;

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    vec4 f = texture(Sampler2, vec2(0.5));
    float classic = 1.0 / max(0.3, (f.r + f.g / 255.0) * 256.0);
    float focus = mix(classic, Dof.w, Dof.z);
    float raw = texture(Sampler1, texCoord).r;
    float dist = caLinearDepth(raw, Proj);
    // (el cielo y lo muy lejano cuentan como el infinito)
    dist = min(dist, 10000.0);
    float radius = circle(dist, focus) * keepSharp(texCoord, dist);
    vec3 base = texture(Sampler0, texCoord).rgb;
    if (radius < 0.5) {
        fragColor = vec4(base, 1.0);
        return 0;
    }
    // Menos muestras para desenfoques pequenos (cuestan poco y no hacen falta mas), todas para los grandes
    float count = clamp(radius * 3.0, 12.0, float(TAPS));
    float spin = pixelNoise(gl_FragCoord.xy) * 6.28318;
    vec3 sum = base;
    float weight = 1.0;
    for (int i = 0; i < TAPS; i++) {
        float fi = float(i) + 0.5;
        if (fi > count) {
            break;
        }
        // Espiral de angulo aureo (2,39996 rad) girada por pixel: las muestras cubren el disco por igual, sin cuadricula
        float a = fi * 2.39996 + spin;
        float r = sqrt(fi / count) * radius;
        vec2 uv = texCoord + vec2(cos(a), sin(a)) * r * TexelSize;
        float sd = min(caLinearDepth(texture(Sampler1, uv).r, Proj), 10000.0);
        float sr = circle(sd, focus) * handSharp(sd);
        // 1) Una muestra cuenta solo si SU PROPIO desenfoque llega hasta aqui: lo nitido (la planta enfocada) no mancha al fondo borroso
        float w = smoothstep(r - 1.5, r + 0.5, sr);
        // 2) Lo que esta DELANTE y mas nitido que este pixel tampoco entra (aunque su borde este algo desenfocado): sin halos del objeto
        //    enfocado alrededor de su silueta. Lo de detras o igual de borroso cuenta entero
        float front = step(sd, dist * 0.9) * (1.0 - smoothstep(radius * 0.5, radius, sr));
        w = w * (1.0 - front);
        sum += texture(Sampler0, uv).rgb * w;
        weight += w;
    }
    vec3 blurred = sum / weight;
    // Entrada suave del desenfoque (sin escalon entre los pixeles nitidos y los primeros borrosos)
    fragColor = vec4(mix(base, blurred, smoothstep(0.5, 1.5, radius)), 1.0);
    return 0;
}

void main() {
    shadePixel();
}
