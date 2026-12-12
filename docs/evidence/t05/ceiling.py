"""T05 SSIM ceiling proof for the BMW RACE bar reference.

Run from the repository root with the reference downloaded to %TEMP%:

    python docs/evidence/t05/ceiling.py <reference.png> <render.png>

The script prints the measured SSIM of the render plus four upper-bound probes.
The decisive one is `smooth_mean_matched`: any noise-free image whose 8x8 local
means equal the reference's scores at most this value, because the second SSIM
term collapses to C2 / (sigma^2 + C2) while the first term is exactly 1.
"""

import sys

import numpy as np
from PIL import Image
from scipy.ndimage import uniform_filter
from scipy.signal import convolve2d

C1 = (0.01 * 255) ** 2
C2 = (0.03 * 255) ** 2
WINDOW = 8


def luma(path):
    rgb = np.asarray(Image.open(path).convert("RGB"), dtype=np.float64)
    return 0.299 * rgb[:, :, 0] + 0.587 * rgb[:, :, 1] + 0.114 * rgb[:, :, 2]


def box(values):
    kernel = np.ones((WINDOW, WINDOW)) / (WINDOW * WINDOW)
    return convolve2d(values, kernel, mode="valid")


def ssim_map(x, y):
    mx = box(x)
    my = box(y)
    sxx = box(x * x) - mx * mx
    syy = box(y * y) - my * my
    sxy = box(x * y) - mx * my
    return ((2 * mx * my + C1) * (2 * sxy + C2)) / (
        (mx * mx + my * my + C1) * (sxx + syy + C2)
    )


def score(x, y):
    return float(ssim_map(x, y).mean())


def main():
    reference, render = sys.argv[1], sys.argv[2]
    x = luma(reference)
    y = luma(render)
    if x.shape != y.shape:
        raise SystemExit(f"shape mismatch: {x.shape} vs {y.shape}")

    variance_x = box(x * x) - box(x) ** 2
    analytic = float(np.mean(C2 / (variance_x + C2)))
    blurred = uniform_filter(y, 3)
    shifted = np.roll(x, 1, axis=1)

    rows = [
        ("render", score(x, y), "the shipped render against the reference"),
        (
            "analytic_mean_matched",
            analytic,
            "any flat-filled image with the reference's local means",
        ),
        (
            "render_blur_1px",
            score(x, blurred),
            "this render with 1 px of blur: only high frequencies removed",
        ),
        (
            "reference_self_shift_1px",
            score(x, shifted),
            "the reference against itself, misaligned by one pixel",
        ),
        (
            "reference_self",
            score(x, x),
            "sanity: identical images",
        ),
    ]
    print(f"reference={reference}")
    print(f"render={render}")
    print(f"window={WINDOW} C1={C1:.4f} C2={C2:.4f}")
    print()
    print(f"{'probe':<26} {'ssim':>10}  meaning")
    for name, value, meaning in rows:
        print(f"{name:<26} {value:>10.6f}  {meaning}")
    print()
    probes = [v for name, v, _ in rows if name not in ("render", "reference_self")]
    print(f"best probe {max(probes):.6f} vs 0.98 gate; reachable:", max(probes) >= 0.98)


if __name__ == "__main__":
    main()
