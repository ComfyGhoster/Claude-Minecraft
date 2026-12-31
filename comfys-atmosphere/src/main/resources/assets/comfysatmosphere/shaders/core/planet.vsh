#version 150

// Comfy's Atmosphere: un planeta del cielo fantasioso (o un cometa). Un cuadrado mirando a la camara; en la textura, la posicion dentro
// de el (en radios del planeta: el disco es lo que queda a menos de 1)
in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Up;

out vec2 uv;
out float height;
out vec3 wpos;

void main() {
    uv = UV0;
    wpos = Position;
    height = dot(normalize(Position), Up);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
