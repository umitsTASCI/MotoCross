"""Per-region SSIM shares for the T05 RACE bar comparison.

    python docs/evidence/t05/regions.py <reference.png> <render.png>

Every cell is SSIM (8x8 window) averaged inside the named rectangle, plus the
share of the whole-frame loss that the region owns. Regions overlap slightly by
design: the header owns the giant speed zero, and the background regions are the
areas no component covers.
"""

import sys

import numpy as np
from PIL import Image
from scipy.signal import convolve2d

C1 = (0.01 * 255) ** 2
C2 = (0.03 * 255) ** 2
WINDOW = 8

REGIONS = {
    "header": (0, 0, 2236, 215),
    "divider": (0, 215, 2236, 250),
    "giant speed": (450, 10, 700, 215),
    "trip + clock header": (1180, 0, 2000, 215),
    "gear panel": (1980, 0, 2236, 215),
    "DTC column": (140, 260, 600, 720),
    "power band": (490, 440, 1740, 790),
    "number row": (600, 350, 2150, 450),
    "red fan": (1680, 440, 2236, 800),
    "lap chips": (170, 820, 1560, 980),
    "lean arc": (1690, 730, 2160, 830),
    "clock": (1900, 1020, 2236, 1170),
    "background left": (0, 240, 480, 820),
    "background middle": (480, 240, 1680, 440),
    "background bottom": (0, 980, 2236, 1170),
}


def luma(path):
    rgb = np.asarray(Image.open(path).convert("RGB"), dtype=np.float64)
    return 0.299 * rgb[:, :, 0] + 0.587 * rgb[:, :, 1] + 0.114 * rgb[:, :, 2]


def box(values):
    kernel = np.ones((WINDOW, WINDOW)) / (WINDOW * WINDOW)
    return convolve2d(values, kernel, mode="valid")


def main():
    reference, render = sys.argv[1], sys.argv[2]
    x = luma(reference)
    y = luma(render)
    height, width = x.shape
    mx, my = box(x), box(y)
    sxx = box(x * x) - mx * mx
    syy = box(y * y) - my * my
    sxy = box(x * y) - mx * my
    ssim = ((2 * mx * my + C1) * (2 * sxy + C2)) / (
        (mx * mx + my * my + C1) * (sxx + syy + C2)
    )
    print(f"frame ssim {ssim.mean():.6f}")
    print()
    print(f"{'region':<22} {'ssim':>8} {'area share':>11} {'loss share':>11}")
    total = 0.0
    rows = []
    for name, (x0, y0, x1, y1) in REGIONS.items():
        a, b = max(0, x0 - WINDOW // 2), max(0, y0 - WINDOW // 2)
        c = min(ssim.shape[1], x1 - WINDOW // 2)
        d = min(ssim.shape[0], y1 - WINDOW // 2)
        mean = float(ssim[b:d, a:c].mean())
        area = (x1 - x0) * (y1 - y0) / (width * height)
        loss = (1.0 - mean) * area
        total += loss
        rows.append((name, mean, area, loss))
    for name, mean, area, loss in sorted(rows, key=lambda r: -r[3]):
        print(f"{name:<22} {mean:>8.4f} {area * 100:>10.1f}% {loss:>11.4f}")
    print()
    print(f"summed loss over the regions above: {total:.4f}")


if __name__ == "__main__":
    main()
