#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeExposure;
uniform float SmeContrast;
uniform float SmeSaturation;
uniform vec4 SmeTint;

out vec4 fragColor;

void main() {
    vec4 scene = texture(Sampler0, texCoord0);
    vec3 c = scene.rgb * SmeExposure;
    c = (c - vec3(0.5)) * SmeContrast + vec3(0.5);
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(l), c, SmeSaturation);
    c = mix(c, c * SmeTint.rgb, clamp(SmeTint.a, 0.0, 1.0));
    fragColor = vec4(mix(scene.rgb, clamp(c, 0.0, 1.0), clamp(SmeStrength, 0.0, 1.0)), 1.0);
}
