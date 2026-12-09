#version 330

#moj_import <minecraft:globals.glsl>

uniform sampler2D InSampler;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(InSampler, gl_FragCoord.xy / ScreenSize).rgb, 1.0);
}
