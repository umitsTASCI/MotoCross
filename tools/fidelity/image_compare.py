#!/usr/bin/env python3
"""Numeric fidelity comparison between an OEM gauge photo and a render.

This tool does one thing: it aligns two images on a caller-supplied dial box,
then reports SSIM and mean CIE76 colour difference (dE) as numbers. It never
claims "identical" and it never invents a PASS.

Accepted input:
  --reference <oem.png>            OEM gauge photo / screenshot
  --render <render.png>            app render (screenshot or synthetic)
  --reference-dial-box x1,y1,x2,y2 axis-aligned dial rectangle in the
                                   reference image (exactly one of the two
                                   reference regions)
  --reference-quad x1,y1,...,x4,y4 four corners of the TFT content, clockwise
                                   from top-left, pixels in the reference
                                   image (exactly one of the two)
  --render-dial-box x1,y1,x2,y2    pixels in the render image
  --render-dial-ratio x1,y1,x2,y2  fractions (0..1) of the render image,
                                   used when the render has a different size
  --render-quad x1,y1,...,x4,y4    four corners, clockwise from top-left,
                                   pixels in the render image (exactly one
                                   of the three render regions)
  --out <dir>                      diff_heatmap.png + result.json + result.md
  --aspect-fit stretch|crop        stretch (default) scales the render crop
                                   straight to the reference size; crop first
                                   centre-trims the wider crop to the reference
                                   aspect and records the trim in result.json
  --ssim-min 0.90                  PASS threshold (inclusive)
  --deltae-max 12                  PASS threshold for mean dE (inclusive)

Method:
  1. Both images are loaded. A dial region given as a quad is rectified with a
     homography (numpy solve + bilinear inverse sampling): the quad is mapped to
     an axis-aligned rectangle whose width is the mean of the top/bottom edge
     lengths and whose height is the mean of the left/right edge lengths. A
     dial region given as a box is cropped as before. The render region is then
     rescaled to the reference region size with Lanczos. No aspect padding: both
     regions are defined to be the same physical area.
  2. SSIM is computed on grayscale (Rec.709 luma) with an 8x8 uniform sliding
     window over the valid region only, C1 = (0.01*L)^2, C2 = (0.03*L)^2,
     L = 255 -- the standard Wang et al. constants. The map is averaged.
  3. Mean and p95 dE76 are computed in CIE Lab (D65) over pixels that are not
     blank letterbox in *both* images (luma < 12 or > 243 counts as blank).
     The covered fraction is reported as mask_coverage.
  4. diff_heatmap.png maps mean per-pixel |dRGB| through gray -> red.

A quad must be four distinct, convex, non-collinear points inside the image;
anything else is a usage error (exit 4), never a PASS. The quad actually used
and the warped size are written into result.json/result.md.

Verdict: PASS only when ssim >= --ssim-min AND deltae_mean <= --deltae-max.
Any input that cannot be measured is NOT MEASURED with a reason.

Exit codes: 0 PASS, 2 FAIL, 3 NOT MEASURED, 4 usage error.
"""

from __future__ import annotations

import argparse
import json
import sys
import traceback
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
from PIL import Image, UnidentifiedImageError

EXIT_PASS = 0
EXIT_FAIL = 2
EXIT_NOT_MEASURED = 3
EXIT_USAGE = 4

SSIM_WINDOW = 8
SSIM_L = 255.0
SSIM_C1 = (0.01 * SSIM_L) ** 2
SSIM_C2 = (0.03 * SSIM_L) ** 2
BLANK_DARK = 12.0
BLANK_LIGHT = 243.0
MIN_MASK_COVERAGE = 0.05
EPS = 1e-12
MIN_QUAD_SIDE = 8
QUAD_POINT_EPS = 1.5

RFC3339 = "%Y-%m-%dT%H:%M:%SZ"


class UsageError(Exception):
    """Bad command line: exit 4, never a measurement."""


class NotMeasured(Exception):
    """Input that cannot produce a number: exit 3, never a PASS."""

    def __init__(self, reason: str) -> None:
        super().__init__(reason)
        self.reason = reason


class _Parser(argparse.ArgumentParser):
    def error(self, message: str):  # argparse default is exit 2 = FAIL here
        raise UsageError(message)


def parse_box(text: str, name: str) -> tuple[int, int, int, int]:
    parts = text.split(",")
    if len(parts) != 4:
        raise UsageError(f"{name} must be x1,y1,x2,y2 (got {text!r})")
    try:
        values = [int(round(float(p.strip()))) for p in parts]
    except ValueError:
        raise UsageError(f"{name} must hold four numbers (got {text!r})") from None
    x1, y1, x2, y2 = values
    if x2 <= x1 or y2 <= y1:
        raise UsageError(f"{name} has no area: x2<=x1 or y2<=y1 (got {text!r})")
    return x1, y1, x2, y2


def parse_ratio(text: str) -> tuple[float, float, float, float]:
    parts = text.split(",")
    if len(parts) != 4:
        raise UsageError(f"--render-dial-ratio must be x1,y1,x2,y2 (got {text!r})")
    try:
        x1, y1, x2, y2 = [float(p.strip()) for p in parts]
    except ValueError:
        raise UsageError(f"--render-dial-ratio must hold four numbers (got {text!r})") from None
    if not all(0.0 <= v <= 1.0 for v in (x1, y1, x2, y2)):
        raise UsageError("--render-dial-ratio values must be within 0..1")
    if x2 <= x1 or y2 <= y1:
        raise UsageError("--render-dial-ratio has no area: x2<=x1 or y2<=y1")
    return x1, y1, x2, y2


def parse_quad(text: str, name: str) -> np.ndarray:
    """x1,y1,x2,y2,x3,y3,x4,y4 (clockwise from top-left) -> 4x2 float array."""
    parts = text.replace(";", ",").split(",")
    if len(parts) != 8:
        raise UsageError(
            f"{name} must be x1,y1,x2,y2,x3,y3,x4,y4 (4 corners, got {text!r})"
        )
    try:
        values = [float(p.strip()) for p in parts]
    except ValueError:
        raise UsageError(f"{name} must hold eight numbers (got {text!r})") from None
    return np.array(values, dtype=np.float64).reshape(4, 2)


def quad_target_size(quad: np.ndarray) -> tuple[int, int]:
    """Rectified size: mean of opposite edge lengths (pixel-index space)."""
    top = float(np.hypot(*(quad[1] - quad[0])))
    bottom = float(np.hypot(*(quad[2] - quad[3])))
    left = float(np.hypot(*(quad[3] - quad[0])))
    right = float(np.hypot(*(quad[2] - quad[1])))
    return int(round((top + bottom) / 2.0)), int(round((left + right) / 2.0))


def quad_area(quad: np.ndarray) -> float:
    x, y = quad[:, 0], quad[:, 1]
    return 0.5 * abs(float(np.dot(x, np.roll(y, -1)) - np.dot(y, np.roll(x, -1))))


def validate_quad(quad: np.ndarray, image_size: tuple[int, int], name: str) -> None:
    """A quad is usable only if it is a real convex quadrilateral inside the image."""
    w, h = image_size
    for i in range(4):
        for j in range(i + 1, 4):
            if float(np.hypot(*(quad[i] - quad[j]))) < QUAD_POINT_EPS:
                raise UsageError(
                    f"{name} corners {i + 1} and {j + 1} coincide (degenerate quad)"
                )
    for index, (x, y) in enumerate(quad, start=1):
        if x < 0.0 or y < 0.0 or x > w - 1.0 or y > h - 1.0:
            raise UsageError(
                f"{name} corner {index} ({x:g},{y:g}) is outside the "
                f"{w}x{h} image"
            )

    crosses = []
    for i in range(4):
        a, b, c = quad[i], quad[(i + 1) % 4], quad[(i + 2) % 4]
        crosses.append(
            float((b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]))
        )
    if any(abs(cross) < 1e-6 for cross in crosses):
        raise UsageError(f"{name} has three collinear corners (degenerate quad)")
    if not (all(cross > 0.0 for cross in crosses) or all(cross < 0.0 for cross in crosses)):
        raise UsageError(
            f"{name} is self-intersecting or concave; give the four TFT corners "
            f"clockwise from the top-left"
        )

    if quad_area(quad) < MIN_QUAD_SIDE * MIN_QUAD_SIDE:
        raise UsageError(f"{name} encloses no measurable area (degenerate quad)")

    tw, th = quad_target_size(quad)
    if tw < MIN_QUAD_SIDE or th < MIN_QUAD_SIDE:
        raise UsageError(
            f"{name} rectifies to {tw}x{th}, smaller than {MIN_QUAD_SIDE} px"
        )


def homography(src: np.ndarray, dst: np.ndarray, name: str) -> np.ndarray:
    """3x3 matrix mapping the four src points onto the four dst points."""
    rows: list[list[float]] = []
    rhs: list[float] = []
    for (x, y), (u, v) in zip(src, dst):
        rows.append([x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y])
        rhs.append(u)
        rows.append([0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y])
        rhs.append(v)
    a = np.array(rows, dtype=np.float64)
    b = np.array(rhs, dtype=np.float64)
    try:
        if np.linalg.cond(a) > 1e12:
            raise np.linalg.LinAlgError("ill-conditioned")
        h = np.linalg.solve(a, b)
    except np.linalg.LinAlgError:
        raise UsageError(f"{name} cannot be rectified (singular homography)") from None
    return np.array(
        [[h[0], h[1], h[2]], [h[3], h[4], h[5]], [h[6], h[7], 1.0]],
        dtype=np.float64,
    )


def bilinear_sample(rgb: np.ndarray, sx: np.ndarray, sy: np.ndarray) -> np.ndarray:
    """Sample rgb at continuous coordinates sx/sy (pixel centres at integer+0.5)."""
    height, width = rgb.shape[:2]
    ix = sx - 0.5
    iy = sy - 0.5
    x0 = np.floor(ix).astype(np.int64)
    y0 = np.floor(iy).astype(np.int64)
    fx = (ix - x0)[..., None]
    fy = (iy - y0)[..., None]
    x0c = np.clip(x0, 0, width - 1)
    x1c = np.clip(x0 + 1, 0, width - 1)
    y0c = np.clip(y0, 0, height - 1)
    y1c = np.clip(y0 + 1, 0, height - 1)
    top = rgb[y0c, x0c] * (1.0 - fx) + rgb[y0c, x1c] * fx
    bottom = rgb[y1c, x0c] * (1.0 - fx) + rgb[y1c, x1c] * fx
    return top * (1.0 - fy) + bottom * fy


def rectify_quad(
    rgb: np.ndarray, quad: np.ndarray, name: str
) -> tuple[np.ndarray, tuple[int, int]]:
    """Warp the quad region of rgb onto an axis-aligned rectangle."""
    tw, th = quad_target_size(quad)
    dst = np.array([[0.0, 0.0], [tw, 0.0], [tw, th], [0.0, th]], dtype=np.float64)
    matrix = homography(quad, dst, name)
    try:
        inverse = np.linalg.inv(matrix)
    except np.linalg.LinAlgError:
        raise UsageError(f"{name} cannot be rectified (singular homography)") from None

    xs = np.arange(tw, dtype=np.float64) + 0.5
    ys = np.arange(th, dtype=np.float64) + 0.5
    grid_x, grid_y = np.meshgrid(xs, ys)
    denominator = (
        inverse[2, 0] * grid_x + inverse[2, 1] * grid_y + inverse[2, 2]
    )
    if np.any(np.abs(denominator) < 1e-9):
        raise UsageError(f"{name} maps outside the image (degenerate homography)")
    sx = (inverse[0, 0] * grid_x + inverse[0, 1] * grid_y + inverse[0, 2]) / denominator
    sy = (inverse[1, 0] * grid_x + inverse[1, 1] * grid_y + inverse[1, 2]) / denominator
    warped = bilinear_sample(rgb, sx, sy)
    return np.clip(np.rint(warped), 0, 255).astype(np.uint8), (tw, th)


def load_rgb(path: Path, role: str) -> Image.Image:
    if not path.is_file():
        raise NotMeasured(f"{role} image not found: {path}")
    try:
        with Image.open(path) as img:
            img.load()
            return img.convert("RGB")
    except (UnidentifiedImageError, OSError, ValueError) as exc:
        raise NotMeasured(f"{role} is not a readable image ({path}): {exc}") from None


def crop(img: Image.Image, box: tuple[int, int, int, int], role: str) -> Image.Image:
    x1, y1, x2, y2 = box
    w, h = img.size
    if x1 < 0 or y1 < 0 or x2 > w or y2 > h:
        raise NotMeasured(
            f"{role} dial box {box} is outside the image (size {w}x{h})"
        )
    return img.crop((x1, y1, x2, y2))


def luma(rgb: np.ndarray) -> np.ndarray:
    return 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]


def _box_sum(values: np.ndarray, window: int) -> np.ndarray:
    """Sum over every window x window patch (valid region) via an integral image."""
    cs = np.pad(values.cumsum(axis=0).cumsum(axis=1), ((1, 0), (1, 0)))
    return (
        cs[window:, window:]
        - cs[:-window, window:]
        - cs[window:, :-window]
        + cs[:-window, :-window]
    )


def ssim_map(gray_a: np.ndarray, gray_b: np.ndarray) -> np.ndarray:
    """Uniform-window SSIM map over the valid region (border cropped)."""
    w = SSIM_WINDOW
    n = float(w * w)
    mu_a = _box_sum(gray_a, w) / n
    mu_b = _box_sum(gray_b, w) / n
    var_a = _box_sum(gray_a * gray_a, w) / n - mu_a * mu_a
    var_b = _box_sum(gray_b * gray_b, w) / n - mu_b * mu_b
    cov = _box_sum(gray_a * gray_b, w) / n - mu_a * mu_b
    var_a = np.maximum(var_a, 0.0)
    var_b = np.maximum(var_b, 0.0)
    numerator = (2.0 * mu_a * mu_b + SSIM_C1) * (2.0 * cov + SSIM_C2)
    denominator = (mu_a * mu_a + mu_b * mu_b + SSIM_C1) * (var_a + var_b + SSIM_C2)
    return numerator / np.maximum(denominator, EPS)


def srgb_to_lab(rgb: np.ndarray) -> np.ndarray:
    """sRGB in 0..255 -> CIE Lab (D65, 2 degree)."""
    c = rgb.astype(np.float64) / 255.0
    lin = np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)
    m = np.array(
        [
            [0.4124564, 0.3575761, 0.1804375],
            [0.2126729, 0.7151522, 0.0721750],
            [0.0193339, 0.1191920, 0.9503041],
        ]
    )
    xyz = lin @ m.T
    white = np.array([0.95047, 1.00000, 1.08883])
    t = xyz / white
    delta = 6.0 / 29.0
    f = np.where(t > delta**3, np.cbrt(t), t / (3.0 * delta * delta) + 4.0 / 29.0)
    return np.stack(
        (
            116.0 * f[..., 1] - 16.0,
            500.0 * (f[..., 0] - f[..., 1]),
            200.0 * (f[..., 1] - f[..., 2]),
        ),
        axis=-1,
    )


def delta_e76(lab_a: np.ndarray, lab_b: np.ndarray, mask: np.ndarray) -> np.ndarray:
    d = lab_a - lab_b
    return np.sqrt(np.sum(d * d, axis=-1))[mask]


def heatmap(diff_gray: np.ndarray) -> Image.Image:
    """Absolute difference -> gray (0) to red (255) gradient."""
    t = np.clip(diff_gray / 255.0, 0.0, 1.0)
    rgb = np.stack(
        (
            128.0 + 127.0 * t,
            128.0 * (1.0 - t),
            128.0 * (1.0 - t),
        ),
        axis=-1,
    )
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8), mode="RGB")


def write_outputs(
    out_dir: Path,
    result: dict,
    heat: Image.Image | None,
    md_line: str,
) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "result.json").write_text(
        json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    (out_dir / "result.md").write_text(md_line.rstrip() + "\n", encoding="utf-8")
    if heat is not None:
        heat.save(out_dir / "diff_heatmap.png")


def compare(args: argparse.Namespace) -> tuple[int, dict, Image.Image | None, str]:
    ref_path = Path(args.reference).expanduser()
    render_path = Path(args.render).expanduser()
    out_dir = Path(args.out).expanduser()

    ref_img = load_rgb(ref_path, "reference")
    render_img = load_rgb(render_path, "render")

    if bool(args.reference_dial_box) == bool(args.reference_quad):
        raise UsageError(
            "give exactly one of --reference-dial-box or --reference-quad"
        )
    ref_quad: np.ndarray | None
    ref_box: tuple[int, int, int, int] | None
    ref_warp_size: tuple[int, int] | None
    if args.reference_quad:
        ref_quad = parse_quad(args.reference_quad, "--reference-quad")
        validate_quad(ref_quad, ref_img.size, "--reference-quad")
        warped, ref_warp_size = rectify_quad(
            np.asarray(ref_img, dtype=np.float64), ref_quad, "--reference-quad"
        )
        ref_crop = Image.fromarray(warped, mode="RGB")
        ref_box = None
    else:
        ref_box = parse_box(args.reference_dial_box, "--reference-dial-box")
        ref_quad = None
        ref_warp_size = None
        ref_crop = crop(ref_img, ref_box, "reference")

    if (
        bool(args.render_dial_box)
        + bool(args.render_dial_ratio)
        + bool(args.render_quad)
        != 1
    ):
        raise UsageError(
            "give exactly one of --render-dial-box, --render-dial-ratio or "
            "--render-quad"
        )
    render_quad: np.ndarray | None
    render_warp_size: tuple[int, int] | None
    if args.render_quad:
        render_quad = parse_quad(args.render_quad, "--render-quad")
        validate_quad(render_quad, render_img.size, "--render-quad")
        warped, render_warp_size = rectify_quad(
            np.asarray(render_img, dtype=np.float64), render_quad, "--render-quad"
        )
        render_crop = Image.fromarray(warped, mode="RGB")
        render_box = None
        render_box_source = "quad"
        render_ratio = None
    elif args.render_dial_box:
        render_quad = None
        render_warp_size = None
        render_box = parse_box(args.render_dial_box, "--render-dial-box")
        render_box_source = "pixels"
        render_ratio = None
    else:
        render_quad = None
        render_warp_size = None
        rx1, ry1, rx2, ry2 = parse_ratio(args.render_dial_ratio)
        rw, rh = render_img.size
        render_box = (
            int(round(rx1 * rw)),
            int(round(ry1 * rh)),
            int(round(rx2 * rw)),
            int(round(ry2 * rh)),
        )
        if render_box[2] <= render_box[0] or render_box[3] <= render_box[1]:
            raise NotMeasured(
                f"--render-dial-ratio resolves to an empty box {render_box} "
                f"on a {rw}x{rh} render"
            )
        render_box_source = "ratio"
        render_ratio = [rx1, ry1, rx2, ry2]

    if render_box is not None:
        render_crop = crop(render_img, render_box, "render")

    size = ref_crop.size
    aspect_trim = None
    if args.aspect_fit == "crop":
        # Trim the wider crop to the reference aspect before scaling, so a
        # capture at a different aspect is not stretched. The trim is centred
        # and recorded, never silent.
        target_aspect = size[0] / size[1]
        rw, rh = render_crop.size
        if rw / rh > target_aspect:
            new_w = int(round(rh * target_aspect))
            left = (rw - new_w) // 2
            render_crop = render_crop.crop((left, 0, left + new_w, rh))
            aspect_trim = {"axis": "width", "from": rw, "to": new_w, "offset": left}
        elif rw / rh < target_aspect:
            new_h = int(round(rw / target_aspect))
            top = (rh - new_h) // 2
            render_crop = render_crop.crop((0, top, rw, top + new_h))
            aspect_trim = {"axis": "height", "from": rh, "to": new_h, "offset": top}
    render_crop = render_crop.resize(size, Image.Resampling.LANCZOS)

    ref_rgb = np.asarray(ref_crop, dtype=np.float64)
    render_rgb = np.asarray(render_crop, dtype=np.float64)

    # A crop that is a single flat colour is a letterbox or a wrong box, not a dial.
    for role, arr in (("reference", ref_rgb), ("render", render_rgb)):
        if float(np.asarray(arr).std()) < 1.0:
            raise NotMeasured(
                f"{role} dial crop is uniform (no dial content in the box; "
                f"letterbox?)"
            )

    h, w = ref_rgb.shape[:2]
    if h < SSIM_WINDOW or w < SSIM_WINDOW:
        raise NotMeasured(
            f"dial crop {w}x{h} is smaller than the {SSIM_WINDOW}x{SSIM_WINDOW} "
            f"SSIM window"
        )

    gray_a = luma(ref_rgb)
    gray_b = luma(render_rgb)
    smap = ssim_map(gray_a, gray_b)
    ssim = float(np.mean(smap))

    blank_a = (gray_a < BLANK_DARK) | (gray_a > BLANK_LIGHT)
    blank_b = (gray_b < BLANK_DARK) | (gray_b > BLANK_LIGHT)
    mask = ~(blank_a & blank_b)
    coverage = float(mask.mean())
    if coverage < MIN_MASK_COVERAGE:
        raise NotMeasured(
            f"only {coverage * 100.0:.1f}% of the crop is comparable "
            f"(both images blank elsewhere; letterbox mask swallowed the dial)"
        )

    d_vals = delta_e76(srgb_to_lab(ref_rgb), srgb_to_lab(render_rgb), mask)
    if d_vals.size == 0:
        raise NotMeasured("no comparable pixels survived the letterbox mask")

    deltae_mean = float(np.mean(d_vals))
    deltae_p95 = float(np.percentile(d_vals, 95))

    diff_gray = np.abs(ref_rgb - render_rgb).mean(axis=2)
    heat = heatmap(diff_gray)

    ssim_min = float(args.ssim_min)
    deltae_max = float(args.deltae_max)
    passed = ssim >= ssim_min and deltae_mean <= deltae_max
    verdict = "PASS" if passed else "FAIL"

    result = {
        "verdict": verdict,
        "ssim": round(ssim, 6),
        "ssim_min": ssim_min,
        "deltae_mean": round(deltae_mean, 4),
        "deltae_p95": round(deltae_p95, 4),
        "deltae_max": deltae_max,
        "box": {
            "reference_px": list(ref_box) if ref_box is not None else None,
            "render_px": list(render_box) if render_box is not None else None,
            "render_box_source": render_box_source,
            "render_ratio": render_ratio,
        },
        "quad": {
            "corner_order": "clockwise from top-left",
            "reference_px": (
                [float(v) for v in ref_quad.reshape(-1)] if ref_quad is not None else None
            ),
            "render_px": (
                [float(v) for v in render_quad.reshape(-1)]
                if render_quad is not None
                else None
            ),
            "warped_size": {
                "reference": list(ref_warp_size) if ref_warp_size else None,
                "render": list(render_warp_size) if render_warp_size else None,
            },
        },
        "aspect_fit": args.aspect_fit,
        "aspect_trim": aspect_trim,
        "size": [w, h],
        "mask_coverage": round(coverage, 4),
        "mask_rule": "compare unless luma<12 or >243 in both images (letterbox)",
        "ssim_window": SSIM_WINDOW,
        "ssim_constants": {"C1": SSIM_C1, "C2": SSIM_C2, "L": SSIM_L},
        "inputs": {
            "reference": str(ref_path),
            "reference_size": list(ref_img.size),
            "render": str(render_path),
            "render_size": list(render_img.size),
        },
        "note": (
            "SSIM and dE are similarity measurements against one alignment, "
            "not proof of pixel identity."
        ),
        "measured_at": datetime.now(timezone.utc).strftime(RFC3339),
    }

    if ref_quad is not None:
        ref_desc = "ref quad " + ",".join(f"{v:g}" for v in ref_quad.reshape(-1))
        ref_desc += f" -> {ref_warp_size[0]}x{ref_warp_size[1]}"
    else:
        ref_desc = (
            f"box {ref_box[0]},{ref_box[1]},{ref_box[2]},{ref_box[3]}"
        )
    if render_quad is not None:
        render_desc = "render quad " + ",".join(
            f"{v:g}" for v in render_quad.reshape(-1)
        )
        render_desc += f" -> {render_warp_size[0]}x{render_warp_size[1]}"
    elif render_box is not None:
        render_desc = (
            f"render box {render_box[0]},{render_box[1]},"
            f"{render_box[2]},{render_box[3]}"
        )
    else:
        render_desc = "render box unresolved"

    md_line = (
        f"| {verdict} | SSIM {ssim:.4f} (min {ssim_min:.2f}) | "
        f"dE76 mean {deltae_mean:.2f} / p95 {deltae_p95:.2f} "
        f"(max {deltae_max:.2f}) | {ref_desc} | {render_desc} | "
        f"size {w}x{h} | mask {coverage * 100.0:.1f}% |"
    )

    write_outputs(out_dir, result, heat, md_line)
    return (EXIT_PASS if passed else EXIT_FAIL), result, heat, md_line


def main(argv: list[str] | None = None) -> int:
    parser = _Parser(
        description="SSIM + CIE76 comparison of an OEM gauge image and a render.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "exit codes: 0 PASS, 2 FAIL, 3 NOT MEASURED, 4 usage error\n"
            "PASS requires ssim >= --ssim-min AND mean dE76 <= --deltae-max."
        ),
    )
    parser.add_argument("--reference", required=True)
    parser.add_argument("--render", required=True)
    parser.add_argument("--reference-dial-box")
    parser.add_argument("--reference-quad")
    parser.add_argument("--render-dial-box")
    parser.add_argument("--render-dial-ratio")
    parser.add_argument("--render-quad")
    parser.add_argument(
        "--aspect-fit",
        choices=("stretch", "crop"),
        default="stretch",
        help=(
            "stretch: scale the render crop straight to the reference size "
            "(default, old numbers reproduce). crop: centre-trim the wider "
            "crop to the reference aspect first, recorded in result.json."
        ),
    )
    parser.add_argument("--out", required=True)
    parser.add_argument("--ssim-min", type=float, default=0.90)
    parser.add_argument("--deltae-max", type=float, default=12.0)

    try:
        args = parser.parse_args(argv)
        if not 0.0 <= args.ssim_min <= 1.0:
            raise UsageError("--ssim-min must be within 0..1")
        if args.deltae_max < 0.0:
            raise UsageError("--deltae-max must be >= 0")
        code, result, _, _ = compare(args)
        print(
            f"{result['verdict']} ssim={result['ssim']:.4f} "
            f"deltae_mean={result['deltae_mean']:.3f} "
            f"deltae_p95={result['deltae_p95']:.3f} "
            f"size={result['size'][0]}x{result['size'][1]}"
        )
        return code
    except UsageError as exc:
        print(f"usage error: {exc}", file=sys.stderr)
        return EXIT_USAGE
    except NotMeasured as exc:
        out_dir = getattr(args, "out", None) if "args" in locals() else None
        result = {
            "verdict": "NOT MEASURED",
            "reason": exc.reason,
            "measured_at": datetime.now(timezone.utc).strftime(RFC3339),
            "note": "No number was produced; this is not a pass.",
        }
        md_line = f"| NOT MEASURED | {exc.reason} |"
        if out_dir:
            try:
                write_outputs(Path(out_dir).expanduser(), result, None, md_line)
            except OSError as io_exc:
                print(f"could not write {out_dir}: {io_exc}", file=sys.stderr)
        print(f"NOT MEASURED: {exc.reason}", file=sys.stderr)
        return EXIT_NOT_MEASURED
    except OSError as exc:
        print(f"io error: {exc}", file=sys.stderr)
        return EXIT_USAGE
    except Exception:  # noqa: BLE001 - a crash must never look like a verdict
        traceback.print_exc()
        print("NOT MEASURED: unexpected error (see traceback)", file=sys.stderr)
        return EXIT_NOT_MEASURED


if __name__ == "__main__":
    sys.exit(main())
