"""Draws the Orange launcher icon: a 3D-looking orange, rendered by hand (numpy + Pillow).

Writes icons/orange/{full,background,foreground}.png at 1024 px, the layout the
build reads for a picture default icon. Run: python3 assets/make_orange_icon.py
"""
import os
import numpy as np
from PIL import Image, ImageFilter

S = 2048           # render size, scaled down to 1024 at the end
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "icons", "orange")
rng = np.random.default_rng(7)


def smooth_noise(size, cells, seed):
    g = np.random.default_rng(seed).random((cells + 1, cells + 1))
    img = Image.fromarray((g * 255).astype(np.uint8)).resize((size, size), Image.BICUBIC)
    return np.asarray(img, dtype=np.float32) / 255.0


def norm(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-6)


def render_orange():
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    cx, cy, R = S * 0.5, S * 0.55, S * 0.285
    dx, dy = (xx - cx) / R, (yy - cy) / R
    r2 = dx * dx + dy * dy
    inside = r2 <= 1.0
    dz = np.sqrt(np.clip(1.0 - r2, 0, 1))
    n = np.stack([dx, dy, dz], -1)

    # peel: fine dimples perturb the normal
    bump = smooth_noise(S, 260, 1) * 0.6 + smooth_noise(S, 520, 2) * 0.4
    gy, gx = np.gradient(bump)
    n = norm(n + np.stack([gx, gy, np.zeros_like(gx)], -1) * 13.0 * (0.4 + 0.6 * dz[..., None]))

    L = norm(np.array([-0.55, -0.62, 0.56], dtype=np.float32))
    V = np.array([0, 0, 1], dtype=np.float32)
    ndl = np.clip((n * L).sum(-1), 0, 1)
    wrap = np.clip(((n * L).sum(-1) + 0.35) / 1.35, 0, 1)        # soft wrap light: fruit-like
    H = norm(L + V)
    spec = np.clip((n * H).sum(-1), 0, 1) ** 46 * 0.75
    spec2 = np.clip((n * H).sum(-1), 0, 1) ** 8 * 0.12
    rim = (1 - dz) ** 2.2

    base_hi = np.array([255, 178, 52], np.float32)
    base_mid = np.array([255, 132, 8], np.float32)
    base_lo = np.array([204, 74, 0], np.float32)
    t = wrap[..., None]
    col = np.where(t > 0.5, base_mid + (base_hi - base_mid) * ((t - 0.5) * 2),
                   base_lo + (base_mid - base_lo) * (t * 2))
    col = col * (0.95 + 0.10 * bump[..., None])                   # mottled peel
    col += np.array([255, 120, 20], np.float32) * (rim[..., None] * 0.22 * (1 - ndl[..., None]))  # bounce light
    col += 255.0 * (spec + spec2)[..., None] * np.array([1, 0.96, 0.9], np.float32)
    col *= (1 - 0.22 * np.clip(r2 ** 3, 0, 1))[..., None]         # ambient occlusion at the edge
    col = np.clip(col, 0, 255)

    # soft antialiased silhouette
    edge = np.clip((1.0 - np.sqrt(r2)) * R / 2.2, 0, 1)
    alpha = edge
    rgba = np.zeros((S, S, 4), np.float32)
    rgba[..., :3] = col
    rgba[..., 3] = alpha * 255

    orange = Image.fromarray(rgba.astype(np.uint8), "RGBA")

    # stem dimple + leaf drawn on a separate layer
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = layer.load()
    lx, ly = cx + R * 0.02, cy - R * 0.97
    # dark calyx
    cal = np.zeros((S, S), np.float32)
    ddx, ddy = (xx - lx) / (R * 0.20), (yy - ly) / (R * 0.075)
    cal = np.clip(1.0 - (ddx ** 2 + ddy ** 2), 0, 1) ** 0.5
    cal_rgba = np.zeros((S, S, 4), np.uint8)
    shade = (70 + 40 * (1 - cal)).astype(np.uint8)
    cal_rgba[..., 0] = shade * 0 + 78
    cal_rgba[..., 1] = (60 + 30 * cal).astype(np.uint8)
    cal_rgba[..., 2] = 18
    cal_rgba[..., 3] = (np.clip(cal * 3, 0, 1) * 255).astype(np.uint8)
    layer = Image.alpha_composite(layer, Image.fromarray(cal_rgba, "RGBA"))

    # leaf: rotated ellipse with a lit gradient and a centre vein
    lcx, lcy = cx + R * 0.36, cy - R * 1.10
    ang = np.deg2rad(-28)
    u = (xx - lcx) * np.cos(ang) + (yy - lcy) * np.sin(ang)
    v = -(xx - lcx) * np.sin(ang) + (yy - lcy) * np.cos(ang)
    a, b = R * 0.50, R * 0.19
    taper = 1 - np.clip(np.abs(u) / a, 0, 1) ** 2
    half = b * np.sqrt(np.clip(taper, 0, 1)) * (1 - 0.25 * (u / a))
    inl = np.abs(v) < half
    lit = np.clip(0.5 - v / (2 * np.maximum(half, 1)) + 0.15 * (-u / a), 0, 1)
    leaf = np.zeros((S, S, 4), np.float32)
    leaf[..., 0] = 40 + 60 * lit
    leaf[..., 1] = 120 + 90 * lit
    leaf[..., 2] = 24 + 20 * lit
    vein = np.abs(v) < R * 0.012
    leaf[vein & inl, 0] += 45
    leaf[vein & inl, 1] += 40
    soft = np.clip((half - np.abs(v)) / 3.0, 0, 1)
    leaf[..., 3] = np.where(np.abs(u) < a, soft, 0) * 255
    layer = Image.alpha_composite(layer, Image.fromarray(np.clip(leaf, 0, 255).astype(np.uint8), "RGBA"))

    # small stem
    st = np.zeros((S, S, 4), np.float32)
    sx0, sy0 = lx, ly + R * 0.02
    mask = (np.abs(xx - sx0 - (sy0 - yy) * 0.10) < R * 0.032) & (yy < sy0) & (yy > sy0 - R * 0.11)
    st[mask] = (104, 78, 34, 255)
    layer = Image.alpha_composite(layer, Image.fromarray(st.astype(np.uint8), "RGBA").filter(ImageFilter.GaussianBlur(2)))

    orange = Image.alpha_composite(orange, layer)

    # glossy window highlight
    hl = np.zeros((S, S), np.float32)
    hx, hy = (xx - (cx - R * 0.42)) / (R * 0.26), (yy - (cy - R * 0.50)) / (R * 0.15)
    hl = np.clip(1.0 - (hx ** 2 + hy ** 2), 0, 1) ** 1.4 * 0.55
    hl_rgba = np.zeros((S, S, 4), np.uint8)
    hl_rgba[..., :3] = 255
    hl_rgba[..., 3] = (hl * 255 * (alpha > 0.5)).astype(np.uint8)
    orange = Image.alpha_composite(orange, Image.fromarray(hl_rgba, "RGBA").rotate(-0, resample=Image.BICUBIC))
    return orange, (cx, cy, R)


def shadow(cx, cy, R):
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    ex, ey = (xx - cx) / (R * 0.95), (yy - (cy + R * 1.02)) / (R * 0.17)
    a = np.clip(1.0 - (ex ** 2 + ey ** 2), 0, 1) ** 1.2 * 0.55
    img = np.zeros((S, S, 4), np.uint8)
    img[..., 0], img[..., 1], img[..., 2] = 90, 30, 0
    img[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(img, "RGBA").filter(ImageFilter.GaussianBlur(S * 0.012))


def background():
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    d = np.sqrt((xx - S * 0.35) ** 2 + (yy - S * 0.25) ** 2) / (S * 1.0)
    d = np.clip(d, 0, 1)[..., None]
    c0 = np.array([255, 226, 160], np.float32)   # warm cream glow
    c1 = np.array([255, 160, 40], np.float32)
    c2 = np.array([236, 104, 0], np.float32)
    t = d
    col = np.where(t < 0.5, c0 + (c1 - c0) * (t * 2), c1 + (c2 - c1) * ((t - 0.5) * 2))
    img = np.dstack([np.clip(col, 0, 255), np.full((S, S, 1), 255.0)]).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


def main():
    os.makedirs(OUT, exist_ok=True)
    orange, (cx, cy, R) = render_orange()
    sh = shadow(cx, cy, R)
    fg = Image.alpha_composite(sh, orange)
    bg = background()
    full = Image.alpha_composite(bg, fg)
    for name, im in (("foreground", fg), ("background", bg), ("full", full)):
        im.resize((1024, 1024), Image.LANCZOS).save(os.path.join(OUT, name + ".png"), optimize=True)
    print("ok", OUT)


if __name__ == "__main__":
    main()
