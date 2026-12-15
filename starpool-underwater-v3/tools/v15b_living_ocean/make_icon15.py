"""Generate bespoke 3D layered PICO app icons for 星潭沉眠 · StarPool
strictly conforming to PICO 6.3 spatial-design app-icon-and-layered-design guidelines:
  - icon_3d_layer_0.png (1024x1024 RGBA): opaque inscribed circle depth ocean + caustic rays
  - icon_3d_layer_1.png (1024x1024 RGBA): crisp sharp-edged foreground whale + golden pearl/jelly emblem
  - icon_3d_sdf_0.png / icon_3d_sdf_1.png (1024x1024 RGBA): Euclidean SDF maps
  - ic_spatial_launcher.png (1024x1024 RGBA) & ic_launcher_foreground.png (1424x1424 RGBA)
"""
from pathlib import Path
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "icon_cache"
OUT.mkdir(parents=True, exist_ok=True)


def cubic_bezier(p0, p1, p2, p3, n=48):
    t = np.linspace(0.0, 1.0, n)[:, None]
    u = 1.0 - t
    pts = (u ** 3) * p0 + 3.0 * (u ** 2) * t * p1 + 3.0 * u * (t ** 2) * p2 + (t ** 3) * p3
    return [(float(x), float(y)) for x, y in pts]


def edt_1d_parabola(f):
    # Felzenszwalb & Huttenlocher O(N) 1D squared Euclidean distance transform across rows/cols
    h, w = f.shape
    v = np.zeros((h, w), dtype=np.int32)
    z = np.zeros((h, w + 1), dtype=np.float32)
    z[:, 0] = -1e12
    z[:, 1] = 1e12
    # Vectorized over rows per column step q would still loop w; fast enough for 1024 at C/NumPy or scipy check
    return None


def compute_sdf(alpha_u8: np.ndarray, spread_px: float = 48.0) -> np.ndarray:
    inside = alpha_u8 >= 128
    try:
        from scipy.ndimage import distance_transform_edt
        d_out = distance_transform_edt(~inside)
        d_in = distance_transform_edt(inside)
        signed = np.where(inside, d_in, -d_out)
    except Exception:
        # Fast multi-scale downsample+upsample Euclidean fallback if scipy unavailable
        h, w = alpha_u8.shape
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        ys, xs = np.nonzero(inside ^ np.roll(inside, 1, axis=0) | inside ^ np.roll(inside, 1, axis=1))
        # Downsample 4x for rapid exact distance to boundary
        s_in = inside[::4, ::4]
        bnd = (s_in ^ np.roll(s_in, 1, axis=0)) | (s_in ^ np.roll(s_in, 1, axis=1))
        by, bx = np.nonzero(bnd)
        py, px = np.mgrid[0:s_in.shape[0], 0:s_in.shape[1]].astype(np.float32)
        d2 = np.full(s_in.shape, 1e9, dtype=np.float32)
        for chunk in range(0, len(by), 128):
            cy = by[chunk:chunk + 128][:, None, None]
            cx = bx[chunk:chunk + 128][:, None, None]
            cd2 = np.min((py[None, :, :] - cy) ** 2 + (px[None, :, :] - cx) ** 2, axis=0)
            d2 = np.minimum(d2, cd2)
        d_lr = np.sqrt(d2) * 4.0
        d_hr = np.asarray(Image.fromarray(d_lr).resize((w, h), Image.BILINEAR))
        signed = np.where(inside, d_hr, -d_hr)
    norm = np.clip(0.5 + 0.5 * (signed / spread_px), 0.0, 1.0)
    val = np.round(norm * 255.0).astype(np.uint8)
    sdf = np.zeros((alpha_u8.shape[0], alpha_u8.shape[1], 4), dtype=np.uint8)
    sdf[..., 0] = val
    sdf[..., 1] = val
    sdf[..., 2] = val
    sdf[..., 3] = val
    return sdf


def make_layer0(size=1024):
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    nx = (xx - (size * 0.5 - 0.5)) / (size * 0.5)
    ny = (yy - (size * 0.5 - 0.5)) / (size * 0.5)
    r = np.sqrt(nx * nx + ny * ny)
    inside = r <= 1.0

    # Deep ocean twilight radial + vertical gradient (avoids pure black per PICO guidelines)
    t_v = np.clip((ny + 1.0) * 0.5, 0.0, 1.0)
    tl_glow = np.exp(-((nx + 0.42) ** 2 + (ny + 0.52) ** 2) * 1.45)

    # Diagonal volumetric sunlight rays entering from upper-left
    ang_u = (nx * 0.72 + ny * 0.69)
    ang_v = (-nx * 0.69 + ny * 0.72)
    ray_base = np.clip(np.sin(ang_u * 13.0 + 0.6) * 0.5 + 0.5, 0.0, 1.0) ** 2.2
    ray_beam = ray_base * np.exp(-np.clip(ang_v + 0.85, 0.0, 2.5) * 1.15) * np.clip(1.0 - t_v * 0.85, 0.0, 1.0)
    ray_soft = (np.clip(np.sin(ang_u * 7.5 - 0.8) * 0.5 + 0.5, 0.0, 1.0) ** 2.6) * np.clip(0.95 - t_v, 0.0, 1.0)

    # Soft abyssal horizon caustics ripple wave near lower third
    ripple = 0.5 + 0.5 * np.sin(nx * 9.0 + np.cos(ny * 7.5) * 1.8)
    abyss_band = np.exp(-((ny - 0.34) ** 2) * 5.2) * (ripple ** 2.0)

    # Subtle orbital starpool depth rings
    ring1 = np.exp(-((r - 0.66) ** 2) / (0.012 ** 2)) * 0.18
    ring2 = np.exp(-((r - 0.83) ** 2) / (0.008 ** 2)) * 0.12

    top_col = np.array([28.0, 134.0, 174.0], dtype=np.float32) / 255.0
    mid_col = np.array([12.0, 58.0, 102.0], dtype=np.float32) / 255.0
    bot_col = np.array([7.0, 28.0, 56.0], dtype=np.float32) / 255.0

    bg = np.where(t_v[..., None] < 0.48,
                  top_col * (1.0 - t_v[..., None] / 0.48) + mid_col * (t_v[..., None] / 0.48),
                  mid_col * (1.0 - (t_v[..., None] - 0.48) / 0.52) + bot_col * ((t_v[..., None] - 0.48) / 0.52))

    # Add sunlit teal-gold caustic light shafts & warm pearl aura
    bg += tl_glow[..., None] * np.array([0.16, 0.34, 0.38], dtype=np.float32)
    bg += ray_beam[..., None] * np.array([0.22, 0.36, 0.34], dtype=np.float32)
    bg += ray_soft[..., None] * np.array([0.12, 0.24, 0.28], dtype=np.float32)
    bg += abyss_band[..., None] * np.array([0.08, 0.20, 0.26], dtype=np.float32)
    bg += (ring1 + ring2)[..., None] * np.array([0.38, 0.78, 0.90], dtype=np.float32)

    # Fine starpool light dust specks
    rng = np.random.default_rng(42015)
    for _ in range(44):
        sx = float(rng.uniform(-0.78, 0.78))
        sy = float(rng.uniform(-0.78, 0.78))
        if sx * sx + sy * sy > 0.78:
            continue
        rad = float(rng.uniform(0.004, 0.013))
        amp = float(rng.uniform(0.25, 0.72))
        col = np.array([1.0, 0.92, 0.68], dtype=np.float32) if rng.random() < 0.45 else np.array([0.70, 0.96, 1.0], dtype=np.float32)
        d_sp = np.exp(-(((nx - sx) ** 2 + (ny - sy) ** 2) / (rad ** 2)))
        bg += d_sp[..., None] * amp * col

    # Soft vignette inside inscribed circle without ever going pure black
    bg *= (1.0 - 0.18 * (r ** 2))[..., None]
    rgb = np.clip(bg * 255.0, 0, 255).astype(np.uint8)
    alpha = np.where(inside, 255, 0).astype(np.uint8)
    rgba = np.dstack((rgb, alpha))
    return Image.fromarray(rgba, mode="RGBA")


def build_foreground_shapes(size=1024, hard_edge=True):
    # Supersample 4x for ultra-crisp geometry, threshold alpha cleanly if hard_edge=True
    S = size * 4
    mask_whale = Image.new("L", (S, S), 0)
    dw = ImageDraw.Draw(mask_whale)

    # Coordinates normalized to [0..S] with generous central buffer (~24% inset)
    def p(x, y):
        return (x * S, y * S)

    # Sweeping Humpback Whale silhouette (soaring upward from lower-left into starry pelagic arc)
    # Upper dorsal contour from snout right-top around sleek arc to tail stock left-bottom
    dorsal = (
        cubic_bezier(np.array(p(0.73, 0.44)), np.array(p(0.64, 0.36)), np.array(p(0.49, 0.36)), np.array(p(0.38, 0.44)), 56)
        + cubic_bezier(np.array(p(0.38, 0.44)), np.array(p(0.30, 0.50)), np.array(p(0.26, 0.60)), np.array(p(0.24, 0.69)), 40)
    )
    ventral = (
        cubic_bezier(np.array(p(0.28, 0.71)), np.array(p(0.34, 0.62)), np.array(p(0.42, 0.55)), np.array(p(0.55, 0.53)), 44)
        + cubic_bezier(np.array(p(0.55, 0.53)), np.array(p(0.66, 0.51)), np.array(p(0.72, 0.47)), np.array(p(0.73, 0.44)), 36)
    )
    body_poly = dorsal + ventral
    dw.polygon(body_poly, fill=255)

    # Dorsal hump accent
    hump_poly = cubic_bezier(np.array(p(0.43, 0.40)), np.array(p(0.40, 0.37)), np.array(p(0.37, 0.40)), np.array(p(0.36, 0.45)), 24)
    dw.polygon(hump_poly + [p(0.44, 0.43)], fill=255)

    # Graceful sweeping pectoral wing arching down-right
    pec_poly = (
        cubic_bezier(np.array(p(0.55, 0.51)), np.array(p(0.52, 0.62)), np.array(p(0.46, 0.70)), np.array(p(0.40, 0.73)), 40)
        + cubic_bezier(np.array(p(0.40, 0.73)), np.array(p(0.45, 0.65)), np.array(p(0.48, 0.56)), np.array(p(0.49, 0.50)), 40)
    )
    dw.polygon(pec_poly, fill=255)

    # Sculpted crescent whale fluke (right & left blades sweeping cleanly from tail stock (0.26, 0.70))
    fluke_l = (
        cubic_bezier(np.array(p(0.25, 0.69)), np.array(p(0.20, 0.67)), np.array(p(0.16, 0.71)), np.array(p(0.16, 0.77)), 36)
        + cubic_bezier(np.array(p(0.16, 0.77)), np.array(p(0.20, 0.73)), np.array(p(0.24, 0.72)), np.array(p(0.27, 0.71)), 36)
    )
    fluke_r = (
        cubic_bezier(np.array(p(0.27, 0.71)), np.array(p(0.31, 0.73)), np.array(p(0.35, 0.77)), np.array(p(0.36, 0.82)), 36)
        + cubic_bezier(np.array(p(0.36, 0.82)), np.array(p(0.31, 0.79)), np.array(p(0.26, 0.75)), np.array(p(0.25, 0.69)), 36)
    )
    dw.polygon(fluke_l, fill=255)
    dw.polygon(fluke_r, fill=255)

    # Luminous golden StarPool portal orb / moon jellyfish bell above & ahead of the whale's curve
    mask_orb = Image.new("L", (S, S), 0)
    do = ImageDraw.Draw(mask_orb)
    cx_o, cy_o, r_o = 0.64 * S, 0.30 * S, 0.068 * S
    do.ellipse((cx_o - r_o, cy_o - r_o, cx_o + r_o, cy_o + r_o), fill=255)
    # Companion little silver reef fish silhouette inside the curve
    mask_fish = Image.new("L", (S, S), 0)
    df = ImageDraw.Draw(mask_fish)
    fish_poly = (
        cubic_bezier(np.array(p(0.66, 0.64)), np.array(p(0.62, 0.60)), np.array(p(0.57, 0.61)), np.array(p(0.54, 0.64)), 28)
        + cubic_bezier(np.array(p(0.54, 0.64)), np.array(p(0.52, 0.61)), np.array(p(0.51, 0.67)), np.array(p(0.54, 0.65)), 20)
        + cubic_bezier(np.array(p(0.54, 0.65)), np.array(p(0.58, 0.67)), np.array(p(0.63, 0.67)), np.array(p(0.66, 0.64)), 28)
    )
    df.polygon(fish_poly, fill=255)

    mw = np.asarray(mask_whale.resize((size, size), Image.LANCZOS), dtype=np.float32) / 255.0
    mo = np.asarray(mask_orb.resize((size, size), Image.LANCZOS), dtype=np.float32) / 255.0
    mf = np.asarray(mask_fish.resize((size, size), Image.LANCZOS), dtype=np.float32) / 255.0

    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    nx = (xx - (size * 0.5 - 0.5)) / (size * 0.5)
    ny = (yy - (size * 0.5 - 0.5)) / (size * 0.5)

    # Rich pearl-aqua gradient on whale body & bright sunlit cyan dorsal highlight
    grad_w = np.clip((0.55 - ny) * 0.9 + (nx + 0.3) * 0.35, 0.0, 1.0)
    whale_col = (
        (1.0 - grad_w[..., None]) * np.array([138.0, 214.0, 238.0], dtype=np.float32)
        + grad_w[..., None] * np.array([238.0, 250.0, 255.0], dtype=np.float32)
    )
    # Warm golden pearl gradient on orb
    d_o = np.sqrt(((xx / size - 0.64) ** 2 + (yy / size - 0.30) ** 2)) / 0.068
    orb_col = (
        np.clip(1.0 - d_o * 0.55, 0.0, 1.0)[..., None] * np.array([255.0, 248.0, 212.0], dtype=np.float32)
        + np.clip(d_o * 0.55, 0.0, 1.0)[..., None] * np.array([248.0, 194.0, 82.0], dtype=np.float32)
    )
    # Pale silver-aqua fish
    fish_col = np.broadcast_to(np.array([210.0, 242.0, 252.0], dtype=np.float32), (size, size, 3))

    comb_a = np.maximum(mw, np.maximum(mo, mf))
    rgb = np.zeros((size, size, 3), dtype=np.float32)
    w_sum = np.maximum(1e-5, mw + mo + mf)
    rgb = (mw[..., None] * whale_col + mo[..., None] * orb_col + mf[..., None] * fish_col) / w_sum[..., None]

    # Inscribed circle safety clamp
    in_circ = (nx * nx + ny * ny) <= 0.94
    comb_a = np.where(in_circ, comb_a, 0.0)
    if hard_edge:
        # PICO spec: crisp sharp edges on foreground layers (no semi-transparent fringes)
        a_u8 = np.where(comb_a >= 0.45, 255, 0).astype(np.uint8)
        rgb = np.where(a_u8[..., None] > 0, rgb, 0.0)
    else:
        a_u8 = np.clip(np.round(comb_a * 255.0), 0, 255).astype(np.uint8)

    rgba = np.dstack((np.clip(np.round(rgb), 0, 255).astype(np.uint8), a_u8))
    return Image.fromarray(rgba, mode="RGBA")


bg = make_layer0(1024)
fg_hard = build_foreground_shapes(1024, hard_edge=True)
fg_smooth = build_foreground_shapes(1024, hard_edge=False)

bg.save(OUT / "icon_3d_layer_0.png")
fg_hard.save(OUT / "icon_3d_layer_1.png")

sdf0 = Image.fromarray(compute_sdf(np.asarray(bg)[..., 3], spread_px=56.0), mode="RGBA")
sdf1 = Image.fromarray(compute_sdf(np.asarray(fg_hard)[..., 3], spread_px=42.0), mode="RGBA")
sdf0.save(OUT / "icon_3d_sdf_0.png")
sdf1.save(OUT / "icon_3d_sdf_1.png")

# Composite launcher icon with subtle ambient drop-shadow + warm golden aura behind the portal pearl
aura = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
da = ImageDraw.Draw(aura)
da.ellipse((int(0.51 * 1024), int(0.17 * 1024), int(0.77 * 1024), int(0.43 * 1024)), fill=(255, 212, 118, 125))
aura = aura.filter(ImageFilter.GaussianBlur(radius=34))

fg_shadow_mask = Image.fromarray(np.asarray(fg_smooth)[..., 3], mode="L").filter(ImageFilter.GaussianBlur(radius=18))
shadow = Image.new("RGBA", (1024, 1024), (4, 14, 28, 0))
shadow.putalpha(fg_shadow_mask.point(lambda p: int(p * 0.48)))

comp = bg.copy()
comp.alpha_composite(aura)
comp.alpha_composite(shadow, dest=(0, 12))
comp.alpha_composite(fg_smooth)
# Enforce exact inscribed circle clip on composite
yy, xx = np.mgrid[0:1024, 0:1024].astype(np.float32)
c_arr = np.asarray(comp).copy()
in_c = ((xx - 511.5) ** 2 + (yy - 511.5) ** 2) <= (511.5 ** 2)
c_arr[..., 3] = np.where(in_c, 255, 0)
launcher = Image.fromarray(c_arr, mode="RGBA")
launcher.save(OUT / "ic_spatial_launcher.png")

# 1424x1424 Android adaptive foreground with clean margin
adaptive_fg = Image.new("RGBA", (1424, 1424), (0, 0, 0, 0))
scaled = fg_smooth.resize((980, 980), Image.LANCZOS)
adaptive_fg.alpha_composite(scaled, dest=((1424 - 980) // 2, (1424 - 980) // 2))
adaptive_fg.save(OUT / "ic_launcher_foreground.png")

for fn in ["icon_3d_layer_0.png", "icon_3d_layer_1.png", "icon_3d_sdf_0.png", "icon_3d_sdf_1.png", "ic_spatial_launcher.png", "ic_launcher_foreground.png"]:
    im = Image.open(OUT / fn)
    arr = np.asarray(im)
    print(f"ICON {fn:28s} size={im.size} cornerA={int(arr[0,0,3])} centerA={int(arr[im.size[1]//2, im.size[0]//2, 3])}")
