#version 150

// Comfy's Atmosphere: la EXPOSICION AUTOMATICA (la adaptacion del ojo). Mide el brillo medio de la imagen (el centro cuenta mas) y lo
// mezcla poco a poco con el anterior: al entrar en una cueva el ojo se va abriendo, al salir al sol se va cerrando. Todo en 1 pixel.
// El brillo se guarda en dos canales (rojo y verde) para tener mas precision. Sin ternarios
uniform sampler2D Sampler0;     // la medida anterior (1 pixel)
uniform sampler2D Sampler1;     // la imagen del mundo
uniform vec4 Exposure;          // x: rapidez al aclararse (0 a 1 por fotograma), y: 1 = empezar de cero, z: rapidez al oscurecerse

in vec2 texCoord;

out vec4 fragColor;

void main() {
    // Una rejilla de 9x9 puntos; los del centro pesan mas (es donde miras)
    float sum = 0.0;
    float weights = 0.0;
    for (int y = 0; y < 9; y++) {
        for (int x = 0; x < 9; x++) {
            vec2 uv = (vec2(float(x), float(y)) + 0.5) / 9.0;
            vec2 p = uv - 0.5;
            float w = 1.0 - 0.7 * smoothstep(0.0, 0.5, length(p));
            float lum = dot(texture(Sampler1, uv).rgb, vec3(0.2126, 0.7152, 0.0722));
            sum += sqrt(lum) * w;
            weights += w;
        }
    }
    float target = sum / weights;
    target = target * target;
    vec4 old = texture(Sampler0, vec2(0.5));
    float previous = old.r + old.g / 255.0;
    // El ojo se adapta mas rapido a la luz que a la oscuridad (como el de verdad)
    float rate = mix(Exposure.z, Exposure.x, step(previous, target));
    float value = mix(previous, target, mix(rate, 1.0, Exposure.y));
    float v = clamp(value, 0.0, 1.0) * 255.0;
    float hi = floor(v);
    fragColor = vec4(hi / 255.0, v - hi, 0.0, 1.0);
}
