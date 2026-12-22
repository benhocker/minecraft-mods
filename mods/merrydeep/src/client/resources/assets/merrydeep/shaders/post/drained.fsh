#version 330
#extension GL_ARB_separate_shader_objects : require

// The paint has gone off: most of the color drains out and what is left goes the color of old plywood.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float luma = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 dull = mix(vec3(luma) * vec3(1.03, 1.0, 0.92), c, 0.42);
    fragColor = vec4(dull * 0.94, 1.0);
}
