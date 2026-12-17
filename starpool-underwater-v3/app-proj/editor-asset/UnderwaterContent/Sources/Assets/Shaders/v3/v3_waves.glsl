// Single wave spectrum for vertex displacement, surface optics and lighting.
// Include AFTER v3_common.glsl (v3RippleSlope uses its uwHash22).
// curvature is the Hessian (xx, xz, zz) of the vertical displacement in
// undisturbed xz coordinates, not the curvature of the displaced mesh.
// It reuses the exact phase already evaluated for each trochoidal wave.
void v3WaveFrame(vec2 xz, float time, out vec3 disp, out vec3 upNormal, out vec3 curvature) {
    curvature = vec3(0.0);
    disp = vec3(0.0);
    vec3 tx = vec3(1.0, 0.0, 0.0);
    vec3 tz = vec3(0.0, 0.0, 1.0);

    {
        vec2 d = normalize(vec2(0.89, 0.45));
        float k = 6.28318 / 5.31; float a = 0.11; float q = 0.38;
        float f = k * dot(d, xz) - time * 1.28; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
        curvature += (-k*k*a*s) * vec3(d.x*d.x, d.x*d.y, d.y*d.y);
    }
    {
        vec2 d = normalize(vec2(-0.67, 0.74));
        float k = 6.28318 / 3.17; float a = 0.068; float q = 0.34;
        float f = k * dot(d, xz) - time * 1.73 + 1.1; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
        curvature += (-k*k*a*s) * vec3(d.x*d.x, d.x*d.y, d.y*d.y);
    }
    {
        vec2 d = normalize(vec2(0.14, -0.99));
        float k = 6.28318 / 1.93; float a = 0.036; float q = 0.28;
        float f = k * dot(d, xz) - time * 2.31 + 2.7; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
        curvature += (-k*k*a*s) * vec3(d.x*d.x, d.x*d.y, d.y*d.y);
    }
    {
        vec2 d = normalize(vec2(-0.96, -0.28));
        float k = 6.28318 / 1.19; float a = 0.018; float q = 0.22;
        float f = k * dot(d, xz) - time * 2.97 + 4.3; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
        curvature += (-k*k*a*s) * vec3(d.x*d.x, d.x*d.y, d.y*d.y);
    }
    upNormal = normalize(cross(tz, tx));
}

// Keep the original surface API. Unused Hessian terms may be optimized out.
void v3EvalGerstner(vec2 xz, float time, out vec3 disp, out vec3 upNormal) {
    vec3 ignoredCurvature;
    v3WaveFrame(xz, time, disp, upNormal, ignoredCurvature);
}

// Signed horizontal components of the upward unit normal, NOT dh/dx, dh/dz.
vec2 uwIncidentSurfaceSlope(vec2 surfaceXZ, float time) {
    vec3 disp; vec3 upNormal;
    v3EvalGerstner(surfaceXZ, time, disp, upNormal);
    return upNormal.xz;
}

// Compact triangular interpolation. C2 support fades before the opposite
// triangle boundary, so changing the simplex cannot jump the normal.
// Return two signed slope channels from three hashes (no new texture).
vec2 v3RippleSlope(vec2 p) {
    const float skew = 0.3660254;
    const float unskew = 0.2113249;
    vec2 cell = floor(p + (p.x + p.y) * skew);
    vec2 a = p - cell + (cell.x + cell.y) * unskew;
    vec2 stepUV = a.x > a.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
    vec2 b = a - stepUV + unskew;
    vec2 c = a - 1.0 + 2.0 * unskew;
    vec3 w = max(vec3(0.5) - vec3(dot(a,a), dot(b,b), dot(c,c)), vec3(0.0));
    w = w * w * w;
    vec2 slope = w.x * uwHash22(cell) + w.y * uwHash22(cell + stepUV)
               + w.z * uwHash22(cell + vec2(1.0));
    return slope / max(w.x + w.y + w.z, 0.001) - 0.5;
}

mat2 v3WindBasis() {
    return mat2(0.93, 0.37, -0.37, 0.93);
}

// Call with the same xz and displacement as v3WaveFrame. This is the
// existing nonperiodic wind warp, before view-dependent capillary filtering.
void v3WindFold(vec2 p, vec3 disp, float time, out vec2 drift, out vec2 q, out vec2 fold) {
    drift = v3RippleSlope(p * 0.36 - vec2(0.068, 0.035) * time);
    q = p + 0.72 * drift + 2.6 * disp.xz;
    mat2 wind = v3WindBasis();
    fold = v3RippleSlope(wind * (q * vec2(0.93, 1.42)) - vec2(0.17, 0.08) * time);
}

// World-space light patches shared by reef, sand and blades. Evaluate
// on the *central* wave sample, before the receiver stencil offsets.
float v3Dapple(vec2 drift, vec2 fold, vec3 curvature) {
    return smoothstep(0.18, 0.81, 0.49 + 0.54 * drift.x - 0.48 * drift.y
                        + 0.46 * fold.x - 0.39 * fold.y - 0.23 * (curvature.x + curvature.z));
}
