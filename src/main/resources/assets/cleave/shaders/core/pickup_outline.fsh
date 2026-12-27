#version 150

uniform sampler2D MaskColor;
uniform sampler2D MaskDepth;
uniform sampler2D OriginalDepth;

uniform int RADIUS;
uniform int Horizontal;

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);

    if (Horizontal == 0 && texelFetch(OriginalDepth, pixel, 0).r < 1.0)
    discard;

    ivec2 axis = Horizontal == 1 ? ivec2(1, 0) : ivec2(0, 1);
    ivec2 limit = textureSize(MaskDepth, 0) - 1;

    float nearest = 1.0;
    ivec2 source = pixel;

    for (int i = -RADIUS; i <= RADIUS; i++) {
        ivec2 pos = clamp(pixel + i * axis, ivec2(0), limit);
        float depth = texelFetch(MaskDepth, pos, 0).r;

        if (depth < nearest) {
            nearest = depth;
            source = pos;
        }
    }

    if (nearest == 1.0)
    discard;

    gl_FragDepth = nearest;
    fragColor = texelFetch(MaskColor, source, 0);
}