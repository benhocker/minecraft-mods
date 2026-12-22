#version 330
#extension GL_ARB_separate_shader_objects : require

// Emergency lighting: everything is in shades of red, but the red is bright enough to find your way by.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float luma = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 red = vec3(luma * 0.98 + 0.03, luma * 0.36, luma * 0.33);
    fragColor = vec4(mix(red, c, 0.26), 1.0);
}
