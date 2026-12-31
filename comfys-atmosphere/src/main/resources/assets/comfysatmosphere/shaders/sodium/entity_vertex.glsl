// ---- Comfy's Atmosphere: las entidades con sombras (por vertice) ----
// LUCES DINAMICAS (glow/DynamicLights): la FUERZA de la luz ya llega en UV2 (el procesador la sube con EntityRendererLightMixin); aqui solo
// se le da el COLOR de la fuente, leyendo la misma caja 3D que el terreno en la posicion del vertice
uniform sampler3D ca_DynLight;
uniform vec4 ca_DLInfo;           // x: 1 = encendido, y: parpadeo, z: cuanto color
uniform vec4 ca_DLOrigin;         // xyz: la esquina de la caja respecto a la camara, w: lo que mide (bloques)

vec3 ca_entityDynTint(vec3 normal, vec3 full, vec3 skyOnly, float blockLevel) {
    if (ca_DLInfo.x <= 0.0 || ca_DLInfo.z <= 0.0) {
        return vec3(1.0);
    }
    vec3 uvw = (Position + normal * 0.3 - ca_DLOrigin.xyz) / ca_DLOrigin.w;
    if (min(uvw.x, min(uvw.y, uvw.z)) < 0.0 || max(uvw.x, max(uvw.y, uvw.z)) > 1.0) {
        return vec3(1.0);
    }
    vec3 dl = textureLod(ca_DynLight, uvw, 0.0).rgb * 15.0;
    float lv = max(dl.r, max(dl.g, dl.b));
    if (lv < 0.5) {
        return vec3(1.0);
    }
    // Cuanto de la luz de bloques de este vertice viene de la luz dinamica (1 = toda)
    float share = clamp(lv / max(blockLevel, 0.5), 0.0, 1.0);
    vec3 c = dl / lv;
    vec3 blockPart = max(full - skyOnly, vec3(0.0));
    float amount = max(blockPart.r, max(blockPart.g, blockPart.b));
    vec3 wanted = skyOnly + c * amount;
    return mix(vec3(1.0), wanted / max(full, vec3(0.02)), ca_DLInfo.z * share);
}

// La luz de este vertice con las sombras, por la que se multiplica la del mapa de luz. Position es su posicion respecto a la camara y
// Normal su direccion (las dos en el mundo, al dibujar el mundo)
vec4 ca_entityFactor(ivec2 uv) {
    vec3 normal = vec3(0.0, 1.0, 0.0);
    if (length(Normal) > 0.0) {
        normal = normalize(Normal);
    }
    vec3 full = texelFetch(Sampler2, uv / 16, 0).rgb;
    vec3 skyOnly = texelFetch(Sampler2, ivec2(0, uv.y / 16), 0).rgb;
    vec3 dyn = ca_entityDynTint(normal, full, skyOnly, float(uv.x) / 16.0);
    vec3 noSky = texelFetch(Sampler2, ivec2(uv.x / 16, 0), 0).rgb;
    // LA SOMBRA DE LAS NUBES tambien en las entidades (y en la mano en primera persona): la misma que en el suelo en ese punto
    ca_cloudFactor = ca_cloudSun(Position);
    if (ca_Shadow.x <= 0.0) {
        return vec4(dyn * ca_cloudOnly(full, noSky), 1.0);
    }
    if (ca_EntityShadow.w > 0.5) {
        return vec4(ca_debug(Position, normal), 1.0);
    }
    return vec4(dyn * ca_lightFactor(Position, normal, false, false, full, noSky, vec2(uv) / 256.0), 1.0);
}
