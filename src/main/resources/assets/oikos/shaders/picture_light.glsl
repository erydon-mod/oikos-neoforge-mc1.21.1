// LightGrid packs the local 3D index, light records and references into one
// nearest-filtered RGBA32F texture. Only surfaces in occupied cells trace rays.
uniform sampler2D oikosLightGrid;
uniform vec4 oikosLightView;
uniform vec4 oikosCandleChange;
uniform float oikosIntensity;

vec4 oikosFetch(int address) {
    return texelFetch(oikosLightGrid, ivec2(address % 1024, address / 1024), 0);
}

// One texel holds one axis for four boxes. Intersect the four slabs
// together and accumulate the segment occupied on all three axes.
void oikosSlabs(vec4 packedAxis, float offset, float invRay,
                inout vec4 enter, inout vec4 leave) {
    // High endpoints use codes 1..4096, including the exact +8 limit.
    vec4 bounds = packedAxis - 1.0;
    vec4 a = (floor(bounds / 4096.0) / 256.0 - 8.0 - offset) * invRay;
    vec4 b = ((mod(bounds, 4096.0) + 1.0) / 256.0 - 8.0 - offset) * invRay;
    vec4 nearT = min(a, b);
    enter = max(enter, nearT);
    // Quantisation at a receiver's near face must not darken the receiver.
    leave = min(leave, mix(max(a, b), vec4(0.0),
                greaterThanEqual(nearT, vec4(1.0 - abs(invRay) * 0.0043))));
}

// A wine strip spans one case. Keep the light inside the half-block
// housing, independent of glass position, with no neighbour or shadow reads.
float oikosWineStrip(float facing, vec3 ray, vec3 surfaceNormal) {
    vec2 front = facing < 1.5 ? vec2(0.0, 1.0) : facing < 2.5 ? vec2(-1.0, 0.0)
               : facing < 3.5 ? vec2(0.0, -1.0) : vec2(1.0, 0.0);
    float side = dot(ray.xz, vec2(front.y, -front.x));
    float depth = dot(ray.xz, front);
    float drop = -ray.y;
    if (abs(side) >= 0.5 || depth >= 2.5/64.0 || depth <= -29.5/64.0
            || drop <= -2.0/64.0 || drop >= 60.0/64.0) return 0.0;

    // The nearest point on the line sits directly above this column of bottles.
    // Soft reflected light keeps the corks and vertical labels visible.
    vec3 toStrip = vec3(-front.x * depth, drop, -front.y * depth);
    float facingStrip = max(0.0, dot(surfaceNormal, toStrip)) * inversesqrt(0.008 + dot(toStrip, toStrip));
    float fade = smoothstep(-2.0/64.0, 0.0, drop) * (1.0 - smoothstep(0.89, 60.0/64.0, drop));
    return fade * (0.95 + 0.85 * facingStrip) / (1.0 + drop * drop + 2.4 * depth * depth);
}

bool oikosBlocked(int first, int extra, bool indexedShadow, float sourceHeight, vec3 offset, vec3 ray) {
    vec4 xBox = extra >= 0 ? oikosFetch(first) : vec4(0.0);
    if (xBox.x != 0.0) {
        vec3 invRay = (step(vec3(0.0), ray) * 2.0 - 1.0) / max(abs(ray), vec3(0.00001));
        // Four nearest blockers live in the original record. Contiguous
        // batches follow the optics texel only when the room needs them.
        for (int batch = 0; batch <= extra; ++batch) {
            int at = first + 3 * batch + (batch > 0 && !indexedShadow ? 1 : 0);
            if (batch > 0) xBox = oikosFetch(at);
            vec4 yBox = oikosFetch(at + 1);
            vec4 zBox = oikosFetch(at + 2);
            vec4 enter = vec4(0.0);
            // Padded lanes never hit, even if the ray grazes (-8,-8,-8).
            vec4 leave = mix(vec4(0.0), vec4(1.0), notEqual(xBox, vec4(0.0)));
            oikosSlabs(abs(xBox), offset.x, invRay.x, enter, leave);
            oikosSlabs(yBox, offset.y, invRay.y, enter, leave);
            oikosSlabs(zBox, offset.z, invRay.z, enter, leave);
            if (!any(lessThan(enter, leave))) continue;
            if (all(greaterThanEqual(xBox, vec4(0.0)))) return true;
            for (int i = 0; i < 4; ++i) {
                if (enter[i] >= leave[i]) continue;
                if (xBox[i] > 0.0) return true;
                // Tilted blinds have gaps centred at each eighth of a block.
                // The whole ray segment must stay inside the same gap. The
                // grid origin is integral, so the phase survives camera moves.
                float sourceY = sourceHeight + offset.y;
                vec2 pitch = (sourceY + ray.y * vec2(enter[i], leave[i])) * 8.0;
                float gap = floor(min(pitch.x, pitch.y) + 0.25);
                if (max(pitch.x, pitch.y) > gap + 0.25) return true;
            }
        }
    }
    return false;
}

// Use the original short, size-specific taper for both candle paths.
float oikosCandleFade(float range2, float reach2) {
    return 1.0 - smoothstep(0.12, 1.0, range2 / reach2);
}

// Match the original soft response with directional blocklight off.
// The pack's setting 3 and above use the full angle to the flame.
float oikosCandleResponse(float beam, float cosine) {
    float soft = beam * smoothstep(0.0, 0.1, cosine) * (0.52 + 0.48 * cosine);
    return mix(soft, beam * cosine, min(1.0, OIKOS_DIRECTIONAL / 3.0));
}

float oikosPictureWash(int address, vec3 point, vec3 surfaceNormal, vec3 shadedNormal, bool wax,
                       inout float candleEnergy) {
    vec4 emitter = oikosFetch(address);
    vec3 ray = point - emitter.xyz;
    bool indexedShadow = emitter.w < -4.0;
    if (indexedShadow) emitter.w = -emitter.w;
    else if (emitter.w < 0.0) return oikosWineStrip(-emitter.w, ray, surfaceNormal);
    vec4 cone = oikosFetch(address + 1);
    bool candle = cone.w < 0.0;
    float drop = sign(cone.y) * ray.y;
    float reach = abs(cone.y);
    float range2 = dot(ray, ray);
    if (candle ? range2 >= reach * reach : dot(ray.xz, ray.xz) > 12.25) return 0.0;
    vec4 optics = oikosFetch(address + 5);
    bool aimed = drop > 0.0 && drop < reach;
    if (!candle && !aimed && optics.y <= 0.0) return 0.0;
    int extra = int(emitter.w) / 16;
    float tag = emitter.w - float(extra * 16);
    bool picture = tag < 5.0;
    bool wall = tag < 9.0;
    float facing = mod(floor(tag) - 1.0, 4.0);
    vec2 front = facing < 0.5 ? vec2(0.0, 1.0) : facing < 1.5 ? vec2(-1.0, 0.0)
               : facing < 2.5 ? vec2(0.0, -1.0) : vec2(1.0, 0.0);
    if (!wall && fract(tag) > 0.25) front = vec2(front.x - front.y, front.x + front.y) * 0.70710678;
    float depth = dot(ray.xz, front);
    float side = dot(ray.xz, vec2(front.y, -front.x));
    float wallDepth = 2.0 * fract(tag);
    if (wall && depth < -wallDepth - 0.001) return 0.0;

    float beam = 0.0;
    float spill = 0.0;
    vec3 offset = vec3(0.0);
    if (candle) {
        // Keep one weighted shadow ray per pair or wheel. The light grid
        // supplies the steady output of the group, independent of distance.
        float r2 = cone.x * cone.x;
        float base = range2 + r2 + cone.z;
        if (wall) {
            float delta = 2.0 * cone.x * side;
            offset.xz = vec2(front.y, -front.x) * (cone.x * delta / base);
        } else {
            float denom = sqrt(base * base - 4.0 * r2 * dot(ray.xz, ray.xz));
            offset.xz = ray.xz * (2.0 * r2 / (base + denom));
        }
        beam = -cone.w * (1.0 + dot(optics, oikosCandleChange));
        ray -= offset;
    } else if (picture) {
        // Wash the supporting face and its relief from either arm length.
        // Gate on geometry before applying material normals so even a deeply
        // textured floor cannot catch a pool underneath the shade.
        float wallFacing = dot(surfaceNormal.xz, front);
        if (depth >= 0.0 || wallFacing <= 0.1) return 0.0;
        // Trace from the nearest part of the bulb row. The centre of a
        // large shade would otherwise shadow its own outer lamps in niches.
        float shift = clamp(side, -optics.x, optics.x);
        offset.xz = vec2(front.y, -front.x) * shift;
        ray -= offset;
        float width = min(1.65, 0.32 + 0.67 * drop);
        float lateral = abs(side - shift);
        if (lateral >= width) return 0.0;
        beam = 1.0 - smoothstep(0.32, 1.0, lateral / width);
        beam *= smoothstep(0.0, 0.055 - 0.46 * depth, drop);
        beam *= smoothstep(0.1, 0.65, wallFacing);
        beam *= smoothstep(0.0, min(0.2, 0.5 * wallDepth), -depth);
    } else if (optics.y == 0.0 && optics.z > 0.0) {
        // Focused downlight. Keep the full 20 degree cutoff and a clear
        // central pool at floor height, then fade over the last four metres.
        float radius2 = dot(ray.xz, ray.xz) * cone.z * cone.z;
        if (radius2 >= drop * drop) return 0.0;
        beam = optics.z * (1.0 - smoothstep(0.60, 1.0, sqrt(radius2) / drop));
    } else {
        // A long opening casts a strip, including at short working distances.
        float shift = clamp(side, -optics.x, optics.x);
        // Twin opaque fittings select the nearer aperture. A single shadow ray
        // follows the actual bar or lamp head, keeping the unlit gap between.
        if (optics.y == 0.0 && optics.w > 0.0) {
            float rail = depth < 0.0 ? -optics.w : optics.w;
            offset.xz = front * rail;
            depth -= rail;
        } else if (optics.y == 0.0 && optics.w < 0.0) {
            shift = side < 0.0 ? optics.w : -optics.w;
        }
        offset.xz += vec2(front.y, -front.x) * shift;
        side -= shift;
        ray -= offset;
        float tilt = inversesqrt(1.0 + cone.x * cone.x);
        float axial = (drop + cone.x * depth) * tilt;
        vec2 across = vec2(side, (depth - cone.x * drop) * tilt) * cone.zw;
        float radius2 = dot(across, across);
        if (aimed && axial > 0.0 && radius2 < axial * axial) {
            beam = 1.0 - smoothstep(0.27, 1.0, sqrt(radius2) / axial);
            beam *= 1.0 - smoothstep(9.0, 12.25, dot(point.xz - emitter.xz, point.xz - emitter.xz));
        }
        // Only translucent bowls and fabric shades emit through the body. Share the shadow
        // ray with the main beam and move it towards the diffuser for spill.
        if (optics.y > 0.0) {
            vec3 delta = ray - vec3(0.0, optics.w, 0.0);
            float d2 = dot(delta, delta) / (optics.y * optics.y);
            spill = optics.z * (1.0 - smoothstep(0.06, 1.0, d2)) / (1.0 + 4.0 * d2);
            offset.y = optics.w * spill / max(0.0001, spill + beam);
            ray.y -= offset.y;
        }
        if (beam + spill <= 0.0) return 0.0;
    }

    beam *= candle ? oikosCandleFade(range2, reach * reach)
                   : 1.0 - smoothstep(0.5 * reach, reach, drop);

    // Wax scatters on both faces. For every other receiver cosine zero
    // makes both terms zero, so there is no shadow ray to trace.
    if (!wax && dot(surfaceNormal, ray) >= 0.0) return 0.0;

    // Test the segment to the receiver, allowing contact at its near face.
    int first = address + 2;
    bool clear = false;
    if (indexedShadow && candle) {
        vec3 d = point - emitter.xyz;
        vec3 lo = oikosFetch(address + 2).xyz, hi = oikosFetch(address + 3).xyz;
        clear = all(greaterThanEqual(d, lo)) && all(lessThanEqual(d, hi));
    }
    if (clear) extra = -1;
    else if (indexedShadow) {
        // Look up just the blockers between this aperture and the
        // receiver's 2-block cell. Use the original, unshifted ray.
        int sideLength = candle && wall ? 16 : 8;
        ivec3 tile = ivec3(clamp(floor((point - emitter.xyz) * (float(sideLength) / 16.0))
                + float(sideLength / 2), vec3(0.0), vec3(float(sideLength - 1))));
        int cell = tile.x + sideLength * tile.y + sideLength * sideLength * tile.z;
        vec4 pair = oikosFetch(address + 6 + cell / 2);
        vec2 list = (cell % 2 == 0) ? pair.xy : pair.zw;
        first = address + 6 + int(list.x);
        extra = int(list.y) - 1;
    }
    if (oikosBlocked(first, extra, indexedShadow, emitter.y, offset, ray)) return 0.0;
    // Scattering through thin wax softens the entire taper. Keep shadows
    // and distance falloff, without a dark terminator on the reverse face.
    if (wax) return (candle ? 0.34 : 0.7) * beam + 0.48 * spill;
    float cosine = max(0.0, dot(shadedNormal, -normalize(ray)));
    float incidence = smoothstep(0.0, 0.12, cosine)
        * mix(1.0, cosine, 0.28 + OIKOS_DIRECTIONAL * 0.035);
    if (candle) {
        float light = oikosCandleResponse(beam, cosine);
        // Combine only the light that actually reaches this surface. A
        // single candle keeps its own falloff.
        candleEnergy += light * light;
        return 0.0;
    }
    return (picture ? 3.8 : 1.85) * beam * incidence
        + spill * smoothstep(0.0, 0.04, cosine) * (0.62 + 0.38 * cosine);
}

// The dedicated records contain the grid address, facing, clear region,
// flame profile and flicker weights in five adjacent texels. Preserve
// the original order in mixed cells by forwarding all other fixtures.
float oikosWallCandle(int at, vec3 point, vec3 surfaceNormal, vec3 shadedNormal,
                      bool wax, inout float candleEnergy) {
    vec4 light = oikosFetch(at);
    if (light.w < 0.0)
        return oikosPictureWash(int(-light.w), point, surfaceNormal, shadedNormal, wax, candleEnergy);
    vec3 d = point - light.xyz;
    float range2 = dot(d, d);
    vec4 profile = oikosFetch(at + 1);
    float reach2 = dot(profile.xy, profile.xy);
    if (range2 >= reach2) return 0.0;
    vec2 facing = sign(profile.xy);
    if (dot(facing, d.xz) < -profile.z - 0.001) return 0.0;
    vec4 lo = oikosFetch(at + 2), hi = oikosFetch(at + 3);
    vec2 axis = vec2(facing.y, -facing.x);
    float side = dot(d.xz, axis);
    float delta = 2.0 * profile.w * side;
    float base = range2 + profile.w * profile.w + lo.w;
    vec3 offset = vec3(0.0);
    offset.xz = axis * (profile.w * delta / base);
    vec3 ray = d - offset;
    if (!wax && dot(surfaceNormal, ray) >= 0.0) return 0.0;
    if (any(lessThan(d, lo.xyz)) || any(greaterThan(d, hi.xyz))) {
        ivec3 tile = ivec3(clamp(floor(d) + 8.0, vec3(0.0), vec3(15.0)));
        int cell = tile.x + 16 * tile.y + 256 * tile.z;
        vec4 pair = oikosFetch(int(light.w) + cell / 2);
        vec2 list = (cell % 2 == 0) ? pair.xy : pair.zw;
        int first = int(light.w) + int(list.x);
        int extra = int(list.y) - 1;
        if (oikosBlocked(first, extra, true, light.y, offset, ray)) return 0.0;
    }
    float beam = hi.w * (1.0 + dot(oikosFetch(at + 4), oikosCandleChange));
    beam *= oikosCandleFade(range2, reach2);
    if (wax) return 0.34 * beam;
    float cosine = max(0.0, dot(shadedNormal, -normalize(ray)));
    float value = oikosCandleResponse(beam, cosine);
    candleEnergy += value * value;
    return 0.0;
}

float oikosLightAt(vec3 eyeRelative, vec3 surfaceNormal, vec3 materialNormal) {
    if (oikosLightView.w < 0.5) return 0.0;
    float eyeRange2 = dot(eyeRelative, eyeRelative);
    if (eyeRange2 >= 1024.0 || textureSize(oikosLightGrid, 0).x != 1024) return 0.0;
    vec3 point = oikosLightView.xyz + eyeRelative;
    ivec3 cell = ivec3(floor(point * 0.4));
    if (any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, ivec3(32)))) return 0.0;
    vec4 header = oikosFetch(cell.x + 32 * cell.y + 1024 * cell.z);
    int count = int(min(header.y, oikosLightView.w));
    if (count == 0) return 0.0;
    // The face still rejects light from the far side. Only the receiving
    // angle sees the normal map. Match Complementary's ten-block fade for
    // detail and keep the existing beam profile at every distance.
    vec3 shadedNormal = surfaceNormal;
    float detail = min(1.0, OIKOS_DIRECTIONAL / 6.0) * max(0.0, 1.0 - eyeRange2 * 0.01);
    if (detail > 0.0 && dot(surfaceNormal, materialNormal) > 0.0)
        shadedNormal = normalize(mix(surfaceNormal, materialNormal, detail));
    bool wax = OIKOS_WAX;
    float wash = 0.0;
    float candleEnergy = 0.0;
    if (header.z > 0.0) {
        for (int i = 0; i < count; i++) {
            wash += oikosWallCandle(int(header.z) + 5 * i, point, surfaceNormal, shadedNormal, wax, candleEnergy);
            if (i % 4 == 3 && (wash >= 3.5 || candleEnergy >= (3.5 - wash) * (3.5 - wash))) break;
        }
    } else {
        for (int i = 0; i < count; i += 4) {
            ivec4 lamps = ivec4(oikosFetch(int(header.x) + i / 4));
            for (int j = 0; j < 4; j++) {
                if (i + j >= count) break;
                wash += oikosPictureWash(lamps[j], point, surfaceNormal, shadedNormal, wax, candleEnergy);
            }
            if (wash >= 3.5 || candleEnergy >= (3.5 - wash) * (3.5 - wash)) break;
        }
    }
    // Keep a bounded early-out independent of the user's dimmer setting.
    return min(wash + sqrt(candleEnergy), 3.5) * (1.5 * oikosIntensity) * (1.0 - smoothstep(900.0, 1024.0, eyeRange2));
}
