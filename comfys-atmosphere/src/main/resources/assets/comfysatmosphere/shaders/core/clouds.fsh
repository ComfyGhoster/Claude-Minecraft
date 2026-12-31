#version 150

// Comfy's Atmosphere: la LUZ de las nubes de cubos. Desde 2026-12-21 BLOQUE A BLOQUE: cada cara de cada cubo lleva un solo tono
// (sin degradados): arriba la mas clara, los lados en tono medio (algo mas claros hacia el sol), abajo la mas oscura, y cada cubo
// se oscurece segun lo tapado que esta (los cubos que tiene encima y al lado) y la nube que atraviesa la luz del sol hasta llegarle
// (lo calcula CloudMesher). La sombra toma el azul del cielo (idea del aspecto de Trace, escrita desde cero).
// Con la distancia se mezclan con el color del cielo y en el borde lejano se desvanecen. Sin operadores ternarios (Veil, de Sable)
uniform vec3 SunDir;
uniform vec3 LitColor;
uniform vec3 ShadeColor;
uniform vec3 SkyColor;
// x = donde empieza a desvanecerse, y = donde ya no se ve (bloques, en horizontal), z = fuerza del brillo a contraluz
uniform vec4 Fade;
// La neblina lejana del ESTILO VISUAL (rgb; w = su fuerza, 0 = estilo sin neblina) y, en x de StyleFar, la distancia de dibujado. Las nubes
// mas alla de esa distancia se dibujan con la profundidad pegada al fondo y la mezcla final las toma por CIELO (no les pone la neblina):
// se la pone aqui, igual que la mezcla final a las cercanas
uniform vec4 StyleHaze;
uniform vec4 StyleFar;

in vec3 relPos;
in vec4 vertexColor;
in vec3 normal;

out vec4 fragColor;

float lum(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec3 n = normalize(normal);
    // TODO ENTRA PLANO POR CARA (CloudMesher pone los mismos valores en las 4 esquinas): rojo, a que altura de la capa llega la cima de
    // la columna (0 base, 1 torre alta); verde, lo despejado que esta ese cubito (1 al aire, 0 muy encerrado: cubitos encima y al lado);
    // azul, luz del sol que le llega (1 plena, 0 nada); alfa, lo fina que es la nube ahi (1 una capa fina, 0 muy gruesa)
    float height = vertexColor.r;
    float occlusion = vertexColor.g;
    float trans = vertexColor.b;
    float thin = vertexColor.a;
    vec3 view = normalize(relPos);
    float toward = max(dot(view, SunDir), 0.0);
    float lightLevel = max(LitColor.r, max(LitColor.g, LitColor.b));

    // 1) EL TONO DE LA CARA segun hacia donde mira (sin nada que dependa de la camara: asi toda la cara sale de un solo tono):
    //    arriba la mas clara; los lados en tono medio, algo mas claros los que miran hacia el sol; abajo la mas oscura
    vec2 sunFlat = SunDir.xz;
    float sunFlatLen = length(sunFlat);
    float facingSun = dot(n.xz, sunFlat / max(sunFlatLen, 0.001)) * smoothstep(0.03, 0.3, sunFlatLen);
    float isTop = step(0.5, n.y);
    float isBottom = step(0.5, -n.y);
    float isSide = 1.0 - isTop - isBottom;
    float tone = isTop * 1.0 + isBottom * 0.12 + isSide * (0.6 + 0.16 * facingSun);
    // 2) LA SOMBRA PROPIA DE ESE BLOQUE: lo tapado que esta (cubitos encima y al lado), la nube que atraviesa la luz hasta llegarle,
    //    algo mas claras las torres altas y algo mas oscura la base de las nubes gruesas
    tone -= (1.0 - occlusion) * 0.62;
    tone -= (1.0 - trans) * 0.3;
    tone += (height - 0.5) * 0.12;
    tone -= isBottom * (1.0 - thin) * 0.1;
    tone = clamp(tone, 0.0, 1.0);
    // 3) Del tono al color: sombra honda -> sombra -> claro -> luz. Las sombras toman el azul del cielo (con su mismo brillo): por eso el
    //    lado oscuro es azulado y no gris. Los colores de luz y sombra ya traen el amanecer, el atardecer y la noche
    vec3 lit = LitColor;
    vec3 deep = ShadeColor;
    vec3 shade = mix(deep, lit, 0.3);
    vec3 pale = mix(lit, shade, 0.4);
    float skyLum = max(lum(SkyColor), 0.001);
    shade = mix(shade, SkyColor * (lum(shade) / skyLum), 0.6);
    deep = mix(deep, SkyColor * (lum(deep) / skyLum), 0.6);
    vec3 color = mix(deep, shade, clamp(tone / 0.35, 0.0, 1.0));
    color = mix(color, pale, clamp((tone - 0.35) / 0.35, 0.0, 1.0));
    color = mix(color, lit, clamp((tone - 0.7) / 0.3, 0.0, 1.0));
    // 4) A contraluz, las partes finas se encienden un poco (el sol se cuela), doradas al atardecer
    float lining = pow(toward, 6.0) * (0.3 + 0.7 * thin) * 0.6;
    color += LitColor * lining * Fade.z * 1.2;

    float dist = length(relPos.xz);
    float haze = smoothstep(Fade.x * 0.4, Fade.y, dist);
    color = mix(color, SkyColor, haze * 0.45);
    // Casi OPACAS (como nubes dibujadas): solo dejan pasar un poco de cielo en las partes finas
    float opacity = mix(0.97, 0.9, thin);
    opacity = mix(0.985, opacity, smoothstep(0.15, 0.55, lightLevel));
    if (StyleHaze.w > 0.0) {
        float beyond = smoothstep(StyleFar.x * 0.9, StyleFar.x, length(relPos));
        float lumC = lum(color);
        float bright = 1.0 - 0.85 * smoothstep(0.7, 0.95, lumC);
        color = mix(color, StyleHaze.rgb * (0.75 + 0.35 * lumC), beyond * StyleHaze.w * bright);
    }
    // (el desvanecimiento del borde lejano, solo al final)
    float alpha = (1.0 - smoothstep(mix(Fade.x, Fade.y, 0.7), Fade.y, dist)) * opacity;
    // Dentro de una nube (Fade.w): las caras se apagan, asi no se ven los cubitos por dentro; lo que se ve es la niebla espesa
    alpha *= 1.0 - Fade.w;
    if (alpha <= 0.003) {
        discard;
    }
    fragColor = vec4(color, alpha);
}
