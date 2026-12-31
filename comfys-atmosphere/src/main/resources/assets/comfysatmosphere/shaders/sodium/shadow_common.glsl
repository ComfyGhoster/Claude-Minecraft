// ---- Comfy's Atmosphere: las SOMBRAS del sol (lo comun al terreno y a las entidades) ----
// (Sin el operador ternario ni texturas como parametro de funciones: algunos mods reescriben el codigo de los shaders y les quitan
// los parentesis, y entonces no compila)
uniform sampler2DShadow ca_ShadowMap;  // el mapa de sombras del terreno
uniform sampler2DShadow ca_EntityMap;  // el de lo que se mueve (entidades, cofres...), cerca de la camara
uniform mat4 ca_ShadowMatrix;          // de "posicion respecto al centro de las sombras" al mapa del terreno
uniform mat4 ca_EntityMatrix;          // ... y al de las entidades
uniform vec3 ca_ShadowOffset;          // la camara menos el centro de las sombras
uniform vec3 ca_LightDir;              // hacia el sol (o hacia la luna de noche)
uniform vec4 ca_Shadow;                // x: cuanto oscurece (0 = apagado), y: radio en bloques, z: 1 = pixeladas, w: margen de profundidad
uniform vec4 ca_EntityShadow;          // x: 1 = hay mapa de entidades, y: su radio, z: su margen de profundidad
uniform vec3 ca_LitTint;               // el color de la luz del sol (mas naranja al amanecer y al atardecer)
uniform vec3 ca_ShadeTint;             // el color de la sombra (un poco azul, la luz del cielo)

// Mira en el mapa del terreno (o en el de las entidades) si el punto p esta a la sombra (0) o al sol (1). Fuera del mapa: al sol
float ca_lookupTerrain(vec3 p) {
    vec3 uvz = (ca_ShadowMatrix * vec4(p, 1.0)).xyz * 0.5 + 0.5;
    if (any(lessThan(uvz, vec3(0.0))) || any(greaterThan(uvz, vec3(1.0)))) {
        return 1.0;
    }
    return texture(ca_ShadowMap, vec3(uvz.xy, uvz.z - ca_Shadow.w));
}

float ca_lookupEntities(vec3 p) {
    vec3 uvz = (ca_EntityMatrix * vec4(p, 1.0)).xyz * 0.5 + 0.5;
    if (any(lessThan(uvz, vec3(0.0))) || any(greaterThan(uvz, vec3(1.0)))) {
        return 1.0;
    }
    return texture(ca_EntityMap, vec3(uvz.xy, uvz.z - ca_EntityShadow.z));
}

// Cuanta luz directa del sol le llega a un punto (rel: respecto a la camara): 0 = a la sombra, 1 = al sol. thin = una planta fina
// (hierba, flores) sin "lado de atras"; snap = sombras pixeladas (solo en los bloques)
float ca_sunlight(vec3 rel, vec3 normal, bool thin, bool snap) {
    // Las caras de espaldas al sol no lo reciben; las que lo reciben de refilon, un poco menos
    float facing = 1.0;
    if (!thin) {
        facing = clamp(dot(normal, ca_LightDir) * 3.0 + 0.3, 0.0, 1.0);
    }
    if (facing <= 0.0) {
        return 0.0;
    }
    // Se separa un poco de la superficie para que no se haga sombra a si misma
    vec3 p = rel + ca_ShadowOffset;
    if (thin) {
        p += ca_LightDir * 0.06;
    } else {
        p += normal * 0.03;
    }
    if (snap && ca_Shadow.z > 0.5) {
        // Sombras PIXELADAS: un solo valor por cada pixel de la textura del bloque (16 x 16 por cara), como el resto de Minecraft
        p = (floor(p * 16.0) + 0.5) / 16.0;
    }
    float lit = ca_lookupTerrain(p);
    if (ca_EntityShadow.x > 0.5) {
        // Cerca de la camara, tambien las sombras de lo que se mueve (desvaneciendose en el borde de su mapa)
        float near = 1.0 - smoothstep(ca_EntityShadow.y * 0.8, ca_EntityShadow.y, length(rel.xz));
        if (near > 0.0) {
            lit = min(lit, mix(1.0, ca_lookupEntities(p), near));
        }
    }
    return facing * lit;
}

// Por cuanto hay que multiplicar la luz de un punto. full: el color del mapa de luz de Minecraft en ese punto; noSky: el mismo sin la
// luz del cielo; levels: su luz de bloques (x) y del cielo (y), de 0 a 1. A la sombra se quita parte de la luz del CIELO (la de las
// antorchas se queda igual, y en las cuevas no cambia nada); encima, el color: calido al sol, frio a la sombra
// La luz del sol que dejan pasar las NUBES en este punto (1 = ninguna nube encima; la pone ca_light o ca_entityFactor con ca_cloudSun)
float ca_cloudFactor = 1.0;

// SOMBRAS DE LAS NUBES (CloudShadows): un mapa 2D de lo cubierto que esta el cielo, ya muy difuminado en Java (desenfoque gaussiano
// grande: la penumbra es un degradado ancho, sin ninguna linea ni forma en el borde). R: lo que tapa ahora; B: lo que tapaba el mapa
// anterior (se pasa de uno a otro poco a poco, sin saltos al refrescar); G: a que altura esta la nube. Cada punto mira hacia el sol hasta
// la altura de SU nube y lee cuanto la tapa ahi. Lo usan el terreno (por pixel) y las entidades (por vertice)
uniform sampler2D ca_CloudShadow;
uniform vec4 ca_CloudShadowInfo;  // x: fuerza (0 = apagado), y: lo que mide el mapa (bloques), z: altura media de las nubes respecto a la camara, w: prueba
uniform vec4 ca_CloudShadowMap;   // xy: esquina del mapa respecto a la camara; zw: hacia el sol (x/y, z/y)
uniform vec4 ca_CloudShadowSoft;  // x: bloques por pixel del mapa, z: del mapa anterior (0) al nuevo (1), w: base de las nubes respecto a la camara

// Lectura BICUBICA (B-spline) con 4 lecturas bilineales: entre los pixeles del mapa la curva es suave (sin las esquinas en forma de
// rombo de la lectura bilineal) y no se usan mipmaps (sin bandas ni manchas)
vec4 ca_cloudTex(vec2 uv) {
    float res = ca_CloudShadowInfo.y / ca_CloudShadowSoft.x;
    vec2 st = uv * res - 0.5;
    vec2 i = floor(st);
    vec2 f = st - i;
    vec2 f2 = f * f;
    vec2 f3 = f2 * f;
    vec2 w0 = (1.0 - 3.0 * f + 3.0 * f2 - f3) / 6.0;
    vec2 w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0;
    vec2 w2 = (1.0 + 3.0 * f + 3.0 * f2 - 3.0 * f3) / 6.0;
    vec2 w3 = f3 / 6.0;
    vec2 g0 = w0 + w1;
    vec2 g1 = w2 + w3;
    vec2 h0 = (i - 0.5 + w1 / g0) / res;
    vec2 h1 = (i + 1.5 + w3 / g1) / res;
    vec4 t00 = textureLod(ca_CloudShadow, h0, 0.0);
    vec4 t10 = textureLod(ca_CloudShadow, vec2(h1.x, h0.y), 0.0);
    vec4 t01 = textureLod(ca_CloudShadow, vec2(h0.x, h1.y), 0.0);
    vec4 t11 = textureLod(ca_CloudShadow, h1, 0.0);
    return g0.y * (g0.x * t00 + g1.x * t10) + g1.y * (g0.x * t01 + g1.x * t11);
}

// La luz del sol que dejan pasar las nubes en rel (respecto a la camara): 1 = ninguna nube encima
float ca_cloudSun(vec3 rel) {
    if (ca_CloudShadowInfo.x <= 0.0) {
        return 1.0;
    }
    // 1) A la altura media se lee a que altura esta la nube de ahi (G ya va difuminado: sin saltos en los bordes)
    vec2 p = rel.xz + ca_CloudShadowMap.zw * max(ca_CloudShadowInfo.z - rel.y, 0.0);
    vec2 uv = (p - ca_CloudShadowMap.xy) / ca_CloudShadowInfo.y;
    float h = ca_CloudShadowSoft.w - 48.0 + textureLod(ca_CloudShadow, uv, 0.0).g * 208.0;
    // 2) Con esa altura, el punto de la nube que tapa el sol
    float d = max(h - rel.y, 0.0);
    p = rel.xz + ca_CloudShadowMap.zw * d;
    uv = (p - ca_CloudShadowMap.xy) / ca_CloudShadowInfo.y;
    vec4 t = ca_cloudTex(uv);
    float cover = mix(t.b, t.r, ca_CloudShadowSoft.z);
    // (una curva suave en todo el rango: el centro algo mas lleno, el borde un degradado continuo, sin contorno)
    cover = cover * cover * (3.0 - 2.0 * cover);
    // Fuera del mapa se apaga suave; por encima de las nubes, no hay sombra
    float inside = smoothstep(0.0, 0.08, min(min(uv.x, uv.y), min(1.0 - uv.x, 1.0 - uv.y)));
    float below = smoothstep(0.0, 6.0, h - rel.y);
    return 1.0 - ca_CloudShadowInfo.x * cover * inside * below;
}

// Por cuanto multiplicar la luz cuando NO hay sombras del terreno (solo las de las nubes): baja sobre todo la parte del sol de la luz
// del cielo (queda la del cielo, algo azulada); la de las antorchas no cambia. full / noSky: el mapa de luz con y sin la luz del cielo
vec3 ca_cloudOnly(vec3 full, vec3 noSky) {
    float dark = 1.0 - ca_cloudFactor;
    if (dark <= 0.001) {
        return vec3(1.0);
    }
    vec3 dimmed = noSky + max(full - noSky, vec3(0.0)) * (1.0 - 0.5 * dark);
    return dimmed / max(full, vec3(0.02)) * mix(vec3(1.0), vec3(0.93, 0.97, 1.06), dark);
}

vec3 ca_lightFactor(vec3 rel, vec3 normal, bool thin, bool snap, vec3 full, vec3 noSky, vec2 levels) {
    // Las sombras se desvanecen al llegar al borde de su radio
    float fade = 1.0 - smoothstep(ca_Shadow.y * 0.75, ca_Shadow.y, length(rel.xz + ca_ShadowOffset.xz));
    float sun = 1.0;
    if (fade > 0.0) {
        sun = mix(1.0, ca_sunlight(rel, normal, thin, snap), fade);
    }
    // La sombra de las nubes quita el SOL directo igual que la sombra de un arbol (la misma oscuridad; se queda la luz del cielo, no un
    // gris plano). A la sombra de un arbol o bajo techo la nube no oscurece mas. Y cuenta como sombra para el color frio de abajo
    float sky = 1.0 - ca_Shadow.x * (1.0 - sun * ca_cloudFactor);
    vec3 shaded = noSky + max(full - noSky, vec3(0.0)) * sky;
    sun *= ca_cloudFactor;
    vec3 light = shaded / max(full, vec3(0.02));
    float tint = smoothstep(0.2, 0.95, levels.y) * (1.0 - 0.75 * smoothstep(0.2, 0.9, levels.x));
    return light * mix(vec3(1.0), mix(ca_ShadeTint, ca_LitTint, sun), tint);
}

// Solo para pruebas (ca_EntityShadow.w = 1): rojo = lo que dice el mapa del terreno, verde = el de entidades, azul = la orientacion
vec3 ca_debug(vec3 rel, vec3 normal) {
    vec3 p = rel + ca_ShadowOffset + normal * 0.03;
    return vec3(ca_lookupTerrain(p), ca_lookupEntities(p),
            clamp(dot(normal, ca_LightDir) * 3.0 + 0.3, 0.0, 1.0));
}
