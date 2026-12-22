#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;

uniform float Saturation;

out vec4 fragColor;

void main(){
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    // Rec.601 luma; 1.0 = unchanged, 0.0 = grayscale, >1 = boosted.
    float luma = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 outColor = mix(vec3(luma), c, Saturation);
    fragColor = vec4(outColor, 1.0);
}
