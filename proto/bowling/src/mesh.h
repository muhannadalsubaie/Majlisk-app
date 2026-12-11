// Procedural mesh helpers for the bowling prototype.
#pragma once
#include <vector>
#include <cmath>
#include <cstdint>
#include <math/vec2.h>
#include <math/vec3.h>

struct MeshData {
    std::vector<filament::math::float3> pos;
    std::vector<filament::math::float3> nrm;
    std::vector<filament::math::float2> uv;
    std::vector<uint32_t> idx;

    uint32_t add(filament::math::float3 p, filament::math::float3 n, filament::math::float2 t) {
        pos.push_back(p); nrm.push_back(n); uv.push_back(t);
        return (uint32_t)pos.size() - 1;
    }
    void tri(uint32_t a, uint32_t b, uint32_t c) { idx.push_back(a); idx.push_back(b); idx.push_back(c); }
};

using filament::math::float3;
using filament::math::float2;

// Quad with given corners (counter-clockwise seen from the normal side).
inline void addQuad(MeshData& m, float3 a, float3 b, float3 c, float3 d, float3 n,
        float2 ta = {0, 0}, float2 tb = {1, 0}, float2 tc = {1, 1}, float2 td = {0, 1}) {
    uint32_t i0 = m.add(a, n, ta), i1 = m.add(b, n, tb), i2 = m.add(c, n, tc), i3 = m.add(d, n, td);
    m.tri(i0, i1, i2); m.tri(i0, i2, i3);
}

// Axis aligned box centered at c with half extents h. UVs in meters.
inline void addBox(MeshData& m, float3 c, float3 h) {
    float3 p[8];
    for (int i = 0; i < 8; i++) {
        p[i] = c + float3((i & 1) ? h.x : -h.x, (i & 2) ? h.y : -h.y, (i & 4) ? h.z : -h.z);
    }
    // +x
    addQuad(m, p[1], p[3], p[7], p[5], {1, 0, 0}, {0, 0}, {0, 2 * h.y}, {2 * h.z, 2 * h.y}, {2 * h.z, 0});
    // -x
    addQuad(m, p[0], p[4], p[6], p[2], {-1, 0, 0}, {0, 0}, {2 * h.z, 0}, {2 * h.z, 2 * h.y}, {0, 2 * h.y});
    // +y
    addQuad(m, p[2], p[6], p[7], p[3], {0, 1, 0}, {0, 0}, {0, 2 * h.z}, {2 * h.x, 2 * h.z}, {2 * h.x, 0});
    // -y
    addQuad(m, p[0], p[1], p[5], p[4], {0, -1, 0}, {0, 0}, {2 * h.x, 0}, {2 * h.x, 2 * h.z}, {0, 2 * h.z});
    // +z
    addQuad(m, p[4], p[5], p[7], p[6], {0, 0, 1}, {0, 0}, {2 * h.x, 0}, {2 * h.x, 2 * h.y}, {0, 2 * h.y});
    // -z
    addQuad(m, p[0], p[2], p[3], p[1], {0, 0, -1}, {0, 0}, {0, 2 * h.y}, {2 * h.x, 2 * h.y}, {2 * h.x, 0});
}

// Surface of revolution around +y. profile: (radius, y) from bottom to top.
inline void addLathe(MeshData& m, const std::vector<float2>& prof, int segs) {
    const int n = (int)prof.size();
    std::vector<float2> pn(n); // profile normals (r, y)
    for (int i = 0; i < n; i++) {
        float2 a = prof[i > 0 ? i - 1 : i], b = prof[i < n - 1 ? i + 1 : i];
        float2 t = b - a;
        float len = std::sqrt(t.x * t.x + t.y * t.y);
        t = t / (len > 0 ? len : 1);
        pn[i] = float2(t.y, -t.x);
    }
    float H = prof[n - 1].y;
    uint32_t base = (uint32_t)m.pos.size();
    for (int i = 0; i < n; i++) {
        for (int s = 0; s <= segs; s++) {
            float a = 2.0f * (float)M_PI * s / segs;
            float c = std::cos(a), sn = std::sin(a);
            float3 p(prof[i].x * c, prof[i].y, prof[i].x * sn);
            float3 nn(pn[i].x * c, pn[i].y, pn[i].x * sn);
            m.add(p, nn, {(float)s / segs, prof[i].y / H});
        }
    }
    int row = segs + 1;
    for (int i = 0; i < n - 1; i++) {
        for (int s = 0; s < segs; s++) {
            uint32_t a = base + i * row + s, b = a + 1, c = a + row, d = c + 1;
            m.tri(a, c, b); m.tri(b, c, d);
        }
    }
    // bottom cap
    if (prof[0].x > 0) {
        uint32_t cIdx = m.add({0, prof[0].y, 0}, {0, -1, 0}, {0.5f, 0});
        uint32_t first = (uint32_t)m.pos.size();
        for (int s = 0; s <= segs; s++) {
            float a = 2.0f * (float)M_PI * s / segs;
            m.add({prof[0].x * std::cos(a), prof[0].y, prof[0].x * std::sin(a)}, {0, -1, 0}, {0.5f, 0});
        }
        for (int s = 0; s < segs; s++) m.tri(cIdx, first + s, first + s + 1);
    }
}

inline void addSphere(MeshData& m, float r, int lat, int lon) {
    uint32_t base = (uint32_t)m.pos.size();
    for (int i = 0; i <= lat; i++) {
        float th = (float)M_PI * i / lat;
        for (int j = 0; j <= lon; j++) {
            float ph = 2.0f * (float)M_PI * j / lon;
            float3 n(std::sin(th) * std::cos(ph), std::cos(th), std::sin(th) * std::sin(ph));
            m.add(n * r, n, {(float)j / lon, (float)i / lat});
        }
    }
    int row = lon + 1;
    for (int i = 0; i < lat; i++) {
        for (int j = 0; j < lon; j++) {
            uint32_t a = base + i * row + j, b = a + 1, c = a + row, d = c + 1;
            m.tri(a, b, c); m.tri(b, d, c);
        }
    }
}

// Gutter: concave channel along +z from z0 to z1, between x0 and x1 (x0 < x1), depth d.
inline void addGutter(MeshData& m, float x0, float x1, float z0, float z1, float d, int segs) {
    uint32_t base = (uint32_t)m.pos.size();
    for (int i = 0; i <= segs; i++) {
        float t = (float)i / segs;
        float x = x0 + (x1 - x0) * t;
        float y = -d * std::sin((float)M_PI * t);
        float dydx = -d * (float)M_PI * std::cos((float)M_PI * t) / (x1 - x0);
        float3 n = normalize(float3(-dydx, 1, 0));
        m.add({x, y, z0}, n, {x, z0});
        m.add({x, y, z1}, n, {x, z1});
    }
    for (int i = 0; i < segs; i++) {
        uint32_t a = base + i * 2, b = a + 1, c = a + 2, dd = a + 3;
        m.tri(a, b, c); m.tri(c, b, dd);
    }
}
