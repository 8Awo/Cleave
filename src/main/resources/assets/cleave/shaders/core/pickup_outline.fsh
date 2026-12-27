#version 150

uniform sampler2D MaskColor;
uniform sampler2D MaskDepth;

out vec4 fragColor;

uniform int RADIUS;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);

    if (texelFetch(MaskDepth, pixel, 0).r < 1.0)
    discard;
    ivec2 limit = textureSize(MaskDepth, 0) - 1;

    float nearest = 1.0;
    ivec2 source = pixel;

    for (int y = -RADIUS; y <= RADIUS; y++) {
        for (int x = -RADIUS; x <= RADIUS; x++) {
            ivec2 samplePos = clamp(pixel + ivec2(x, y), ivec2(0), limit);
            float depth = texelFetch(MaskDepth, samplePos, 0).r;

            if (depth < nearest) {
                nearest = depth;
                source = samplePos;
            }
        }
    }
    if (nearest == 1.0)
    discard;

    gl_FragDepth = nearest;
    fragColor = texelFetch(MaskColor, source, 0);
}