// Venue builder: themed bowling hall (sofas, neon, score screens, sadu, walls).
// Included from main.cpp after the rendering helpers.
#pragma once

#include <filament/TextureSampler.h>

struct Theme {
    const char* name;
    float3 laneTint;
    float3 leatherTint; float leatherRough;
    const char* wallTex; float3 wallTint; float wallUV;
    const char* floorTex; float3 floorTint; float floorUV; float floorCC;
    const char* woodTex; float3 woodTint;
    float3 metal;          // gold / brass
    float3 neon;           // main neon colour
    float3 neon2;          // secondary
    float3 sadu[4];        // red, dark, light, accent
    float3 ceiling;
    float3 kickback;
    float3 cove;           // cove light colour (emissive)
    float lightScale, ibl, exposure;
    bool saduWalls, slats;
    float3 pillowA;        // second pillow fabric colour
    float laneDark = 0;    // 1 = dark mode lane (charcoal boards, light markings)
};

static Theme THEMES[] = {
    // dark / night: black leather, walnut slats, gold, amber neon
    {"night", {0.9f, 0.82f, 0.72f}, {0.035f, 0.032f, 0.03f}, 0.55f,
     "black_walnut_veneer_01", {0.22f, 0.14f, 0.1f}, 1.2f,
     "herringbone_parquet", {0.35f, 0.25f, 0.18f}, 2.0f, 0.5f,
     "black_walnut_veneer_01", {0.3f, 0.18f, 0.12f},
     {1.0f, 0.74f, 0.36f}, {1.0f, 0.62f, 0.22f}, {0.25f, 0.75f, 1.0f},
     {{0.55f, 0.06f, 0.05f}, {0.02f, 0.015f, 0.012f}, {0.85f, 0.78f, 0.66f}, {0.9f, 0.62f, 0.2f}},
     {0.02f, 0.018f, 0.016f}, {0.03f, 0.022f, 0.015f}, {1.0f, 0.62f, 0.25f},
     55.0f, 900.0f, 4.0f, false, true, {0.6f, 0.45f, 0.2f}},
    // light: white leather, cream plaster + marble, oak, rose-gold neon
    {"light", {1.05f, 1.0f, 0.95f}, {0.82f, 0.79f, 0.74f}, 0.5f,
     "plastered_wall", {0.95f, 0.9f, 0.82f}, 2.0f,
     "marble_01", {1.0f, 0.97f, 0.92f}, 3.0f, 0.8f,
     "oak_veneer_01", {0.95f, 0.85f, 0.7f},
     {0.95f, 0.72f, 0.42f}, {1.0f, 0.55f, 0.45f}, {1.0f, 0.82f, 0.55f},
     {{0.62f, 0.12f, 0.08f}, {0.12f, 0.08f, 0.06f}, {0.92f, 0.88f, 0.8f}, {0.85f, 0.6f, 0.3f}},
     {0.75f, 0.72f, 0.66f}, {0.6f, 0.55f, 0.48f}, {1.0f, 0.85f, 0.65f},
     75.0f, 2200.0f, 4.0f, false, false, {0.75f, 0.6f, 0.4f}},
    // sadu / burgundy: burgundy leather, sadu wall band, brass, red-orange neon
    {"sadu", {0.95f, 0.85f, 0.75f}, {0.26f, 0.03f, 0.04f}, 0.45f,
     "plastered_wall", {0.32f, 0.07f, 0.07f}, 2.0f,
     "herringbone_parquet", {0.4f, 0.26f, 0.18f}, 2.0f, 0.4f,
     "black_walnut_veneer_01", {0.45f, 0.26f, 0.16f},
     {0.9f, 0.6f, 0.3f}, {1.0f, 0.35f, 0.18f}, {1.0f, 0.75f, 0.35f},
     {{0.6f, 0.05f, 0.05f}, {0.03f, 0.02f, 0.02f}, {0.9f, 0.84f, 0.72f}, {0.95f, 0.55f, 0.15f}},
     {0.05f, 0.015f, 0.015f}, {0.08f, 0.012f, 0.015f}, {1.0f, 0.45f, 0.25f},
     60.0f, 1200.0f, 4.0f, true, false, {0.85f, 0.78f, 0.66f}},
    // dark mode: charcoal lanes with light markings, black leather, graphite walls, cool white/blue neon
    {"dark", {1.0f, 1.0f, 1.02f}, {0.025f, 0.025f, 0.028f}, 0.5f,
     "black_walnut_veneer_01", {0.07f, 0.07f, 0.08f}, 1.2f,
     "herringbone_parquet", {0.12f, 0.115f, 0.115f}, 2.0f, 0.6f,
     "black_walnut_veneer_01", {0.1f, 0.1f, 0.11f},
     {0.78f, 0.8f, 0.84f}, {0.55f, 0.75f, 1.0f}, {0.85f, 0.9f, 1.0f},
     {{0.5f, 0.06f, 0.06f}, {0.015f, 0.015f, 0.017f}, {0.75f, 0.75f, 0.76f}, {0.6f, 0.65f, 0.75f}},
     {0.012f, 0.012f, 0.014f}, {0.015f, 0.015f, 0.018f}, {0.7f, 0.82f, 1.0f},
     55.0f, 800.0f, 4.0f, false, true, {0.3f, 0.32f, 0.36f}, 1.0f},
};

static Theme* gTheme = &THEMES[0];
static Material *gMatTex = nullptr, *gMatGlow = nullptr, *gMatScreen = nullptr, *gMatSadu = nullptr;
static std::string gTexDir = "build/tex";
static std::map<std::string, Texture*> gTexCache;

static Texture* loadTex(Engine* e, const std::string& name, bool srgb) {
    std::string key = name + (srgb ? "#s" : "#l");
    auto it = gTexCache.find(key);
    if (it != gTexCache.end()) return it->second;
    std::ifstream f(gTexDir + "/" + name + ".rgba", std::ios::binary);
    if (!f) { fprintf(stderr, "missing texture %s\n", name.c_str()); exit(1); }
    uint32_t wh[2];
    f.read((char*)wh, 8);
    size_t n = (size_t)wh[0] * wh[1] * 4;
    auto* px = new uint8_t[n];
    f.read((char*)px, n);
    int levels = 1;
    while ((std::max(wh[0], wh[1]) >> levels) > 0) levels++;
    Texture* t = Texture::Builder()
            .width(wh[0]).height(wh[1]).levels(levels)
            .format(srgb ? Texture::InternalFormat::SRGB8_A8 : Texture::InternalFormat::RGBA8)
            .usage(Texture::Usage::DEFAULT | Texture::Usage::GEN_MIPMAPPABLE)
            .build(*e);
    Texture::PixelBufferDescriptor pb(px, n, Texture::Format::RGBA, Texture::Type::UBYTE,
            [](void* b, size_t, void*) { delete[] (uint8_t*)b; });
    t->setImage(*e, 0, std::move(pb));
    t->generateMipmaps(*e);
    gTexCache[key] = t;
    return t;
}

static TextureSampler repeatSampler() {
    TextureSampler s(TextureSampler::MinFilter::LINEAR_MIPMAP_LINEAR, TextureSampler::MagFilter::LINEAR,
            TextureSampler::WrapMode::REPEAT);
    s.setAnisotropy(8.0f);
    return s;
}
static TextureSampler clampSampler() {
    TextureSampler s(TextureSampler::MinFilter::LINEAR_MIPMAP_LINEAR, TextureSampler::MagFilter::LINEAR,
            TextureSampler::WrapMode::CLAMP_TO_EDGE);
    s.setAnisotropy(8.0f);
    return s;
}

static MaterialInstance* texMat(Scene3D& s, const char* base, float3 tint, float uvMeters, float roughMul = 1.0f,
        float roughAdd = 0.0f, float metallic = 0.0f, float cc = 0.0f, float nrm = 1.0f) {
    MaterialInstance* mi = gMatTex->createInstance();
    std::string b = base;
    mi->setParameter("baseMap", loadTex(s.engine, b + "_diff", true), repeatSampler());
    mi->setParameter("normalMap", loadTex(s.engine, b + "_nor", false), repeatSampler());
    mi->setParameter("roughMap", loadTex(s.engine, b + "_rough", false), repeatSampler());
    mi->setParameter("tint", tint);
    mi->setParameter("uvScale", float2(1.0f / uvMeters));
    mi->setParameter("roughMul", roughMul);
    mi->setParameter("roughAdd", roughAdd);
    mi->setParameter("metallic", metallic);
    mi->setParameter("clearCoat", cc);
    mi->setParameter("normalStrength", nrm);
    return mi;
}

static MaterialInstance* glowMat(Scene3D& s, const char* tex, float3 color, float intensity) {
    MaterialInstance* mi = gMatGlow->createInstance();
    mi->setParameter("image", loadTex(s.engine, tex, false), clampSampler());
    mi->setParameter("color", color);
    mi->setParameter("intensity", intensity);
    return mi;
}

static MaterialInstance* screenMat(Scene3D& s, const std::string& tex, float intensity) {
    MaterialInstance* mi = gMatScreen->createInstance();
    mi->setParameter("image", loadTex(s.engine, tex, true), clampSampler());
    mi->setParameter("intensity", intensity);
    return mi;
}

// mute: 0 = full sadu colours, 1 = soft (desaturated, closer to a neutral wool tone) for big surfaces like rugs
static float3 muteCol(float3 c, float mute) {
    float l = dot(c, float3(0.2126f, 0.7152f, 0.0722f));
    float3 wool = float3(1.0f, 0.9f, 0.78f) * (l * 0.85f + 0.06f);
    return c * (1.0f - mute) + wool * mute;
}
static MaterialInstance* saduMat(Scene3D& s, float band, bool vertical = false, float mute = 0.0f) {
    MaterialInstance* mi = gMatSadu->createInstance();
    mi->setParameter("cRed", muteCol(gTheme->sadu[0], mute));
    mi->setParameter("cDark", muteCol(gTheme->sadu[1], mute));
    mi->setParameter("cLight", muteCol(gTheme->sadu[2], mute * 0.6f));
    mi->setParameter("cAccent", muteCol(gTheme->sadu[3], mute));
    mi->setParameter("bandHeight", band);
    mi->setParameter("vertical", vertical ? 1.0f : 0.0f);
    return mi;
}

// Rounded box: cube grid projected onto a box with rounded edges. UVs in meters.
static void addRoundedBox(MeshData& m, float3 c, float3 h, float r, int n = 6, mat4f xf = mat4f()) {
    r = std::min(r, std::min(h.x, std::min(h.y, h.z)) * 0.98f);
    float3 inner = h - float3(r);
    auto face = [&](float3 o, float3 u, float3 v) {
        uint32_t base = (uint32_t)m.pos.size();
        // subdivide more near edges for smooth rounding
        std::vector<float> ts;
        for (int i = 0; i <= n; i++) {
            float t = (float)i / n;
            ts.push_back(t);
        }
        int cnt = (int)ts.size();
        for (int j = 0; j < cnt; j++) {
            for (int i = 0; i < cnt; i++) {
                float a = ts[i] * 2 - 1, b = ts[j] * 2 - 1;
                // bias samples toward edges
                a = std::copysign(std::pow(std::abs(a), 0.6f), a);
                b = std::copysign(std::pow(std::abs(b), 0.6f), b);
                float3 p = o + u * a + v * b; // on the unit cube surface, scaled by h
                float3 ph = p * h;
                float3 cl = clamp(ph, -inner, inner);
                float3 d = ph - cl;
                float len = length(d);
                float3 nn = len > 1e-6f ? d / len : normalize(o);
                float3 q = cl + nn * r;
                // planar uv (meters) on the face axes
                float2 uv(dot(q, normalize(u)), dot(q, normalize(v)));
                float3 wp = (xf * float4(c + q, 1.0f)).xyz;
                float3 wn = normalize((xf * float4(nn, 0.0f)).xyz);
                m.add(wp, wn, uv);
            }
        }
        for (int j = 0; j < cnt - 1; j++) {
            for (int i = 0; i < cnt - 1; i++) {
                uint32_t a = base + j * cnt + i, b = a + 1, cc = a + cnt, d = cc + 1;
                m.tri(a, b, d); m.tri(a, d, cc);
            }
        }
    };
    face({1, 0, 0}, {0, 0, -1}, {0, 1, 0});
    face({-1, 0, 0}, {0, 0, 1}, {0, 1, 0});
    face({0, 1, 0}, {1, 0, 0}, {0, 0, -1});
    face({0, -1, 0}, {1, 0, 0}, {0, 0, 1});
    face({0, 0, 1}, {1, 0, 0}, {0, 1, 0});
    face({0, 0, -1}, {-1, 0, 0}, {0, 1, 0});
}

static void addCylinder(MeshData& m, float3 c, float r, float h, int segs) {
    std::vector<float2> prof = {{r * 0.999f, 0.0f}, {r, 0.001f}, {r, h - 0.001f}, {r * 0.999f, h}};
    MeshData t; addLathe(t, prof, segs);
    for (auto& p : t.pos) p += c;
    uint32_t base = (uint32_t)m.pos.size();
    for (size_t i = 0; i < t.pos.size(); i++) m.add(t.pos[i], t.nrm[i], t.uv[i]);
    for (auto i : t.idx) m.idx.push_back(base + i);
    // top cap
    uint32_t ci = m.add(c + float3(0, h, 0), {0, 1, 0}, {0, 0});
    uint32_t first = (uint32_t)m.pos.size();
    for (int s2 = 0; s2 <= segs; s2++) {
        float a = 2.0f * (float)M_PI * s2 / segs;
        m.add(c + float3(r * std::cos(a), h, r * std::sin(a)), {0, 1, 0}, {std::cos(a) * r, std::sin(a) * r});
    }
    for (int s2 = 0; s2 < segs; s2++) m.tri(ci, first + s2 + 1, first + s2);
}

static mat4f rotY(float a) { return mat4f::rotation(a, float3(0, 1, 0)); }
static mat4f rotX(float a) { return mat4f::rotation(a, float3(1, 0, 0)); }

// Sofa facing +z (towards the lanes) centred at origin of xf. width w (m).
static void addSofa(Scene3D& s, mat4f xf, float w, int seats, MaterialInstance* leather, MaterialInstance* metal,
        MaterialInstance* pillow1, MaterialInstance* pillow2, bool armchair = false) {
    MeshData lea, met, p1, p2;
    float D = 0.92f;
    // plinth
    addRoundedBox(lea, {0, 0.19f, 0}, {w * 0.5f, 0.11f, D * 0.5f}, 0.03f, 6, xf);
    // seat cushions
    float armW = 0.2f;
    float inner = w - 2 * armW;
    float sw = inner / seats;
    for (int i = 0; i < seats; i++) {
        float x = -inner * 0.5f + sw * (i + 0.5f);
        addRoundedBox(lea, {x, 0.39f, 0.05f}, {sw * 0.5f - 0.008f, 0.09f, D * 0.5f - 0.1f}, 0.07f, 8, xf);
        // back cushion, tilted
        mat4f bx = xf * mat4f::translation(float3(x, 0.66f, -0.27f)) * rotX(-0.2f);
        addRoundedBox(lea, {0, 0, 0}, {sw * 0.5f - 0.01f, 0.22f, 0.1f}, 0.09f, 8, bx);
    }
    // back frame
    addRoundedBox(lea, {0, 0.56f, -D * 0.5f + 0.08f}, {w * 0.5f, 0.32f, 0.08f}, 0.05f, 6, xf);
    // arms
    for (int sd = -1; sd <= 1; sd += 2) {
        addRoundedBox(lea, {sd * (w * 0.5f - armW * 0.5f), 0.45f, 0.0f}, {armW * 0.5f, 0.2f, D * 0.5f}, 0.07f, 8, xf);
    }
    // brass base trim and legs
    addRoundedBox(met, {0, 0.085f, 0.0f}, {w * 0.5f - 0.02f, 0.008f, D * 0.5f - 0.02f}, 0.006f, 3, xf);
    for (int sx = -1; sx <= 1; sx += 2)
        for (int sz = -1; sz <= 1; sz += 2)
            addRoundedBox(met, {sx * (w * 0.5f - 0.08f), 0.04f, sz * (D * 0.5f - 0.08f)}, {0.018f, 0.04f, 0.018f}, 0.01f, 3, xf);
    // throw pillows
    if (!armchair) {
        for (int sd = -1; sd <= 1; sd += 2) {
            mat4f px = xf * mat4f::translation(float3(sd * (inner * 0.5f - 0.24f), 0.66f, -0.1f)) * rotX(-0.32f) *
                       mat4f::rotation(sd * 0.12f, float3(0, 0, 1));
            addRoundedBox(p1, {0, 0, 0}, {0.21f, 0.21f, 0.06f}, 0.055f, 8, px);
        }
        mat4f pc = xf * mat4f::translation(float3(0.0f, 0.64f, -0.1f)) * rotX(-0.3f) * mat4f::rotation(0.785f, float3(0, 0, 1));
        addRoundedBox(p2, {0, 0, 0}, {0.17f, 0.17f, 0.05f}, 0.045f, 8, pc);
    }
    addRenderable(s, upload(s.engine, lea), leather, true);
    addRenderable(s, upload(s.engine, met), metal, true);
    if (!p1.pos.empty()) addRenderable(s, upload(s.engine, p1), pillow1, true);
    if (!p2.pos.empty()) addRenderable(s, upload(s.engine, p2), pillow2, true);
}

static void addQuadMesh(Scene3D& s, float3 a, float3 b, float3 c, float3 d, MaterialInstance* mi, bool shadows = false) {
    MeshData m;
    float3 n = normalize(cross(b - a, d - a));
    addQuad(m, a, b, c, d, n, {0, 0}, {1, 0}, {1, 1}, {0, 1});
    addRenderable(s, upload(s.engine, m), mi, shadows);
}

// A neon sign quad on a wall. center c, facing direction n (unit, horizontal), width w, height h.
static void addNeon(Scene3D& s, float3 c, float3 n, float w, float h, const char* tex, float3 color, float intensity) {
    float3 up(0, 1, 0);
    float3 right = normalize(cross(up, n)); // right when looking at the sign from the front
    float3 a = c - right * (w * 0.5f) - up * (h * 0.5f) + n * 0.01f;
    float3 b = c + right * (w * 0.5f) - up * (h * 0.5f) + n * 0.01f;
    float3 cc = c + right * (w * 0.5f) + up * (h * 0.5f) + n * 0.01f;
    float3 d = c - right * (w * 0.5f) + up * (h * 0.5f) + n * 0.01f;
    MeshData m;
    addQuad(m, a, b, cc, d, n, {0, 0}, {1, 0}, {1, 1}, {0, 1});
    addRenderable(s, upload(s.engine, m), glowMat(s, tex, color, intensity), false);
    // light cast by the sign onto the wall and surroundings
    addPoint(s, c + n * 0.5f, 900.0f * w, color, 3.5f);
}

static void buildVenue(Scene3D& s, const float* lanesX, int nl, GpuMesh ballG) {
    Engine* e = s.engine;
    const Theme& T = *gTheme;
    float xw = nl * PITCH * 0.5f + 1.6f;
    float zBack = -11.0f;
    float ceilY = 3.6f;

    MaterialInstance* metalMI = stdMat(s, T.metal, 0.22f, 1.0f, 0.0f);
    MaterialInstance* wallMI = texMat(s, T.wallTex, T.wallTint, T.wallUV, 1.0f, 0.1f);
    MaterialInstance* woodMI = texMat(s, T.woodTex, T.woodTint, 1.0f, 0.6f, 0.0f, 0.0f, 0.7f);
    MaterialInstance* floorMI = texMat(s, T.floorTex, T.floorTint, T.floorUV, 0.6f, 0.0f, 0.0f, T.floorCC);
    MaterialInstance* leatherMI = texMat(s, "leather_white", T.leatherTint * 1.6f, 0.6f, 0.9f, T.leatherRough - 0.4f, 0.0f, 0.25f, 1.6f);
    MaterialInstance* marbleMI = texMat(s, "marble_01", float3(1.0f, 0.97f, 0.92f), 1.2f, 0.35f, 0.0f, 0.0f, 1.0f);
    MaterialInstance* blackGloss = stdMat(s, {0.01f, 0.01f, 0.012f}, 0.15f, 0.0f, 1.0f);
    MaterialInstance* ceilMI = stdMat(s, T.ceiling, 0.85f);
    MaterialInstance* coveMI = stdMat(s, {0, 0, 0}, 0.5f, 0, 0, T.cove * 30.0f);
    MaterialInstance* pillowSadu = saduMat(s, 0.42f);
    MaterialInstance* pillowPlain = stdMat(s, T.pillowA, 0.9f);

    // ---- floor of the seating area and approach surround
    {
        MeshData fl; addBox(fl, {0, -0.02f, (zBack - APPROACH) * 0.5f}, {xw, 0.02f, (-APPROACH - zBack) * 0.5f});
        addRenderable(s, upload(e, fl), floorMI, false);
        // brass edge between seating area and approach
        MeshData edge; addBox(edge, {0, 0.004f, -APPROACH - 0.015f}, {xw, 0.006f, 0.015f});
        addRenderable(s, upload(e, edge), metalMI, false);
    }
    // ---- walls
    {
        float zf = 17.2f, zl = zf - zBack;
        // side walls (inner faces), lower wainscot in wood / marble
        for (int sd = -1; sd <= 1; sd += 2) {
            MeshData w; addBox(w, {sd * (xw + 0.1f), ceilY * 0.5f, (zBack + zf) * 0.5f}, {0.1f, ceilY * 0.5f, zl * 0.5f});
            addRenderable(s, upload(e, w), wallMI, false);
            MeshData wa; addBox(wa, {sd * (xw - 0.01f), 0.5f, (zBack + zf) * 0.5f}, {0.02f, 0.5f, zl * 0.5f});
            addRenderable(s, upload(e, wa), T.saduWalls || std::string(T.name) == "night" ? woodMI : marbleMI, false);
            MeshData tr; addBox(tr, {sd * (xw - 0.03f), 1.01f, (zBack + zf) * 0.5f}, {0.02f, 0.012f, zl * 0.5f});
            addRenderable(s, upload(e, tr), metalMI, false);
            if (T.saduWalls) {
                MeshData sb; addBox(sb, {sd * (xw - 0.005f), 1.55f, (zBack + zf) * 0.5f}, {0.005f, 0.45f, zl * 0.5f});
                addRenderable(s, upload(e, sb), saduMat(s, 0.9f, true), false);
            }
            if (T.slats) {
                // vertical walnut slats above the wainscot
                MeshData sl;
                for (float z = zBack + 0.2f; z < zf; z += 0.16f)
                    addBox(sl, {sd * (xw - 0.035f), 2.3f, z}, {0.025f, 1.25f, 0.035f});
                addRenderable(s, upload(e, sl), woodMI, false);
            }
        }
        // back wall
        MeshData bw; addBox(bw, {0, ceilY * 0.5f, zBack - 0.1f}, {xw, ceilY * 0.5f, 0.1f});
        addRenderable(s, upload(e, bw), wallMI, false);
        if (T.slats) {
            MeshData sl;
            for (float x = -xw + 0.1f; x < xw; x += 0.16f) addBox(sl, {x, 1.8f, zBack + 0.03f}, {0.035f, 1.8f, 0.025f});
            addRenderable(s, upload(e, sl), woodMI, false);
        }
        if (T.saduWalls) {
            MeshData sb; addBox(sb, {0, 1.55f, zBack + 0.006f}, {xw, 0.45f, 0.005f});
            addRenderable(s, upload(e, sb), saduMat(s, 0.9f), false);
        }
        // ceiling with cove lights along the side walls
        MeshData ce; addBox(ce, {0, ceilY + 0.05f, (zBack + zf) * 0.5f}, {xw, 0.05f, zl * 0.5f});
        addRenderable(s, upload(e, ce), ceilMI, false);
        for (int sd = -1; sd <= 1; sd += 2) {
            MeshData cv; addBox(cv, {sd * (xw - 0.06f), ceilY - 0.02f, (zBack + zf) * 0.5f}, {0.012f, 0.01f, zl * 0.5f});
            addRenderable(s, upload(e, cv), coveMI, false);
        }
        MeshData cvb; addBox(cvb, {0, ceilY - 0.02f, zBack + 0.06f}, {xw, 0.01f, 0.012f});
        addRenderable(s, upload(e, cvb), coveMI, false);
        // ceiling beams across lanes with linear lights
        for (float z = -9.0f; z < 16.0f; z += 3.0f) {
            MeshData bm; addBox(bm, {0, ceilY - 0.12f, z}, {xw, 0.12f, 0.1f});
            addRenderable(s, upload(e, bm), T.slats ? woodMI : ceilMI, false);
            MeshData lt; addBox(lt, {0, ceilY - 0.245f, z}, {xw - 0.2f, 0.006f, 0.025f});
            addRenderable(s, upload(e, lt), stdMat(s, {0, 0, 0}, 0.5f, 0, 0, float3(30.0f, 27.0f, 23.0f)), false);
        }
    }

    // ---- masking unit with themed artwork per lane, neon name across the centre
    {
        for (int i = 0; i < nl; i++) {
            float cx = lanesX[i];
            addQuadMesh(s, {cx + PITCH * 0.5f - 0.015f, 0.98f, 17.25f}, {cx - PITCH * 0.5f + 0.015f, 0.98f, 17.25f},
                    {cx - PITCH * 0.5f + 0.015f, 2.55f, 17.25f}, {cx + PITCH * 0.5f - 0.015f, 2.55f, 17.25f},
                    screenMat(s, "mask_" + std::string(T.name) + "_" + std::to_string(i), std::string(T.name) == "light" ? 6.0f : 9.0f));
        }
        MeshData mu; addBox(mu, {0, 3.1f, 17.2f}, {xw, 0.55f, 0.06f});
        addRenderable(s, upload(e, mu), T.slats ? woodMI : wallMI, false);
        MeshData mb; addBox(mb, {0, 0.95f, 17.24f}, {xw, 0.035f, 0.05f});
        addRenderable(s, upload(e, mb), metalMI, false);
        MeshData mt; addBox(mt, {0, 2.57f, 17.24f}, {xw, 0.02f, 0.05f});
        addRenderable(s, upload(e, mt), metalMI, false);
        // big neon name above the masking unit
        addNeon(s, {0.0f, 3.05f, 17.14f}, {0, 0, -1}, 3.4f, 1.2f, "neon_kufi", T.neon, 9.0f);
    }

    // ---- neon signs on the walls
    addNeon(s, {-xw + 0.06f, 2.35f, -2.0f}, {1, 0, 0}, 3.2f, 1.4f, "neon_ruqaa", T.neon, 10.0f);
    addNeon(s, {xw - 0.06f, 2.35f, 4.0f}, {-1, 0, 0}, 3.2f, 1.4f, "neon_ruqaa", T.neon2, 9.0f);
    addNeon(s, {0.0f, 2.45f, zBack + 0.08f}, {0, 0, 1}, 4.4f, 1.9f, "neon_ruqaa", T.neon, 10.0f);

    // ---- per lane group: ball return, sofa set, coffee table, pendant, score screens
    // groups of two lanes (the last lane alone)
    std::vector<std::pair<int, int>> groups;
    for (int i = 0; i < nl; i += 2) groups.push_back({i, std::min(i + 1, nl - 1)});
    int scoreIdx = 0;
    for (auto [a, b] : groups) {
        float gx = (lanesX[a] + lanesX[b]) * 0.5f;
        if (a == b) gx = lanesX[a] + PITCH * 0.5f;
        // ball return hood + rack with balls
        {
            MeshData br; addRoundedBox(br, {gx, 0.34f, -APPROACH - 0.75f}, {0.26f, 0.34f, 0.62f}, 0.08f, 6);
            addRenderable(s, upload(e, br), blackGloss, true);
            MeshData rk; addRoundedBox(rk, {gx, 0.7f, -APPROACH - 0.75f}, {0.2f, 0.02f, 0.55f}, 0.015f, 3);
            addRenderable(s, upload(e, rk), metalMI, true);
            float3 cols[4][3] = {
                {{0.02f, 0.25f, 0.6f}, {0.6f, 0.75f, 0.95f}, {0.01f, 0.05f, 0.2f}},
                {{0.5f, 0.02f, 0.02f}, {0.95f, 0.55f, 0.1f}, {0.1f, 0.0f, 0.0f}},
                {{0.02f, 0.3f, 0.15f}, {0.75f, 0.9f, 0.3f}, {0.0f, 0.08f, 0.03f}},
                {{0.6f, 0.45f, 0.1f}, {0.98f, 0.9f, 0.6f}, {0.3f, 0.15f, 0.02f}},
            };
            for (int k = 0; k < 4; k++) {
                MaterialInstance* bm = s.mBall->createInstance();
                int c = (k + a) % 4;
                bm->setParameter("colorA", cols[c][0]);
                bm->setParameter("colorB", cols[c][1]);
                bm->setParameter("colorC", cols[c][2]);
                mat4f X = mat4f::translation(float3(gx, 0.72f + BALL_R, -APPROACH - 0.3f - k * 0.235f)) *
                          mat4f(quatf::fromAxisAngle(normalize(float3(0.3f, 1.0f, 0.2f * k)), 1.2f + k));
                addRenderable(s, ballG, bm, true, X);
            }
        }
        // main sofa facing the lanes + two armchairs at the sides
        float sz = -8.4f;
        addSofa(s, mat4f::translation(float3(gx, 0, sz)), 2.7f, 3, leatherMI, metalMI, pillowSadu, pillowPlain);
        addSofa(s, mat4f::translation(float3(gx - 1.55f, 0, sz + 1.15f)) * rotY(1.2f), 0.95f, 1, leatherMI, metalMI, pillowSadu, pillowPlain, true);
        addSofa(s, mat4f::translation(float3(gx + 1.55f, 0, sz + 1.15f)) * rotY(-1.2f), 0.95f, 1, leatherMI, metalMI, pillowSadu, pillowPlain, true);
        // rug under the set
        {
            MeshData rug; addBox(rug, {gx, 0.004f, sz + 0.9f}, {1.7f, 0.004f, 1.25f});
            addRenderable(s, upload(e, rug), saduMat(s, 2.5f, true, 0.6f), false);
        }
        // coffee table: marble top on brass base
        {
            MeshData top; addRoundedBox(top, {gx, 0.4f, sz + 1.25f}, {0.6f, 0.025f, 0.32f}, 0.02f, 4);
            addRenderable(s, upload(e, top), marbleMI, true);
            MeshData base; addRoundedBox(base, {gx, 0.2f, sz + 1.25f}, {0.45f, 0.18f, 0.2f}, 0.03f, 4);
            addRenderable(s, upload(e, base), metalMI, true);
            // tray with cups
            MeshData tray; addCylinder(tray, {gx + 0.2f, 0.425f, sz + 1.25f}, 0.16f, 0.015f, 32);
            addRenderable(s, upload(e, tray), metalMI, true);
            MeshData cups;
            for (int k = 0; k < 4; k++) {
                float ang = k * 1.5708f + 0.4f;
                addCylinder(cups, {gx + 0.2f + 0.08f * std::cos(ang), 0.44f, sz + 1.25f + 0.08f * std::sin(ang)}, 0.025f, 0.04f, 20);
            }
            addRenderable(s, upload(e, cups), stdMat(s, {0.92f, 0.9f, 0.86f}, 0.2f, 0, 1.0f), true);
        }
        // pendant lights above the table
        for (int k = -1; k <= 1; k += 2) {
            float px = gx + k * 0.45f, pz = sz + 1.2f;
            MeshData rod; addBox(rod, {px, 3.1f, pz}, {0.004f, 0.5f, 0.004f});
            addRenderable(s, upload(e, rod), metalMI, false);
            std::vector<float2> shade = {{0.02f, 0.0f}, {0.2f, 0.0f}, {0.19f, 0.03f}, {0.12f, 0.22f}, {0.03f, 0.26f}, {0.0f, 0.27f}};
            MeshData sh; addLathe(sh, shade, 40);
            for (auto& p : sh.pos) p += float3(px, 2.35f, pz);
            addRenderable(s, upload(e, sh), metalMI, false);
            MeshData bulb; addCylinder(bulb, {px, 2.345f, pz}, 0.17f, 0.006f, 32);
            addRenderable(s, upload(e, bulb), stdMat(s, {0, 0, 0}, 0.5f, 0, 0, float3(60.0f, 48.0f, 32.0f)), false);
            addSpot(s, {px, 2.33f, pz}, {px, 0.0f, pz}, 1800.0f, 0.6f, 1.1f, k < 0, {1.0f, 0.82f, 0.6f}, 4.0f);
        }
        // score screens: one above each lane of the group, hanging over the approach
        for (int li : {a, b}) {
            if (li == b && a == b) break;
            float lx = lanesX[li];
            float sy = 2.55f, szs = -3.3f;
            mat4f X = mat4f::translation(float3(lx, sy, szs)) * rotX(0.2f);
            MeshData fr; addRoundedBox(fr, {0, 0, 0.0f}, {0.68f, 0.4f, 0.035f}, 0.02f, 4, X);
            addRenderable(s, upload(e, fr), blackGloss, true);
            // screen surface on the side facing the seats (-z)
            float3 p0 = (X * float4(0.64f, -0.36f, -0.037f, 1)).xyz, p1 = (X * float4(-0.64f, -0.36f, -0.037f, 1)).xyz;
            float3 p2 = (X * float4(-0.64f, 0.36f, -0.037f, 1)).xyz, p3 = (X * float4(0.64f, 0.36f, -0.037f, 1)).xyz;
            // texture u runs left->right as seen from the seats (looking +z): left is +x
            addQuadMesh(s, p0, p1, p2, p3, screenMat(s, "score_" + std::to_string(scoreIdx % 4), 8.0f));
            // light from the screen
            addPoint(s, (X * float4(0, 0, -0.6f, 1)).xyz, 200.0f, {0.65f, 0.72f, 1.0f}, 2.5f);
            MeshData rods;
            for (int k = -1; k <= 1; k += 2) addBox(rods, {lx + k * 0.4f, (sy + 0.4f + ceilY) * 0.5f, szs}, {0.008f, (ceilY - sy - 0.4f) * 0.5f, 0.008f});
            addRenderable(s, upload(e, rods), metalMI, false);
            scoreIdx++;
        }
    }

    // ---- lights for the seating area
    for (float x = -xw + 1.5f; x < xw; x += 3.4f) {
        addSpot(s, {x, ceilY - 0.1f, -6.5f}, {x, 0.0f, -7.5f}, 5000.0f, 0.5f, 1.0f, false, {1.0f, 0.88f, 0.72f}, 6.0f);
    }
    // wall washers grazing the side and back walls
    for (float z = zBack + 1.2f; z < 16.5f; z += 2.6f) {
        for (int sd = -1; sd <= 1; sd += 2)
            addSpot(s, {sd * (xw - 0.35f), ceilY - 0.15f, z}, {sd * (xw + 0.05f), 0.6f, z}, 1600.0f, 0.35f, 0.8f, false, {1.0f, 0.8f, 0.58f}, 5.0f);
    }
    for (float x = -xw + 1.0f; x < xw; x += 2.4f)
        addSpot(s, {x, ceilY - 0.15f, zBack + 0.4f}, {x, 0.6f, zBack - 0.05f}, 1600.0f, 0.35f, 0.8f, false, {1.0f, 0.8f, 0.58f}, 5.0f);
    // ceiling uplights: warm wash on the ceiling between the beams (keeps it from reading cold/blue)
    for (float z = zBack + 1.5f; z < 16.0f; z += 3.0f)
        for (float x = -xw + 1.2f; x < xw; x += 3.0f)
            addPoint(s, {x, ceilY - 0.6f, z}, 450.0f, T.cove, 2.2f);
    // cove wash
    for (float z = zBack + 1.0f; z < 16.0f; z += 4.0f) {
        addPoint(s, {-xw + 0.3f, ceilY - 0.3f, z}, 500.0f, T.cove, 3.0f);
        addPoint(s, {xw - 0.3f, ceilY - 0.3f, z}, 500.0f, T.cove, 3.0f);
    }
}
