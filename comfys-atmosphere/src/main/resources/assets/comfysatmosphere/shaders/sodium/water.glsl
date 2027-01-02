// ---- Comfy's Atmosphere: el AGUA (espuma en las orillas, agua clara donde cubre poco y causticas) ----
// (Igual que en shadow_common: sin el operador ternario ni texturas como parametro de funciones)
uniform sampler2D ca_SceneDepth;   // la profundidad de lo que hay DETRAS del agua (copiada justo antes de dibujarla)
uniform mat4 ca_InvProj;           // para pasar esa profundidad a distancia en bloques
uniform mat4 ca_ViewProj;          // ... y al reves: de un punto (respecto a la camara) a la pantalla
uniform vec2 ca_ScreenSize;        // 1 / ancho y 1 / alto de la pantalla
uniform vec4 ca_WaterStill;        // donde esta la textura del agua quieta en el atlas de los bloques (u0, v0, u1, v1)
uniform vec4 ca_WaterFlow;         // ... y la del agua que corre
uniform vec4 ca_Water;             // x: espuma (0 = apagada), y: tiempo en segundos, z: agua clara en la orilla, w: causticas
uniform vec4 ca_WaterCam;          // xyz: la camara en el mundo (x y z dan la vuelta cada 1024 bloques), w: 1 = la camara esta bajo el agua
uniform vec4 ca_Waves;             // x: fuerza de las olas (0 = apagadas), y: viento (0 a 1.5), zw: hacia donde sopla (x, z)
uniform vec4 ca_WavesTurn;         // xy: el rumbo al que estan cambiando las olas, z: cuanto han cambiado ya (0 a 1)
uniform vec4 ca_WavesRun;          // x: lo que han avanzado las olas (se suma segun el viento), yz: lo que ha avanzado el aire
uniform vec4 ca_WavesInfo;         // x: lluvia aqui (0 a 1), y: altura de la marejada, z: 1 = hay profundidad copiada, w: tiempo (s)
uniform sampler2D ca_SceneColor;   // el color de lo que hay detras del agua (copiado a la vez que la profundidad): para los reflejos
uniform vec4 ca_Refl;              // x: fuerza de los reflejos (0 = apagados), y: cuantos pasos da el rayo
uniform vec4 ca_ReflSky;           // rgb: el color del cielo hacia arriba (lo que se refleja si el rayo no choca con nada)
uniform vec4 ca_ReflFog;           // rgb: el color del horizonte

// La inclinacion de la ola en este pixel (la calcula ca_waves; plana si no hay olas). La usan los reflejos
vec3 ca_waveNormal = vec3(0.0, 1.0, 0.0);

// Distancia en bloques desde la camara hasta lo que se ve en ese punto de la pantalla (uv, de 0 a 1) con esa profundidad
float ca_viewDistance(vec2 uv, float depth) {
    vec4 v = ca_InvProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return length(v.xyz / v.w);
}

// Un numero "al azar" (de 0 a 1), siempre el mismo para cada punto
float ca_hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

// Ruido suave: manchas al azar que pasan de una a otra poco a poco
float ca_noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = ca_hash(i);
    float b = ca_hash(i + vec2(1.0, 0.0));
    float c = ca_hash(i + vec2(0.0, 1.0));
    float d = ca_hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// Las CAUSTICAS: la red de lineas de luz que hace el sol al atravesar las ondas de la superficie. Una capa son dos familias de rayas
// torcidas por ondas que se mueven; se suman dos capas que van en direcciones distintas, y donde se juntan las crestas brilla mas
float ca_causticLayer(vec2 p, float t) {
    vec2 w = p + vec2(sin(p.y * 1.3 + t), sin(p.x * 1.1 - t * 0.8)) * 0.55;
    float a = 1.0 - abs(sin(w.x * 1.7 + w.y * 0.6));
    float b = 1.0 - abs(sin(w.y * 1.9 - w.x * 0.5));
    return pow(a, 5.0) + pow(b, 5.0);
}

// El ESTILO DEL AGUA: 1 = PIXEL (todo en la rejilla de 16 pixeles por bloque, a saltos y en pocos tonos), 0 = REALISTA (lo de siempre)
float ca_pixelStyle() {
    return step(0.5, ca_Refl.z);
}

// Con el estilo pixel, el tiempo avanza a saltos (fps veces por segundo): lo que se mueve va a golpes, como una animacion de pixel art
float ca_stepTime(float t, float fps) {
    return mix(t, floor(t * fps) / fps, ca_pixelStyle());
}

// Con el estilo pixel, x (de 0 a 1) pasa a "levels" tonos en escalones
float ca_posterize(float x, float levels) {
    return mix(x, floor(x * levels + 0.5) / levels, ca_pixelStyle());
}

// world: la posicion en el suelo (x, z en bloques). Pixeladas: un valor por cada pixel de textura (1/16 de bloque), como Minecraft.
// Con el estilo pixel, ademas, a saltos y en 3 tonos
float ca_caustics(vec2 world, float t) {
    vec2 p = (floor(world * 16.0) + 0.5) / 16.0 * 2.2;
    t = ca_stepTime(t, 6.0);
    float c = ca_causticLayer(p, t * 0.9) * 0.55 + ca_causticLayer(p * 1.37 + 5.3, t * -0.7) * 0.45;
    c = clamp(c - 0.25, 0.0, 1.2);
    return mix(c, floor(c * 3.0 + 0.3) / 3.0, ca_pixelStyle());
}

// Hay algo solido en el punto q (respecto a la camara)? Se mira en la profundidad copiada: si lo que se ve en ese punto de la pantalla
// esta un poco POR DELANTE de q, q esta dentro de un bloque (o de un mob). Si esta mucho mas lejos, es solo algo que lo tapa de lejos
float ca_solidAt(vec3 q) {
    vec4 clip = ca_ViewProj * vec4(q, 1.0);
    if (clip.w <= 0.05) {
        return 0.0;
    }
    vec3 ndc = clip.xyz / clip.w;
    if (abs(ndc.x) > 1.0 || abs(ndc.y) > 1.0) {
        return 0.0;
    }
    vec2 uv = ndc.xy * 0.5 + 0.5;
    float scene = ca_viewDistance(uv, textureLod(ca_SceneDepth, uv, 0.0).r);
    float here = length(q);
    if (scene < here - 0.02 && scene > here - 1.8) {
        return 1.0;
    }
    return 0.0;
}

// Hay orilla (algo solido) a esa distancia r de p, a la altura del agua? Se prueba en "dirs" direcciones (4: las de los ejes, que es
// como van las orillas de bloques; 8: tambien las diagonales, para las esquinas)
float ca_shoreNear(vec3 p, float r, int dirs) {
    for (int i = 0; i < 8; i++) {
        if (i >= dirs) {
            break;
        }
        float a = float(i) * 6.2831853 / float(dirs);
        if (ca_solidAt(p + vec3(cos(a), 0.0, sin(a)) * r) > 0.5) {
            return 1.0;
        }
    }
    return 0.0;
}

// ---- LAS OLAS DE AGUA (las de la superficie): pixeladas (un valor por cada pixel de textura, 1/16 de bloque) ----
// Dependen del AGUA que sea (las olas de choque, las de la costa, son otra cosa: ver ShoreWaves.java):
//  - el viento: en calma no se ven; con brisa asoman algunas crestas por donde pasa la rafaga; con vendaval, olas largas con espuma. En un rio, un
//    lago o un pantano se nota menos que en el mar, y bajo tierra, nada
//  - la corriente: en los rios y en el agua que corre, ondas que bajan con ella aunque no haya viento
//  - las cascadas: chorros que caen (ca_fall)

// Lo que se sabe del agua de este pixel (lo rellena ca_waterKind)
float ca_wWind = 0.0;              // el viento que nota
float ca_wAmp = 0.0;               // lo altas que son sus olas de viento (0 a 1)
float ca_wFlow = 0.0;              // ... y las de la corriente
vec2 ca_wCurrent = vec2(0.0);      // hacia donde va la corriente, en bloques por segundo
float ca_wMeet = 0.0;              // el viento va a favor de la corriente (1) o en contra (-1)

// Lo avanzado, en estilo pixel, a saltos de un pixel (1/16 de bloque). Asi la ola no "hierve": se queda quieta y de pronto avanza un pixel
float ca_toPixel(float x) {
    return mix(x, floor(x * 16.0) / 16.0, ca_pixelStyle());
}

vec2 ca_toPixel2(vec2 x) {
    return mix(x, floor(x * 16.0) / 16.0, ca_pixelStyle());
}

// falling: hacia donde corre el agua que corre (la direccion en que avanza su textura)
void ca_waterKind(vec2 world, float flowing, vec2 falling) {
    vec4 map = texture(ca_WaterMap, (ca_RelPos.xz + ca_WaterMapAt.xy) * ca_WaterMapAt.z);
    // Las rafagas: manchas de agua rizada que avanzan con el aire
    float gust = ca_noise((world - ca_WavesRun.yz) / 11.0);
    ca_wWind = ca_Waves.y * map.b * (0.65 + 0.7 * gust) * smoothstep(0.35, 0.9, ca_LightUv.y);
    ca_wAmp = smoothstep(0.24, 1.05, ca_wWind) * (1.0 - 0.6 * flowing);
    vec2 current = (map.rg * 255.0 / 127.5 - 1.0) * 0.7;
    current *= step(0.04, length(current));
    ca_wCurrent = mix(current, falling * 1.7, flowing);
    ca_wFlow = mix(0.55 * smoothstep(0.05, 0.5, length(current)), 0.9, flowing);
    // Viento contra corriente: olas mas altas, cortas y picadas. A favor: mas bajas y tendidas
    float pace = length(ca_wCurrent);
    ca_wMeet = dot(ca_wCurrent / max(pace, 0.001), ca_Waves.zw) * smoothstep(0.05, 0.6, pace);
    ca_wAmp = clamp(ca_wAmp * (1.0 - 0.4 * ca_wMeet), 0.0, 1.0);
}

// Tres trenes de olas que avanzan hacia d1 (largas, medianas y cortas, cada una en una direccion un poco distinta): de 0 (valle) a ~0.9 (cresta).
// Elevadas al cuadrado: crestas estrechas y valles anchos, como el agua de verdad. Con viento flojo mandan las cortas; con fuerte, las largas
float ca_trains(vec2 p, vec2 d1) {
    vec2 d2 = vec2(d1.x * 0.80 - d1.y * 0.60, d1.x * 0.60 + d1.y * 0.80);
    vec2 d3 = vec2(d1.x * 0.71 + d1.y * 0.70, d1.y * 0.71 - d1.x * 0.70);
    float t = ca_WavesRun.x;
    float a = 0.5 + 0.5 * sin((dot(p, d1) - ca_toPixel(t * 1.79)) * 0.95);
    float b = 0.5 + 0.5 * sin((dot(p, d2) - ca_toPixel(t * 1.33)) * 1.65 + 1.3);
    float c = 0.5 + 0.5 * sin((dot(p, d3) - ca_toPixel(t * 1.10)) * 2.45 + 4.1);
    vec3 share = mix(vec3(0.22, 0.30, 0.36), vec3(0.50, 0.26, 0.12), clamp(ca_Waves.y, 0.0, 1.0));
    return dot(vec3(a * a, b * b, c * c), share);
}

// Las ondas de la corriente: manchas que se dejan llevar por ella. Cada 3 segundos vuelven a salir de su sitio (si no, donde la corriente cambia de
// direccion se estirarian sin fin); para que no se note hay dos a destiempo, y cada una se ve cuando la otra vuelve
float ca_currentWaves(vec2 p) {
    float s = ca_WavesInfo.w / 3.0;
    float f1 = fract(s);
    float f2 = fract(s + 0.5);
    vec2 a = p - ca_toPixel2(ca_wCurrent * f1 * 3.0);
    vec2 b = p - ca_toPixel2(ca_wCurrent * f2 * 3.0) + 37.0;
    float na = ca_noise(a * 1.7) * 0.65 + ca_noise(a * 4.1) * 0.35;
    float nb = ca_noise(b * 1.7) * 0.65 + ca_noise(b * 4.1) * 0.35;
    return mix(na, nb, abs(f1 * 2.0 - 1.0));
}

// La altura del agua en p (x, z en bloques). 0.45 es el agua lisa: las olas suben y bajan desde ahi, tanto como sean de altas
float ca_waterHeight(vec2 p) {
    float h = 0.45;
    if (ca_wAmp > 0.0) {
        float w = ca_trains(p, ca_Waves.zw);
        if (ca_WavesTurn.z > 0.0) {
            w = mix(w, ca_trains(p, ca_WavesTurn.xy), ca_WavesTurn.z);
        }
        float n = ca_noise((p - ca_toPixel2(ca_WavesRun.yz * 0.2)) * 1.1) + ca_noise((p + ca_toPixel2(ca_WavesRun.zy * 0.15)) * 2.3) * 0.5;
        h += (w + (n - 0.75) * (0.18 + 0.2 * ca_wWind) - 0.4) * ca_wAmp;
    }
    if (ca_wFlow > 0.0) {
        h += (ca_currentWaves(p) - 0.5) * 1.3 * ca_wFlow;
        // (picada, donde se encuentran de frente)
        h += (ca_noise((p - ca_toPixel2(ca_wCurrent * ca_WavesInfo.w * 0.5)) * 3.1) - 0.5) * 0.5 * max(0.0, -ca_wMeet) * smoothstep(0.1, 0.6, ca_wWind);
    }
    return h;
}

// LAS CASCADAS (las caras de los lados del agua que corre): chorros que caen, con vetas claras y espuma. side: la posicion a lo ancho de la cara
vec4 ca_fall(vec4 color, float side, float y, float dist, float light) {
    float k = min(ca_Waves.x, 1.0) * (1.0 - smoothstep(36.0, 90.0, dist));
    float x = (floor(side * 16.0) + 0.5) / 16.0;
    // (cada chorro, a su velocidad: entre 4 y 6 bloques por segundo)
    float lane = ca_noise(vec2(x * 2.3, 5.0));
    float down = floor((y + ca_WavesInfo.w * (4.0 + 2.0 * floor(lane * 3.0) / 2.0)) * 16.0) / 16.0;
    float n = ca_noise(vec2(x * 4.5, down * 0.55)) * 0.65 + ca_noise(vec2(x * 9.0 + 31.0, down * 1.1)) * 0.35;
    float clear = step(0.56, n);
    float foam = step(0.69, n);
    color.rgb *= 1.0 + (clear * 0.2 - step(n, 0.33) * 0.12) * k;
    color.rgb = mix(color.rgb, vec3(0.92, 0.97, 1.0) * light, foam * 0.6 * k);
    color.a = mix(color.a, 0.95, foam * 0.6 * k);
    return color;
}

// Los anillos de las gotas de lluvia: cada celda (de 2/3 de bloque) tiene una gota que cae a su ritmo y abre un anillo fino de 1 pixel
float ca_rainRing(vec2 px, float t, float offset) {
    vec2 g = px * 1.5 + offset;
    vec2 cell = floor(g);
    float h = ca_hash(cell + offset * 3.0);
    float phase = fract(t / (0.9 + h * 0.8) + h * 7.0);
    vec2 center = cell + 0.25 + 0.5 * vec2(ca_hash(cell + 3.1), ca_hash(cell + 7.7));
    float d = length(g - center) / 1.5;
    float r = phase * 0.3;
    return (1.0 - step(0.045, abs(d - r))) * (1.0 - phase) * step(0.35, h);
}

// dir: hacia donde se mira; calm: 1 en mar abierto, menos junto a la orilla; flowing: 1 = agua que corre
vec4 ca_waves(vec4 color, vec3 dir, float dist, vec3 world, float light, float calm, float flowing) {
    // De lejos los pixeles de las olas son mas pequenos que los de la pantalla y parpadearian: se van apagando
    float fade = 1.0 - smoothstep(36.0, 90.0, dist);
    float k = ca_Waves.x * fade * calm;
    if (k <= 0.0) {
        return color;
    }
    float t = ca_WavesInfo.w;
    float wind = ca_wWind;
    float e = 1.0 / 16.0;
    vec2 px = (floor(world.xz * 16.0) + 0.5) * e;
    // Las ondas se tuercen un poco (si no, saldrian rayas demasiado rectas)
    vec2 p = px + (vec2(ca_noise(px * 0.3 + t * 0.05), ca_noise(px * 0.3 + 17.0 - t * 0.04)) - 0.5) * 1.8;
    float h = ca_waterHeight(p);
    float hx = ca_waterHeight(p + vec2(e, 0.0));
    float hz = ca_waterHeight(p + vec2(0.0, e));
    // La inclinacion de cada pixel de la ola (su "normal"), a partir de lo que cambia la altura con el pixel de al lado
    float slope = 0.5 + 0.3 * wind;
    vec3 n = normalize(vec3(-(hx - h) / e * slope, 1.0, -(hz - h) / e * slope));
    ca_waveNormal = n;
    vec3 L = normalize(ca_LightDir);
    vec3 c = color.rgb;

    // 1) Luz y sombra: la cara de la ola que mira hacia el sol, mas clara; la de detras, mas oscura. En escalones (como pixel art)
    float tilt = clamp((dot(n, L) - L.y) * 4.0, -1.0, 1.0);
    float band = floor(tilt * 3.0 + 0.5) / 3.0;
    // ... y las crestas un poco mas claras que los valles (4 tonos)
    float crest = floor(clamp(h, 0.0, 0.99) * 4.0) / 3.0;
    c *= 1.0 + (band * 0.3 + (crest - 0.45) * 0.3) * k;

    // 2) El reflejo del cielo en las caras de las olas que miran a lo lejos (mas cuanto mas rasante se mira)
    float fres = pow(1.0 - clamp(dot(n, -dir), 0.0, 1.0), 4.0);
    c = mix(c, c * 1.35 + vec3(0.04, 0.07, 0.09) * light, fres * 0.55 * k);
    color.a = mix(color.a, min(color.a + 0.2, 1.0), fres * k);

    // 3) Los destellos del sol (o de la luna) en las olas: pixeles sueltos que centellean
    vec3 r = reflect(dir, n);
    float sp = max(dot(r, L), 0.0);
    float glint = step(0.992 - 0.012 * wind, sp) + step(0.95, sp) * 0.3;
    glint *= step(0.4, ca_hash(floor(px * 16.0) + floor(ca_WavesRun.x * 12.0) * 1.37));
    glint *= smoothstep(0.0, 0.15, L.y);
    // (solo donde llega la luz del cielo: en una cueva o bajo techo no hay sol que reflejar; antes salian destellos blancos bajo tierra)
    glint *= smoothstep(0.5, 0.95, ca_LightUv.y);
    c += ca_LitTint * glint * 0.85 * k * light;

    // 4) Espuma en las crestas cuando sopla fuerte (tormenta, vendaval): manchas blancas pixeladas en lo mas alto de las olas
    float capLine = 0.8 - 0.2 * clamp(wind - 0.5, 0.0, 1.0);
    if (flowing < 0.5 && wind > 0.5 && h > capLine) {
        float cap = step(0.5, ca_noise(px * 4.0 + vec2(t * 0.4, -t * 0.3))) * smoothstep(0.5, 0.8, wind);
        c = mix(c, vec3(0.92, 0.97, 1.0) * light, cap * 0.8 * min(k, 1.0));
        color.a = mix(color.a, 0.95, cap * 0.8 * min(k, 1.0));
    }

    // 5) Anillos de lluvia (solo a cielo abierto)
    if (ca_WavesInfo.x > 0.0) {
        float sky = smoothstep(0.85, 0.95, ca_LightUv.y);
        float ring = max(ca_rainRing(px, t, 0.0), ca_rainRing(px, t * 1.13, 0.5));
        c = mix(c, c * 1.4 + vec3(0.07, 0.09, 0.1) * light, ring * sky * ca_WavesInfo.x * fade * 0.8);
    }
    color.rgb = c;
    return color;
}

// ---- LAS OLAS EN ESTILO PIXEL ----
// Las olas en estilo pixel: la altura en 4 escalones, la luz en 3 tonos (cara al sol / plana / de espaldas), el brillo del cielo en
// pocos escalones y los destellos del sol en cuadraditos de 2x2 pixeles que se encienden a saltos por el camino del sol
vec4 ca_wavesPixel(vec4 color, vec3 dir, float dist, vec3 world, float light, float calm, float flowing) {
    float fade = 1.0 - smoothstep(36.0, 90.0, dist);
    float k = ca_Waves.x * fade * calm;
    if (k <= 0.0) {
        return color;
    }
    float t = ca_WavesInfo.w;
    float wind = ca_wWind;
    float e = 1.0 / 16.0;
    vec2 px = (floor(world.xz * 16.0) + 0.5) * e;
    // Las ondas se tuercen un poco, pero QUIETAS (sin el tiempo): asi solo cambia un pixel cuando la ola avanza de verdad
    vec2 p = px + (vec2(ca_noise(px * 0.3), ca_noise(px * 0.3 + 17.0)) - 0.5) * 1.8;
    float h = ca_waterHeight(p);
    float hx = ca_waterHeight(p + vec2(e, 0.0));
    float hz = ca_waterHeight(p + vec2(0.0, e));
    float slope = 0.5 + 0.3 * wind;
    vec3 n = normalize(vec3(-(hx - h) / e * slope, 1.0, -(hz - h) / e * slope));
    // (la inclinacion, en escalones y mas suave que la de verdad: el reflejo queda casi como un espejo, que solo se desplaza un poco
    // por manchas cuadradas, sin ondas suaves)
    vec2 tiltQ = floor(n.xz * 5.0 + 0.5) / 5.0;
    ca_waveNormal = normalize(vec3(tiltQ.x * 0.3, 1.0, tiltQ.y * 0.3));
    vec3 L = normalize(ca_LightDir);
    vec3 c = color.rgb;

    // 1) Luz y sombra en SOLO 3 tonos (como una paleta de pixel art): oscuro (valle o de espaldas al sol), el del agua, y claro (cresta
    //    o cara al sol). Se suman la inclinacion y la altura y se redondea a -1, 0 o 1
    float tilt = clamp((dot(n, L) - L.y) * 4.0, -1.0, 1.0);
    float crest = floor(clamp(h, 0.0, 0.99) * 4.0) / 3.0;
    // (casi todo queda en el tono del agua: el claro solo en lo alto de las crestas que miran al sol y el oscuro en lo hondo de los
    // valles de espaldas)
    float s = tilt * 0.6 + (crest - 0.45) * 1.2;
    float tone = step(0.5, s) - step(s, -0.45);
    c *= 1.0 + tone * 0.16 * k;

    // 2) El brillo del cielo a lo lejos (mas cuanto mas rasante se mira): se mide con el agua plana, asi no sale un tablero de pixeles
    //    sueltos. GRADUAL: depende del angulo desde los ojos, y en escalones cada franja dibujaba un aro alrededor de la camara
    float fres = pow(1.0 - clamp(-dir.y, 0.0, 1.0), 4.0);
    c = mix(c, c * 1.35 + vec3(0.04, 0.07, 0.09) * light, fres * 0.55 * k);
    color.a = mix(color.a, min(color.a + 0.2, 1.0), fres * k);

    // 3) Los destellos del sol: cuadraditos de 2x2 pixeles en las crestas, por donde se refleja el sol, que se encienden y se apagan a
    //    saltos (mas a menudo cuanto mas viento). Dos tonos: los mas cerca del camino del sol, enteros; los de alrededor, a medias
    vec2 square = floor(world.xz * 8.0);
    // (al ritmo de las olas: con calma, alguno de vez en cuando; con viento, sin parar)
    float ts = floor(ca_WavesRun.x * 7.0);
    // (la direccion de la mirada hacia el CENTRO del cuadradito: asi el cuadradito entero se enciende o no, sin cortes)
    vec2 squareCenter = (square + 0.5) / 8.0;
    vec3 squareDir = normalize(vec3(squareCenter.x - ca_WaterCam.x, ca_RelPos.y, squareCenter.y - ca_WaterCam.z));
    vec3 rFlat = reflect(squareDir, vec3(0.0, 1.0, 0.0));
    float path = max(dot(rFlat, L), 0.0);
    float near = step(0.985 - 0.02 * wind, path);
    float around = step(0.93 - 0.04 * wind, path);
    float lucky = step(0.85 - 0.35 * max(ca_wAmp, ca_wFlow), ca_hash(square + ts * 1.37)) * step(0.3, crest);
    float glint = lucky * (near + (around - near) * 0.5);
    glint *= smoothstep(0.0, 0.15, L.y);
    // (solo donde llega la luz del cielo: en una cueva o bajo techo no hay sol que reflejar)
    glint *= smoothstep(0.5, 0.95, ca_LightUv.y);
    c += ca_LitTint * glint * 0.75 * min(k, 1.0) * light;

    // 4) Espuma en las crestas con viento fuerte: manchas de pixeles que cambian a saltos
    float capLine = 0.8 - 0.2 * clamp(wind - 0.5, 0.0, 1.0);
    if (flowing < 0.5 && wind > 0.5 && h > capLine) {
        float tc = floor(t * 4.0) / 4.0;
        float cap = step(0.5, ca_noise(px * 4.0 + vec2(tc * 0.4, -tc * 0.3))) * step(0.65, wind);
        c = mix(c, vec3(0.92, 0.97, 1.0) * light, cap * 0.8 * min(k, 1.0));
        color.a = mix(color.a, 0.95, cap * 0.8 * min(k, 1.0));
    }

    // 5) Anillos de lluvia (ya son de 1 pixel; el tiempo, a saltos)
    if (ca_WavesInfo.x > 0.0) {
        float sky = step(0.9, ca_LightUv.y);
        float tr = floor(t * 12.0) / 12.0;
        float ring = max(ca_rainRing(px, tr, 0.0), ca_rainRing(px, tr * 1.13, 0.5));
        ring = floor(ring * 2.0 + 0.5) / 2.0;
        c = mix(c, c * 1.4 + vec3(0.07, 0.09, 0.1) * light, ring * sky * ca_WavesInfo.x * fade * 0.8);
    }
    color.rgb = c;
    return color;
}

// ---- LOS REFLEJOS: se sigue el rayo reflejado por la pantalla ("screen space reflections") ----
// Desde el punto del agua (start, respecto a la camara) se avanza en la direccion reflejada r con pasos cada vez mas largos. En cada
// paso se mira en la profundidad copiada si ese punto ya esta DETRAS de lo que se ve: entonces el rayo ha chocado con algo (un arbol,
// la orilla, un mob) y se toma su color de la copia de la escena. Si se sale de la pantalla o no choca con nada: el color del cielo
float ca_reflFound = 0.0;

vec2 ca_reflUv(vec3 q) {
    vec4 clip = ca_ViewProj * vec4(q, 1.0);
    if (clip.w <= 0.05) {
        return vec2(-1.0);
    }
    return clip.xy / clip.w * 0.5 + 0.5;
}

vec3 ca_reflection(vec3 start, vec3 r) {
    vec3 fallback = mix(ca_ReflFog.rgb, ca_ReflSky.rgb, smoothstep(0.02, 0.45, r.y));
    ca_reflFound = 0.0;
    float stepLen = 0.35;
    float travelled = 0.0;
    float steps = ca_Refl.y;
    vec2 lastUv = vec2(-1.0);
    for (int i = 0; i < 24; i++) {
        if (float(i) >= steps) {
            break;
        }
        float before = travelled;
        travelled += stepLen;
        stepLen *= 1.32;
        vec3 q = start + r * travelled;
        vec2 uv = ca_reflUv(q);
        if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
            break;
        }
        lastUv = uv;
        float d = textureLod(ca_SceneDepth, uv, 0.0).r;
        float scene = ca_viewDistance(uv, d);
        float here = length(q);
        if (d < 0.99999 && scene < here) {
            // Choca, si lo que tapa esta cerca del rayo (si esta mucho mas delante, es otra cosa que tapa la vista: no se sabe que hay)
            if (here - scene > (travelled - before) * 2.0 + 0.6) {
                return fallback;
            }
            // Se afina el punto de choque entre este paso y el anterior
            float lo = before;
            float hi = travelled;
            for (int j = 0; j < 4; j++) {
                float mid = (lo + hi) * 0.5;
                vec3 m = start + r * mid;
                vec2 muv = ca_reflUv(m);
                if (ca_viewDistance(muv, textureLod(ca_SceneDepth, muv, 0.0).r) < length(m)) {
                    hi = mid;
                } else {
                    lo = mid;
                }
            }
            vec2 hit = ca_reflUv(start + r * hi);
            // Cerca de los bordes de la pantalla se va pasando al cielo (si no, el reflejo se cortaria de golpe)
            vec2 edge = min(hit, 1.0 - hit);
            float keep = smoothstep(0.0, 0.08, min(edge.x, edge.y));
            ca_reflFound = keep;
            return mix(fallback, textureLod(ca_SceneColor, hit, 0.0).rgb, keep);
        }
    }
    // No ha chocado: si el rayo acaba sobre el cielo de la pantalla, ese cielo (con su color real); si no, el color calculado
    if (lastUv.x >= 0.0 && textureLod(ca_SceneDepth, lastUv, 0.0).r >= 0.99999) {
        vec2 edge = min(lastUv, 1.0 - lastUv);
        return mix(fallback, textureLod(ca_SceneColor, lastUv, 0.0).rgb, smoothstep(0.0, 0.08, min(edge.x, edge.y)));
    }
    return fallback;
}

// La distancia (aprox., en bloques) desde p hasta la orilla mas cercana: se prueba a 0.5, 1, 1.5... bloques y luego se afina. 9 = lejos
float ca_shoreDistance(vec3 p) {
    float prev = 0.0;
    for (int i = 1; i <= 7; i++) {
        float r = float(i) * 0.5;
        if (ca_shoreNear(p, r, 4) > 0.5) {
            float lo = prev;
            float hi = r;
            for (int j = 0; j < 2; j++) {
                float mid = (lo + hi) * 0.5;
                if (ca_shoreNear(p, mid, 4) > 0.5) {
                    hi = mid;
                } else {
                    lo = mid;
                }
            }
            return hi;
        }
        prev = r;
    }
    return 9.0;
}

// LA TEXTURA DEL AGUA de Minecraft es una animacion que va siempre al mismo ritmo, haga viento o no: con el agua en calma parecia que hubiera olas.
// Aqui se aclara o se oscurece cada pixel hacia el tono medio de la textura, mas cuanto mas quieta esta el agua (k: de 0 a 1)
vec3 ca_calmTexture(vec3 color, float k) {
    vec3 mean = vec3(0.0);
    for (int i = 0; i < 9; i++) {
        vec2 at = (vec2(mod(float(i), 3.0), floor(float(i) / 3.0)) + 0.5) / 3.0;
        mean += textureLod(u_BlockTex, mix(ca_WaterStill.xy, ca_WaterStill.zw, at), 2.0).rgb;
    }
    // (sin salirse de su dibujo: en el borde se colaba el de la textura de al lado)
    vec2 inside = 0.5 / vec2(textureSize(u_BlockTex, 0));
    vec3 here = max(texture(u_BlockTex, clamp(v_TexCoord, ca_WaterStill.xy + inside, ca_WaterStill.zw - inside)).rgb, vec3(0.02));
    return color * mix(vec3(1.0), clamp(mean / 9.0 / here, 0.4, 2.5), k);
}

// EL VOLUMEN DEL OLEAJE: la cara de la ola que mira al sol, mas clara, y la otra, mas oscura; lo alto de la cresta deja pasar la luz (verde azulado), y con
// temporal rompe en espuma. En estilo realista, por pixeles; en pixel, por bloques: cada uno, de un solo tono, mas claro cuanto mas alto
vec4 ca_swellLight(vec4 color, vec3 world, float light) {
    vec2 px = world.xz;
    vec2 rel = ca_RelPos.xz;
    bool blocks = ca_ShoreAt.w > 0.5;
    px = (floor(world.xz * 16.0) + 0.5) / 16.0;
    if (blocks) {
        rel += floor(world.xz) + 0.5 - world.xz;
    } else {
        rel += px - world.xz;
    }
    vec3 s = ca_swell(rel + ca_SwellInfo.zw, rel, ca_Waves.zw, ca_WavesTurn.xyz);
    vec3 L = normalize(ca_LightDir);
    vec3 n = normalize(vec3(-s.y, 1.0, -s.z));
    float shade = clamp((dot(n, L) - L.y) * 1.5 + s.x * 0.18, -0.38, 0.42);
    if (blocks) {
        shade = clamp(s.x * 0.4, -0.3, 0.42);
    }
    shade = floor(shade * 16.0 + 0.5) / 16.0;
    float high = floor(smoothstep(0.2, 1.0, s.x) * 5.0 + 0.5) / 5.0;
    color.rgb *= 1.0 + shade;
    color.rgb = mix(color.rgb, vec3(0.22, 0.62, 0.68) * light, high * 0.3);
    // La espuma: en lo alto, a manchas
    float speck = ca_noise(px * 1.3) * 0.6 + ca_noise(px * 4.0 + 9.0) * 0.4;
    float white = step(1.02 - 0.42 * smoothstep(0.35, 1.1, s.x), speck);
    color.rgb = mix(color.rgb, vec3(0.92, 0.97, 1.0) * light, white * 0.85);
    color.a = mix(color.a, 0.95, white * 0.85);
    return color;
}

// La superficie del agua vista desde fuera
vec4 ca_shore(vec4 color, vec4 lit, vec3 normal, float flowing) {
    float dist = length(ca_RelPos);
    vec3 dir = ca_RelPos / max(dist, 0.001);
    // Lo iluminado que esta este punto (de dia o de noche, al sol o a la sombra): la espuma no brilla en la oscuridad. Es la luz del mapa
    // de luz de Minecraft por lo que oscurece la sombra, SIN el color del agua (el azul del bioma va en v_Color: la espuma saldria gris)
    vec3 lightMap = texture(u_LightTex, ca_LightUv).rgb;
    float shade = max(lit.r, max(lit.g, lit.b)) / max(max(v_Color.r, max(v_Color.g, v_Color.b)), 0.001);
    float light = clamp(max(lightMap.r, max(lightMap.g, lightMap.b)) * shade, 0.0, 1.0);
    float t = ca_Water.y;
    vec3 world = ca_RelPos + ca_WaterCam.xyz;
    // Cuantos pixeles de textura (1/16 de bloque) caben en un pixel de la pantalla. Las causticas y la espuma van por pixeles de textura: si
    // uno es mas pequeno que un pixel de pantalla (desde lo alto o lejos) salen como GRANO blanco que parpadea (2026-12-25, foto del
    // usuario desde lo alto: un disco de puntitos blancos en el agua). Entonces se van apagando. (Calculado aqui, fuera de los "if")
    float texels = length(fwidth(world.xz)) * 16.0;
    float detail = 1.0 - smoothstep(0.25, 0.75, texels);
    // thick: cuantos bloques de agua atraviesa la mirada hasta el fondo (o hasta lo que haya dentro); depth: lo hondo que es (en vertical)
    float depth = 100.0;
    float thick = 100.0;
    if (ca_WavesInfo.z > 0.5) {
        vec2 uv = gl_FragCoord.xy * ca_ScreenSize;
        float behind = ca_viewDistance(uv, textureLod(ca_SceneDepth, uv, 0.0).r);
        thick = max(behind - ca_viewDistance(uv, gl_FragCoord.z), 0.0);
        depth = thick * abs(dir.y);
    }
    // Las olas, solo en la cara de arriba (las de los lados de una cascada no). Junto a la orilla, donde cubre poco, el agua esta mas
    // tranquila
    // (la direccion en que corre el agua: la de su textura, que siempre avanza hacia abajo, hacia las v mayores. Calculada fuera de los "if")
    vec2 px1 = dFdx(world.xz);
    vec2 px2 = dFdy(world.xz);
    vec2 tv = vec2(dFdx(v_TexCoord.y), dFdy(v_TexCoord.y));
    vec2 falling = vec2(tv.x * px2.y - tv.y * px1.y, tv.y * px1.x - tv.x * px2.x) * sign(px1.x * px2.y - px1.y * px2.x);
    falling /= max(length(falling), 1.0e-12);
    if (ca_Waves.x > 0.0 && flowing > 0.5 && normal.y < 0.5) {
        color = ca_fall(color, mix(world.x, world.z, step(0.5, abs(normal.x))), world.y, dist, light);
    }
    if (ca_Waves.x > 0.0 && normal.y > 0.5) {
        ca_waterKind((floor(world.xz * 16.0) + 0.5) / 16.0, flowing, falling);
        if (flowing < 0.5) {
            color.rgb = ca_calmTexture(color.rgb, 0.85 * (1.0 - 0.75 * ca_wAmp) * min(ca_Waves.x, 1.0));
        }
        float calm = 0.3 + 0.7 * smoothstep(0.3, 3.0, depth);
        if (ca_pixelStyle() > 0.5) {
            color = ca_wavesPixel(color, dir, dist, world, light, calm, flowing);
        } else {
            color = ca_waves(color, dir, dist, world, light, calm, flowing);
        }
        if (flowing < 0.5 && (ca_SwellInfo.x > 0.0 || ca_ShoreAt.z > 1.5)) {
            color = ca_swellLight(color, world, light);
        }
    }
    // Los reflejos (en la cara de arriba). Mirando hacia abajo casi no se refleja nada (se ve el fondo); a ras del agua, casi todo
    if (ca_Refl.x > 0.0 && ca_WavesInfo.z > 0.5 && normal.y > 0.5) {
        vec3 n = ca_waveNormal;
        // Con el estilo pixel, el rayo sale del CENTRO del pixel de textura (1/16 de bloque): todo el pixel refleja lo mismo
        vec3 start = ca_RelPos;
        vec3 rdir = dir;
        if (ca_pixelStyle() > 0.5) {
            vec2 pxc = (floor(world.xz * 16.0) + 0.5) / 16.0;
            start = vec3(pxc.x - ca_WaterCam.x, ca_RelPos.y, pxc.y - ca_WaterCam.z);
            rdir = normalize(start);
        }
        vec3 r = reflect(rdir, n);
        // (que no se meta bajo el agua: con olas muy inclinadas el rayo podria apuntar hacia abajo)
        r.y = max(r.y, 0.02);
        r = normalize(r);
        float grazing = 1.0 - clamp(dot(n, -rdir), 0.0, 1.0);
        // (estilo pixel: la fuerza del reflejo se mide con el agua plana: cambia por franjas, no pixel a pixel)
        grazing = mix(grazing, 1.0 - clamp(-rdir.y, 0.0, 1.0), ca_pixelStyle());
        float fres = 0.06 + 0.94 * pow(grazing, 4.0);
        // SEGUIR EL RAYO ES LO MAS CARO DEL AGUA. Si el reflejo no va a llegar a notarse (mirando hacia abajo, en el estilo pixel
        // su fuerza empieza desde cero justo en "least": sin corte), no se sigue: la imagen es la misma
        float most = fres * ca_Refl.x;
        float least = mix(0.01, 0.07, ca_pixelStyle());
        vec3 refl = vec3(0.0);
        if (most >= least || ca_Refl.w < 0.5) {
            refl = ca_reflection(start + vec3(0.0, 0.02, 0.0), r);
        }
        // (de noche y a la sombra el cielo reflejado tambien se oscurece; lo que se refleja de la escena ya viene con su luz)
        refl = mix(refl * max(light, 0.15), refl, ca_reflFound);
        // Donde no llega la luz del cielo (cuevas, bajo techo), si el rayo no choca con nada no hay "cielo" que reflejar: sin reflejo se ve el
        // agua con su luz (la de las antorchas). Antes reflejaba un cielo oscurecido y el agua de las cuevas salia casi negra
        float skyVis = smoothstep(0.3, 0.9, ca_LightUv.y);
        float amount = fres * ca_Refl.x * mix(ca_reflFound, 1.0, skyVis);
        // Estilo pixel: lo que se refleja de la escena, en pocos tonos. El cielo no: su color depende del angulo y saldrian aros
        if (ca_pixelStyle() > 0.5) {
            float rl = max(dot(refl, vec3(0.2126, 0.7152, 0.0722)), 0.0001);
            refl *= mix(1.0, (floor(rl * 6.0 + 0.5) / 6.0 + 0.04) / (rl + 0.04), ca_reflFound);
            amount = max(amount - 0.07, 0.0) / 0.93;
            // (cuanto refleja, sin escalones: depende del angulo desde los ojos y salian aros alrededor de la camara)
        }
        color.rgb = mix(color.rgb, refl, amount);
        color.a = mix(color.a, 1.0, amount * 0.8);
    }
    float fade = 1.0 - smoothstep(40.0, 64.0, dist);
    if (fade <= 0.0 || ca_WavesInfo.z < 0.5) {
        return color;
    }

    // Agua clara donde cubre poco: mas transparente (se ve mas el fondo) y apenas mas luminosa
    if (ca_Water.z > 0.0) {
        float shallow = ca_posterize(1.0 - smoothstep(0.3, 2.2, depth), 3.0) * ca_Water.z * fade;
        color.a *= 1.0 - 0.4 * shallow;
        color.rgb = mix(color.rgb, color.rgb * 1.2 + vec3(0.02, 0.05, 0.05) * light, 0.3 * shallow);
    }
    // Causticas en el fondo, vistas a traves del agua (se van apagando con la hondura: hasta ~20 bloques). El dibujo cambia tambien con la altura: si no, en las
    // paredes de debajo del agua (todos sus puntos con la misma x y z) saldria estirado en rayas
    if (ca_Water.w > 0.0) {
        vec3 bottom = world + dir * thick;
        float amount = smoothstep(0.1, 0.5, depth) * (1.0 - 0.6 * smoothstep(3.0, 12.0, depth)) * (1.0 - smoothstep(12.0, 20.0, depth)) * ca_Water.w * fade * detail;
        color.rgb += ca_caustics(bottom.xz + vec2(0.7, 0.45) * bottom.y, t) * amount * 0.55 * light;
    }
    // Espuma junto a lo que sale del agua (la orilla, un bloque, un mob...). Se mira alrededor de este punto pixelado a 1/16 de bloque,
    // asi la espuma va por pixeles como las texturas
    if (ca_Water.x > 0.0) {
        vec2 px = (floor(world.xz * 16.0) + 0.5) / 16.0;
        vec3 p = vec3(px.x - ca_WaterCam.x, ca_RelPos.y, px.y - ca_WaterCam.z);
        // (con el estilo pixel, la espuma se mueve a saltos)
        t = ca_stepTime(t, 8.0);
        float n = ca_noise(px * 1.5 + vec2(t * 0.12, t * 0.05));
        float n2 = ca_noise(px * 3.1 - vec2(t * 0.07, t * 0.15));
        float foam = 0.0;
        float glow = 0.0;
        // 1) Una linea blanca fina y nitida pegada a la orilla (1 o 2 pixeles de textura), siempre
        if (ca_shoreNear(p, 0.06 + 0.06 * n, 8) > 0.5) {
            foam = 1.0;
        } else {
            // 2) Junto a la orilla, una franja de agua mas clara (como la espuma ya deshecha)
            if (ca_shoreNear(p, 0.4, 4) > 0.5) {
                glow = 1.0;
            }
            // 3) La ola: otra linea fina que se aleja de la orilla y vuelve (cada tramo de orilla a su ritmo), con algun hueco. Es la
            // franja que esta a menos de "wave" de la orilla pero no a menos de "wave - 0.08"
            float lap = 0.5 + 0.5 * sin(t * 1.2 + n * 5.0);
            float wave = 0.18 + 0.4 * lap;
            if (ca_shoreNear(p, wave, 4) > 0.5 && ca_shoreNear(p, wave - 0.08, 4) < 0.5) {
                foam = 0.7 * step(0.25, n2);
            }
        }
        // 4) LAS OLAS QUE ROMPEN en la costa (con las olas encendidas): una cresta de espuma viene desde ~3 bloques mar adentro, se
        // ensancha y se deshace al acercarse, choca contra la orilla con un golpe de espuma, y lo que queda se disuelve mientras llega la
        // siguiente. Cada tramo de costa lleva su propio ritmo (ruido muy ancho), y con viento llegan mas seguidas
        if (ca_Waves.x > 0.0 && normal.y > 0.5 && flowing < 0.5 && foam < 1.0 && (depth < 4.5 || ca_shoreNear(p, 1.0, 4) > 0.5)) {
            float sd = ca_shoreDistance(p);
            if (sd < 8.0) {
                float windy = clamp(ca_Waves.y, 0.0, 1.2);
                float period = 6.0 - 2.0 * windy;
                float s = fract(t / period + ca_noise(px * 0.15 + 3.7) * 2.5);
                float reach = 2.8 + 0.6 * windy;
                float front = reach * (1.0 - s);
                float width = 0.12 + 0.3 * s * s;
                float power = min(ca_Waves.x, 1.0) * (0.75 + 0.25 * windy);
                // La cresta: se rompe en trozos cada vez mas grandes (huecos) segun se acerca
                float crestFoam = step(front, sd) * step(sd, front + width) * step(0.04 + 0.26 * s, n2) * smoothstep(0.0, 0.2, s);
                // Detras de la cresta, el agua revuelta y mas clara
                float trail = step(front + width, sd) * (1.0 - smoothstep(0.0, 1.2, sd - front - width)) * (0.4 + 0.6 * s);
                // El golpe: al llegar (final del ciclo) la espuma cubre la franja de la orilla, y al empezar el siguiente se disuelve
                float hitting = smoothstep(0.82, 0.97, s);
                float leftover = 1.0 - smoothstep(0.0, 0.3, s);
                float burst = step(sd, 0.25 + 0.6 * hitting + 0.45 * leftover) * max(hitting, leftover * step(0.35 + 0.5 * (s / 0.3), n));
                foam = max(foam, max(crestFoam, burst) * power);
                glow = max(glow, trail * power);
            }
        }
        float k = ca_Water.x * fade;
        color.rgb = mix(color.rgb, color.rgb * 1.25 + vec3(0.1, 0.16, 0.16) * light, 0.6 * glow * k * (0.2 + 0.8 * detail));
        // En escalones, como los colores de las texturas de Minecraft
        foam = floor(foam * k * 4.0 + 0.5) / 4.0;
        // (estilo pixel: solo espuma entera o a medias, en bloquecitos)
        foam = mix(foam, floor(foam * 2.0 + 0.5) / 2.0, ca_pixelStyle());
        // (vista de lejos o desde lo alto, la espuma pixelada sale como grano: mas tenue)
        foam *= 0.2 + 0.8 * detail;
        color.rgb = mix(color.rgb, vec3(0.94, 0.98, 1.0) * light, foam);
        color.a = mix(color.a, 0.95, foam);
    }
    return color;
}

// Con la camara bajo el agua: causticas sobre todo lo que se ve (mas en lo que mira hacia arriba y en lo que recibe luz del cielo). En las
// paredes el dibujo se pone sobre la propia pared (si no, saldria estirado en rayas)
vec4 ca_underwater(vec4 color, vec3 normal) {
    float up = clamp(normal.y, 0.0, 1.0) * 0.8 + 0.2;
    // (en lo hondo la luz del cielo llega a 0: el agua la quita bloque a bloque. Por eso hay un minimo)
    float sky = 0.45 + 0.55 * smoothstep(0.08, 0.6, ca_LightUv.y);
    float fade = 1.0 - smoothstep(32.0, 48.0, length(ca_RelPos));
    vec3 world = ca_RelPos + ca_WaterCam.xyz;
    vec2 coord = world.xz;
    if (abs(normal.x) > 0.5) {
        coord = world.zy;
    } else if (abs(normal.z) > 0.5) {
        coord = world.xy;
    }
    // (ademas de aclarar el color, suma un poco de luz propia: asi se ven tambien sobre el fondo oscuro de lo hondo)
    color.rgb += (color.rgb * 0.9 + vec3(0.03, 0.06, 0.07)) * ca_caustics(coord, ca_Water.y) * up * sky * fade * ca_Water.w * 1.8;
    return color;
}

// Lo que se le hace a cada pixel del terreno despues de la luz (lit: la luz que se le ha aplicado)
vec4 ca_water(vec4 color, vec4 lit) {
    // (La direccion de la cara se calcula siempre, fuera de los "if": las derivadas solo son fiables asi)
    vec3 normal = cross(dFdx(ca_RelPos), dFdy(ca_RelPos));
    normal /= max(length(normal), 1.0e-12);
    if (dot(normal, ca_RelPos) > 0.0) {
        normal = -normal;
    }
    vec2 uv = v_TexCoord;
    // (con un poco de margen: Sodium guarda estas coordenadas con 15 bits, y en el borde de cada cuadro de agua se pasaban por muy poco. Esos pixeles no contaban
    // como agua, se quedaban sin olas ni espuma y se veia una linea de puntos entre cuadro y cuadro; mas cuantas mas texturas haya en el juego)
    vec2 slack = vec2(1.5 / 32768.0);
    bool still = all(greaterThanEqual(uv, ca_WaterStill.xy - slack)) && all(lessThanEqual(uv, ca_WaterStill.zw + slack));
    bool flow = all(greaterThanEqual(uv, ca_WaterFlow.xy - slack)) && all(lessThanEqual(uv, ca_WaterFlow.zw + slack));
    if (still || flow) {
        if (ca_WaterCam.w < 0.5) {
            float flowing = 0.0;
            if (flow) {
                flowing = 1.0;
            }
            return ca_shore(color, lit, normal, flowing);
        }
        return color;
    }
    if (ca_WaterCam.w > 0.5 && ca_Water.w > 0.0) {
        return ca_underwater(color, normal);
    }
    return color;
}
