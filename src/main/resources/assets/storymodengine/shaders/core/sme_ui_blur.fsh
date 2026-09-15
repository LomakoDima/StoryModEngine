#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelStep;
uniform float Sigma;

in vec2 vUv;

out vec4 fragColor;

// One axis of a separable gaussian; UiBlur runs it horizontally then vertically. The caller
// downsamples first so Sigma stays small in texels, which keeps the tap count bounded however large
// the requested blur is.
void main() {
    float sigma = max(Sigma, 0.0001);
    int taps = int(min(ceil(sigma * 3.0), 16.0));
    float twoSigmaSquared = 2.0 * sigma * sigma;

    vec4 sum = texture(Sampler0, vUv);
    float weights = 1.0;
    for (int i = 1; i <= taps; i++) {
        float weight = exp(-float(i * i) / twoSigmaSquared);
        vec2 offset = TexelStep * float(i);
        sum += (texture(Sampler0, vUv + offset) + texture(Sampler0, vUv - offset)) * weight;
        weights += 2.0 * weight;
    }
    fragColor = sum / weights;
}
