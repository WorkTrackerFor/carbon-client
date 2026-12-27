#version 120

uniform sampler2D DiffuseSampler;

uniform float Saturation;
uniform float Contrast;
uniform float Vignette;

varying vec2 texCoord;

void main(){
    vec3 c = texture2D(DiffuseSampler, texCoord).rgb;

    // Rec.709 luma saturation. 1.0 = unchanged.
    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(luma), c, Saturation);

    // Midpoint contrast. 1.0 = unchanged.
    c = (c - 0.5) * Contrast + 0.5;

    // Soft corner-only vignette: center and crosshair area stay clean (PvP safe).
    vec2 d = texCoord - 0.5;
    c *= 1.0 - Vignette * dot(d, d) * 2.0;

    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}