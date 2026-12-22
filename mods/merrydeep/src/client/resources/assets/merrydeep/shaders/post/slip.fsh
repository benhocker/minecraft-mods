#version 330
#extension GL_ARB_separate_shader_objects : require

// A badly registered print: the inks slide apart sideways and the hues turn. Brightness is left
// alone, so switching this on and off changes the color of the picture but not how light it is.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float SLIDE = 0.007;
const float TURN = 1.25; // radians round the color wheel

void main() {
    vec3 c = vec3(texture(InSampler, texCoord + vec2(SLIDE, 0.0)).r,
                  texture(InSampler, texCoord).g,
                  texture(InSampler, texCoord - vec2(SLIDE, 0.0)).b);
    float luma = dot(c, vec3(0.299, 0.587, 0.114));
    float i = dot(c, vec3(0.596, -0.274, -0.322));
    float q = dot(c, vec3(0.211, -0.523, 0.312));
    float a = i * cos(TURN) - q * sin(TURN);
    float b = i * sin(TURN) + q * cos(TURN);
    fragColor = vec4(luma + 0.956 * a + 0.621 * b, luma - 0.272 * a - 0.647 * b, luma - 1.106 * a + 1.703 * b, 1.0);
}
