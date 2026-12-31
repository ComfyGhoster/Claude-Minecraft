#version 150

// Comfy's Atmosphere: un planeta-CUBO del cielo fantasioso (6 caras, girado con su propia rotacion). En el color va la posicion del
// punto dentro del cubo (de -1 a 1, guardada como 0 a 1) y en la normal, hacia donde mira la cara en el cielo
in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Up;

out vec3 local;
out vec3 normal;
out float height;

void main() {
    local = Color.rgb * 2.0 - 1.0;
    normal = Normal;
    height = dot(normalize(Position), Up);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
