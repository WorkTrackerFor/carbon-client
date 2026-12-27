#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CarbonLiteConfig {
    float Saturation;
    float Contrast;
    float Vignette;
};

layout(location = 0) out vec4 fragColor;

void main(){
    vec3 c = texture(InSampler, texCoord).rgb;

    // Rec.709 luma saturation. 1.0 = unchanged.
    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(luma), c, Saturation);

    // Midpoint contrast. 1.0 = unchanged.
    c = (c - 0.5) * Contrast + 0.5;

    // Soft corner-only vignette: center and crosshair area stay clean (PvP safe).
    vec2 d = texCoord - 0.5;
    c *= 1.0 - Vignette * dot(d, d) * 2.0;

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}