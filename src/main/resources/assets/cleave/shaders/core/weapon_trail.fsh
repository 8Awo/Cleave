#version 150

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float u = texCoord.x;
    float v = texCoord.y;

    float life = clamp(vertexColor.a, 0.0, 1.0);
    float age = 1.0 - life;

    float wave = sin(u * 80.0 - age * 7.0) * 0.025
    + sin(u * 173.0 + age * 12.0) * 0.012;

    float center = 0.5 + wave * life;
    float width = 0.8 * sqrt(life);

    if (life <= 0.01 || abs(v - center) > width * 0.5)
    discard;

    fragColor = vec4(0.94, 0.96, 1.0, 0.4);
}