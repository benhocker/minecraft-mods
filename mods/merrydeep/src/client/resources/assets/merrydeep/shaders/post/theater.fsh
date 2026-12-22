#version 330
#extension GL_ARB_separate_shader_objects : require

// House lights down: whatever isn't lit sinks into a purple dark, and whatever is stays as bright as it was.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float bright = max(c.r, max(c.g, c.b)) * 0.4 + dot(c, vec3(0.299, 0.587, 0.114)) * 0.6;
    float lit = smoothstep(0.62, 0.97, bright);
    fragColor = vec4(mix(c * vec3(0.50, 0.42, 0.60), c, lit), 1.0);
}
