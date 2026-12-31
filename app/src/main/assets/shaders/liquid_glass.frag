precision mediump float;
uniform float uTime;
uniform vec2 uResolution;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
void main() {
    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
    vec2 p = uv * vec2(2.0, 3.0) + vec2(uTime * 0.04, uTime * 0.03);
    float n = noise(p) * 0.6 + noise(p * 2.03 + 7.0) * 0.4;
    vec3 deep = vec3(0.02, 0.08, 0.04);
    vec3 green = vec3(0.10, 0.32, 0.15);
    vec3 light = vec3(0.45, 0.80, 0.52);
    vec3 col = mix(deep, green, smoothstep(0.2, 0.8, n));
    col = mix(col, light, smoothstep(0.62, 0.95, n) * 0.5);
    float v = smoothstep(0.95, 0.35, length(uv - 0.5));
    col *= mix(0.55, 1.0, v);
    gl_FragColor = vec4(col, 1.0);
}