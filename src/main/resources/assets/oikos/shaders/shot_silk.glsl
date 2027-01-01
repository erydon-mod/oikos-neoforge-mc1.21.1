// Linear reflected yarn tint and weight. Zero on all other atlas tiles.
flat in vec4 oikosSilk;

vec3 oikosSilkLight(vec3 dye, vec3 p, vec3 normalWorld, vec3 sunlight,
                    vec3 sunReach, vec3 illumination) {
    vec3 v = -p * inversesqrt(max(dot(p,p), 1e-8));
    vec3 n = normalWorld * inversesqrt(max(dot(normalWorld,normalWorld), 1e-8));
    if (dot(n,v) < 0.0) n = -n;
    // Preserve a broad cross-light indoors. The actual local light, shadow,
    // emission and AO all come from the pack's diffuse result.
    float direct = clamp(dot(sunReach, vec3(0.333333)), 0.0, 1.0);
    vec3 l = mix(vec3(0.13,0.94,-0.32), sunlight, direct);
    l *= inversesqrt(max(dot(l,l), 1e-8));
    vec3 h = (v+l) * inversesqrt(max(dot(v+l,v+l), 1e-8));
    vec3 t = cross(n, vec3(0.13,1.0,0.52));
    t = dot(t,t) < 0.0001 ? vec3(1.0,0.0,0.0) : normalize(t);
    vec3 b = cross(t,n);
    vec2 slope = vec2(dot(h,t),dot(h,b));
    float warp = exp(-dot(slope*slope, vec2(2.65,12.4)));
    float weft = exp(-dot(slope*slope, vec2(9.6,1.95)));
    float nv = clamp(dot(n,v), 0.0, 1.0);
    float grazing = pow(1.0 - nv, 1.65);
    float turn = 0.24 + 0.64*smoothstep(0.03,0.8,abs(dot(v,b))) + 0.78*grazing;
    float change = 0.29 + 0.71*smoothstep(-0.4,0.35,dot(t,l));
    float scatter = (0.14 + 0.86*sqrt(max(0.0,dot(n,l)))) * (0.18 + 0.82*max(0.0,dot(n,h)));

    // Integer cycles keep the fine variation attached to the world across
    // block boundaries. Fade it away before a thread falls below one pixel.
    vec3 local = p + fract(cameraPosition);
    float threadPhase = dot(local, vec3(10.0,167.0,149.0));
    float visible = 1.0 - smoothstep(0.22,0.64,fwidth(threadPhase));
    float slub = 1.0 + 0.12*visible*sin(6.2831853*threadPhase + 1.6*sin(local.x*62.83185 + local.y*81.6814));
    vec3 across = oikosSilk.rgb * oikosSilk.w * (weft*(turn + 0.39*change) + 0.54*grazing + 0.09)*slub;
    vec3 along = (0.16 + 0.84*dye)*(0.015 + 0.018*nv)*warp;
    vec3 reflection = scatter*(along + across) + 0.006*oikosSilk.rgb*grazing;
    // Complementary applies light to gamma-encoded colour here. Replace the
    // narrow GGX highlight with the reflected increment, never a light source.
    vec3 base = max(dye, vec3(0.0));
    return (sqrt(base*base + reflection) - base) * max(illumination, vec3(0.0));
}
