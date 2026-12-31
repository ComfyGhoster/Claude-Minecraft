#version 150

// Comfy's Atmosphere: el ENFOQUE AUTOMATICO del desenfoque de profundidad. Mide la distancia de lo que hay en el centro de la pantalla
// y la mezcla poco a poco con la distancia anterior (asi el enfoque se desplaza suave, no a saltos). Todo en la grafica: 1 pixel.
// La distancia se guarda en dos canales (rojo y verde) para tener mas precision. Sin ternarios
uniform sampler2D Sampler0;     // el enfoque anterior (1 pixel)
uniform sampler2D Sampler1;     // la profundidad de la escena
uniform vec4 Proj;              // z: cerca, w: lejos
uniform vec4 Focus;             // x: rapidez de cambio (0 a 1 por fotograma), y: 1 = empezar de cero, z: distancia fija (tercera persona: el jugador; 0 = no)

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

// La distancia real (en bloques) de un valor de profundidad, con los numeros de la propia matriz de la camara (z = P22, w = P32): asi
// vale aunque otro mod cambie los planos cercano y lejano
void main() {
    // El centro (la media de 5 puntos, y el cielo cuenta como muy lejos)
    float sum = 0.0;
    vec2 pts[5] = vec2[5](vec2(0.5, 0.5), vec2(0.52, 0.5), vec2(0.48, 0.5), vec2(0.5, 0.52), vec2(0.5, 0.48));
    for (int i = 0; i < 5; i++) {
        float raw = texture(Sampler1, pts[i]).r;
        float dist = caLinearDepth(raw, Proj);
        sum += min(dist, 200.0);
    }
    float target = sum / 5.0;
    target = mix(target, Focus.z, step(0.01, Focus.z));
    vec4 old = texture(Sampler0, vec2(0.5));
    float previous = (old.r + old.g / 255.0) * 256.0;
    float value = mix(previous, target, mix(Focus.x, 1.0, Focus.y));
    float v = clamp(value / 256.0, 0.0, 1.0) * 255.0;
    float hi = floor(v);
    fragColor = vec4(hi / 255.0, v - hi, 0.0, 1.0);
}
