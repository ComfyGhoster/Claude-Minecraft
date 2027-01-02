#version 150

// Bajo el agua (rehecho el 2026-12-14):
//  1) la imagen ondula un poco, como si se mirase a traves del agua en movimiento
//  2) NIEBLA DEL AGUA por distancia real: lo lejano se funde con el color del agua, tambien lo que esta FUERA del agua (la costa, el
//     cielo). Lo que se ve a traves de la superficie de lado (en angulo rasante) tampoco se ve: en el agua real ahi hay reflexion total
//     y solo se ve agua; mirando hacia arriba (la "ventana" de la superficie) si se ve el exterior
//  3) RAYOS DE LUZ VOLUMETRICOS: en vez de un abanico pegado a la pantalla, se camina por el rayo de vista dentro del agua y en cada
//     punto se mira un dibujo de manchas de luz PROYECTADO A LO LARGO DE LA DIRECCION DEL SOL (refractada al entrar en el agua). Asi
//     los haces son columnas paralelas al sol, fijas en el mundo: convergen hacia el sol por perspectiva, se mueven con la camara y
//     ondulan despacio. Se apagan con la profundidad bajo la superficie, de noche y bajo techo
//  4) iluminacion dramatica: bordes de la pantalla hacia un azul profundo
// (Sin el operador ternario: Veil lo rompe)
uniform sampler2D Sampler0;   // la imagen del mundo
uniform sampler2D Sampler1;   // la profundidad final (con la superficie del agua)
uniform sampler2D Sampler2;   // la profundidad SIN el agua (EntityMask); si no la hay, la misma que Sampler1
uniform vec4 Wave;            // x: tiempo en segundos, y: fuerza de las ondas, z: ancho / alto de la pantalla, w: fuerza de los rayos (0 = nada)
uniform vec4 CamFwd;          // hacia donde mira la camara (mundo)
uniform vec4 CamRight;        // derecha de la camara (mundo)
uniform vec4 CamUp;           // arriba de la camara (mundo)
uniform vec4 Light;           // xyz: hacia donde esta la luz DENTRO del agua (mundo, ya refractada); w: su fuerza
uniform vec4 Proj;            // x: 1/P00, y: 1/P11, z: P22, w: P32
uniform vec4 Fog;             // rgb: color de la niebla del agua, w: distancia (bloques) a la que ya tapa casi dos tercios
uniform vec4 CamPos;          // xyz: posicion de la camara en el mundo (x y z dan la vuelta cada 1024 bloques); w: bloques hasta la superficie

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// Ruido suave en 2D (manchas de luz). (No puede llamarse "noise2": es una funcion propia de GLSL)
float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash2(i);
    float b = hash2(i + vec2(1.0, 0.0));
    float c = hash2(i + vec2(0.0, 1.0));
    float d = hash2(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec2 uv = texCoord;
    float t = Wave.x;
    vec2 p = vec2(uv.x * Wave.z, uv.y);
    vec2 offset = vec2(sin(p.y * 22.0 + t * 1.9) + 0.6 * sin(p.y * 9.0 + p.x * 4.0 - t * 1.1),
            cos(p.x * 18.0 + t * 1.5) + 0.6 * sin(p.x * 7.0 - p.y * 5.0 + t * 1.2)) * 0.0016 * Wave.y;
    vec2 edge = smoothstep(vec2(0.0), vec2(0.04), uv) * smoothstep(vec2(0.0), vec2(0.04), vec2(1.0) - uv);
    offset *= edge.x * edge.y;
    vec3 color = texture(Sampler0, uv + offset).rgb;

    // La direccion de este pixel en el mundo (con los numeros de la propia proyeccion: vale con cualquier campo de vision)
    vec2 ndc = uv * 2.0 - 1.0;
    vec3 ray = CamFwd.xyz + CamRight.xyz * ndc.x * Proj.x + CamUp.xyz * ndc.y * Proj.y;
    float rayLen = length(ray);
    vec3 dir = ray / rayLen;

    // ---- NIEBLA. La profundidad guardada es la distancia "de frente" (eje de la camara): por rayLen, la distancia de verdad
    float dFinal = caLinearDepth(min(texture(Sampler1, uv).r, 0.99999), Proj) * rayLen;
    float dOpaque = caLinearDepth(min(texture(Sampler2, uv).r, 0.99999), Proj) * rayLen;
    // Algo transparente delante de lo solido. Solo cuenta como SUPERFICIE si esta a la altura de la superficie del agua (las burbujas y
    // otras particulas cerca de la camara tambien son transparentes: con ellas salian cuadrados de niebla)
    float front = step(dFinal + 0.3 + dFinal * 0.02, dOpaque);
    float surface = front * step(CamPos.w - 1.5, dFinal * dir.y);
    // (las burbujas, las gotas y demas motas, casi como si no estuvieran: se dibujan sobre el agua iluminada de detras. Contando solo el agua que hay hasta
    // ellas no les llegaba nada de su luz y se veian como cuadraditos negros)
    float mote = front * (1.0 - surface);
    float dist = mix(mix(dOpaque, dFinal, front), dOpaque, mote);
    float fog = 1.0 - exp(-(dist * dist) / (Fog.w * Fog.w));
    // A traves de la superficie: solo se ve el exterior mirando bastante hacia arriba; de lado, agua (reflexion total)
    float window = smoothstep(0.6, 0.85, dir.y);
    fog = max(fog, surface * (1.0 - window) * 0.92);
    color = mix(color, Fog.rgb, clamp(fog, 0.0, 1.0) * (1.0 - 0.45 * mote));

    float strength = Wave.w * Light.w;
    if (strength > 0.001) {
        vec3 s = normalize(Light.xyz);
        // Dos ejes perpendiculares al sol: el dibujo de luz se mira en ese plano (todo lo que esta en una misma linea paralela al sol
        // cae en el mismo punto del dibujo: por eso salen columnas)
        vec3 a = normalize(cross(s, mix(vec3(1.0, 0.0, 0.0), vec3(0.0, 0.0, 1.0), step(0.9, abs(s.x)))));
        vec3 b = cross(s, a);
        // Hasta donde se camina: hasta lo que tapa la vista, como mucho 28 bloques; 16 pasos con un desplazamiento distinto en cada
        // pixel para que no se vean escalones (pequeno: con el paso entero se notaba un grano de rayitas diagonales)
        float maxT = min(dist, 28.0);
        float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) * 0.5 + 0.25;
        float stepT = maxT / 16.0;
        float acc = 0.0;
        for (int i = 0; i < 16; i++) {
            float tt = (float(i) + jitter) * stepT;
            vec3 pos = CamPos.xyz + dir * tt;
            // Bloques bajo la superficie en ese punto: la luz se va perdiendo al bajar
            float below = max(CamPos.w - dir.y * tt, 0.0);
            vec2 q = vec2(dot(pos, a), dot(pos, b)) * 0.42;
            float n = valueNoise(q + vec2(t * 0.07, t * 0.045)) * 0.65 + valueNoise(q * 2.3 - vec2(t * 0.05, -t * 0.08)) * 0.35;
            float shaft = smoothstep(0.57, 0.8, n);
            acc += shaft * exp(-below * 0.055) * exp(-tt * 0.045);
        }
        // (cuanto mas largo el camino por el agua, mas luz se acumula, hasta un tope)
        acc *= stepT / 2.8;
        // Mas fuertes mirando hacia la luz; algo tambien de lado
        float toward = max(dot(dir, s), 0.0);
        float phase = 0.3 + 0.7 * toward * toward + 0.8 * pow(toward, 16.0);
        vec3 lightColor = vec3(0.55, 0.85, 1.0);
        color += lightColor * acc * phase * 0.75 * strength;
        // Un resplandor suave hacia el sol (sin rayas)
        color += lightColor * pow(toward, 6.0) * 0.12 * strength * exp(-CamPos.w * 0.05);

        // Iluminacion dramatica: contraste (lo oscuro mas oscuro, lo claro mas claro) y bordes hundidos en azul profundo
        float lum = dot(color, vec3(0.299, 0.587, 0.114));
        color = mix(color, color * smoothstep(0.0, 0.9, lum) * 1.35, 0.35 * Wave.w);
        vec2 c = uv - 0.5;
        float vignette = 1.0 - smoothstep(0.25, 0.85, length(c * vec2(Wave.z, 1.0) * 0.8));
        color = mix(vec3(0.0, 0.03, 0.08), color, mix(1.0, 0.35 + 0.65 * vignette, Wave.w));
    }
    fragColor = vec4(color, 1.0);
}
