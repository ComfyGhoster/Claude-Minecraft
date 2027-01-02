// ---- Comfy's Atmosphere: el terreno con sombras ----
in vec3 ca_RelPos;
in vec2 ca_LightUv;

uniform sampler2D u_LightTex;     // el mapa de luz de Minecraft (16 x 16: luz de bloques x luz del cielo)

// Luz de colores: las fuentes de luz cercanas (posicion respecto a la camara y alcance) y su color
uniform vec4 ca_CLight;           // x: fuerza (0 = apagado), y: cuantas fuentes hay, z: 1 = saltarse lo que no cambia nada
uniform vec4 ca_CLPos[32];
uniform vec4 ca_CLCol[32];

// El color de la luz de bloques de este pixel: la mezcla de los colores de las fuentes que tiene cerca (las cercanas pesan mas). Solo
// tine la luz de bloques que ya trae el pixel: si no le llega (detras de una pared), no hay color que se cuele
vec3 ca_blockLightTint(vec3 rel) {
    if (ca_CLight.x <= 0.0 || ca_CLight.y < 0.5) {
        return vec3(1.0);
    }
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    for (int i = 0; i < 32; i++) {
        if (float(i) >= ca_CLight.y) {
            break;
        }
        float dist = length(ca_CLPos[i].xyz - rel);
        float w = max(0.0, 1.0 - dist / ca_CLPos[i].w);
        w = w * w;
        sum += ca_CLCol[i].rgb * w;
        weights += w;
    }
    if (weights < 0.001) {
        return vec3(1.0);
    }
    vec3 c = sum / weights;
    c = c / max(max(c.r, c.g), max(c.b, 0.001));
    // (desde 2026-12-12) Se SEPARA la luz del pixel en dos partes con el mapa de luz: la del cielo (con la luz de bloques a 0) y la de
    // bloques (lo que sobra). Solo la de bloques cambia de color: se queda con su fuerza pero con el tono puro de la fuente. Antes se
    // multiplicaba TODO por un tinte, y como la luz de Minecraft junto a una antorcha es casi blanca, salia un naranja lavado; ahora sale
    // un naranja vivo, y de dia la luz del sol no se tine
    vec3 full = texture(u_LightTex, ca_LightUv).rgb;
    vec3 skyOnly = texture(u_LightTex, vec2(0.5 / 16.0, ca_LightUv.y)).rgb;
    vec3 blockPart = max(full - skyOnly, vec3(0.0));
    float amount = max(blockPart.r, max(blockPart.g, blockPart.b));
    vec3 wanted = skyOnly + c * amount;
    float k = min(1.0, weights * 2.0) * ca_CLight.x;
    return mix(vec3(1.0), wanted / max(full, vec3(0.02)), k);
}

// La luz de este pixel con las sombras. No se calcula de cero: se multiplica la que ya trae (la de Sodium, con lo que le hayan anadido
// otros mods: luces de colores, el parpadeo del fuego...)
// LUCES DINAMICAS (glow/DynamicLights): lo que da luz y se mueve (la antorcha en la mano, una antorcha tirada, un mob ardiendo...). El
// procesador calcula la luz de cada bloque de una caja de 64 bloques alrededor de la camara (como la de Minecraft: los muros la cortan) y la
// guarda en una textura 3D: RGB = nivel de luz (0-15) de cada canal, ya con el color de la fuente. Aqui se lee en el bloque de aire que
// esta delante de la cara (la posicion + media normal), suavizada entre bloques por la tarjeta grafica
uniform sampler3D ca_DynLight;
uniform vec4 ca_DLInfo;           // x: 1 = encendido, y: parpadeo de las llamas (0,9-1), z: cuanto color (0 = luz normal de Minecraft)
uniform vec4 ca_DLOrigin;         // xyz: la esquina de la caja respecto a la camara, w: lo que mide (bloques)

// Devuelve la luz que hay que SUMAR al pixel (en las mismas unidades que el mapa de luz) y en level el nivel de luz dinamica (0-1)
vec3 ca_dynamicLight(vec3 rel, vec3 normal, vec3 full, out float level) {
    level = 0.0;
    if (ca_DLInfo.x <= 0.0) {
        return vec3(0.0);
    }
    vec3 uvw = (rel + normal * 0.5 - ca_DLOrigin.xyz) / ca_DLOrigin.w;
    if (min(uvw.x, min(uvw.y, uvw.z)) < 0.0 || max(uvw.x, max(uvw.y, uvw.z)) > 1.0) {
        return vec3(0.0);
    }
    vec3 dl = texture(ca_DynLight, uvw).rgb * 15.0 * ca_DLInfo.y;
    float lv = max(dl.r, max(dl.g, dl.b));
    // Solo si es mas fuerte que la luz de bloques que ya tiene el pixel (como Minecraft: gana la luz mas fuerte, no se suman)
    float old = ca_LightUv.x * 16.0 - 0.5;
    if (lv <= old + 0.02) {
        return vec3(0.0);
    }
    level = lv / 15.0;
    // La misma curva de luz de Minecraft (noche, brillo, el parpadeo del mapa de luz): el mapa de luz con ese nivel de bloques
    vec3 lit = texture(u_LightTex, vec2(clamp((lv + 0.5) / 16.0, 0.0, 1.0), ca_LightUv.y)).rgb;
    vec3 added = max(lit - full, vec3(0.0));
    // El color de la fuente: la parte que se suma toma su tono (con la fuerza de la opcion de luz de colores)
    float amount = max(added.r, max(added.g, added.b));
    vec3 tint = dl / max(lv, 0.001);
    return mix(added, tint * amount, ca_DLInfo.z);
}

vec4 ca_light(vec4 vanilla) {
    // LO QUE NO CAMBIA NADA NO SE CALCULA (la imagen es la misma): sin luz de antorchas en este pixel no hay nada que tenir (eran hasta 32 fuentes
    // por pixel); el nivel 0 del mapa de luz esta en 0.5 / 16
    if (ca_LightUv.x > 0.0325 || ca_CLight.z < 0.5) {
        vanilla.rgb *= ca_blockLightTint(ca_RelPos);
    }
    // La direccion de la cara, sacada de como cambia la posicion de un pixel al de al lado (mirando hacia la camara)
    // (dividida por su largo y no con normalize: en una cara vista de canto el largo es 0 y normalize daria un color invalido)
    vec3 faceNormal = cross(dFdx(ca_RelPos), dFdy(ca_RelPos));
    faceNormal /= max(length(faceNormal), 1.0e-12);
    if (dot(faceNormal, ca_RelPos) > 0.0) {
        faceNormal = -faceNormal;
    }
    vec3 lmFull = texture(u_LightTex, ca_LightUv).rgb;
    float dynLevel;
    vec3 dynAdded = ca_dynamicLight(ca_RelPos, faceNormal, lmFull, dynLevel);
    if (dynLevel > 0.0) {
        vanilla.rgb *= (lmFull + dynAdded) / max(lmFull, vec3(0.02));
    }
    // Donde no llega nada de luz del cielo (bajo tierra) no hay sol que tapar: ni sombras, ni nubes, ni su color
    if (ca_LightUv.y < 0.0325 && ca_CloudShadowInfo.w < 0.5 && ca_CLight.z > 0.5) {
        return vanilla;
    }
    // Una cara de espaldas al sol ya esta a la sombra: la nube no la cambia (lejos, donde las sombras se apagan, si)
    vec3 side = abs(faceNormal);
    bool away = ca_CLight.z > 0.5 && ca_Shadow.x > 0.0 && max(side.x, max(side.y, side.z)) >= 0.95 && dot(faceNormal, ca_LightDir) * 3.0 + 0.3 <= 0.0
            && length(ca_RelPos.xz + ca_ShadowOffset.xz) < ca_Shadow.y * 0.75;
    if (!away || ca_CloudShadowInfo.w > 0.5) {
        ca_cloudFactor = ca_cloudSun(ca_RelPos);
    }
    if (ca_CloudShadowInfo.w > 0.5) {
        return vec4((1.0 - ca_cloudFactor) / max(ca_CloudShadowInfo.x, 0.01), ca_CloudShadowInfo.x, 0.2, 1.0);
    }
    if (ca_Shadow.x <= 0.0) {
        // (sin las sombras del terreno, las de las nubes igualmente oscurecen la luz del cielo)
        if (ca_cloudFactor < 0.999) {
            vanilla.rgb *= ca_cloudOnly(lmFull, texture(u_LightTex, vec2(ca_LightUv.x, 0.5 / 16.0)).rgb);
        }
        return vanilla;
    }
    vec3 normal = faceNormal;
    vec3 a = abs(normal);
    bool thin = max(a.x, max(a.y, a.z)) < 0.95;
    // (con la luz dinamica sumada a la parte de bloques: la sombra del sol no la oscurece, igual que a la de una antorcha puesta)
    vec3 full = lmFull + dynAdded;
    vec3 noSky = texture(u_LightTex, vec2(ca_LightUv.x, 0.5 / 16.0)).rgb + dynAdded;
    vec2 levels = vec2(max(ca_LightUv.x, dynLevel), ca_LightUv.y);
    return vec4(vanilla.rgb * ca_lightFactor(ca_RelPos, normal, thin, true, full, noSky, levels), vanilla.a);
}
