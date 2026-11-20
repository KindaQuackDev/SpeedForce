#version 150

// SpeedForce radial speed blur.
// - Radial (zoom) blur toward the screen centre whose strength ramps up with distance from the centre, so what you
//   are looking at stays sharp while the periphery streaks.
// - Chromatic aberration: R and B are sampled at slightly different zoom amounts, fringing the edges.
// - A flickering lightning-coloured glow and slight darkening toward the corners.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform float Time;
uniform float Intensity;
uniform float TintR;
uniform float TintG;
uniform float TintB;

out vec4 fragColor;

const int SAMPLES = 14;

void main() {
    vec2 center = vec2(0.5);
    vec2 dir = texCoord - center;
    float dist = length(dir);

    float edge = smoothstep(0.12, 0.72, dist);
    float strength = Intensity * edge;

    vec3 base = texture(DiffuseSampler, texCoord).rgb;
    if (strength < 0.001) {
        fragColor = vec4(base, 1.0);
        return;
    }

    float spread = 0.16 * strength;   // how far toward the centre the blur reaches
    float aberration = 0.018 * strength;

    vec3 acc = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < SAMPLES; i++) {
        float t = float(i) / float(SAMPLES - 1);
        float w = 1.0 - 0.65 * t;
        float s = 1.0 - spread * t;
        acc.r += texture(DiffuseSampler, center + dir * (s - aberration)).r * w;
        acc.g += texture(DiffuseSampler, center + dir * s).g * w;
        acc.b += texture(DiffuseSampler, center + dir * (s + aberration)).b * w;
        total += w;
    }
    vec3 color = acc / total;

    vec3 tint = vec3(TintR, TintG, TintB);
    float flicker = 0.75 + 0.25 * sin(Time * 6.2831 * 3.0 + dist * 9.0);
    float glow = smoothstep(0.38, 0.85, dist) * Intensity * flicker;
    color += tint * glow * 0.28;
    color *= 1.0 - 0.3 * Intensity * smoothstep(0.55, 0.95, dist);

    fragColor = vec4(color, 1.0);
}
