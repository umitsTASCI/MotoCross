#!/usr/bin/env python3
"""Self-test for tools/fidelity/image_compare.py.

No external data: every image is generated into a temporary directory, so the
test proves the comparison math and the exit-code contract on its own.

Run:
    python tools/fidelity/test_image_compare.py -v

Checks:
  * identical image -> SSIM ~= 1.0, dE ~= 0, verdict PASS, exit 0
  * 2 px misalignment -> SSIM < 1.0 and below threshold, verdict FAIL, exit 2
  * different size + black letterbox -> correct crop, never NOT MEASURED,
    and the same/brightness-changed pair stays at exit 0/2 respectively
  * missing file -> NOT MEASURED, exit 3
  * missing required argument -> usage error, exit 4
  * same image + same quad -> rectified SSIM ~= 1.0, PASS, exit 0
  * perspective-distorted pair -> quad rectification recovers SSIM, the
    unrectified pairing scores clearly lower, degenerate quad -> exit 4
"""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

TOOL = Path(__file__).resolve().parent / "image_compare.py"


def block_gauge(width: int, height: int) -> Image.Image:
    """Flat colour blocks: geometry survives resampling without texture blur."""
    img = np.zeros((height, width, 3), dtype=np.uint8)
    img[:, :] = (10, 18, 36)
    img[40:150, 30:300] = (200, 95, 25)
    img[40:150, 330:600] = (225, 225, 230)
    img[190:300, 60:280] = (20, 200, 120)
    img[190:300, 320:610] = (230, 205, 40)
    img[340:450, 20:620] = (40, 90, 200)
    img[350:440, 250:295] = (250, 250, 250)
    return Image.fromarray(img, mode="RGB")


def perspective_coeffs(src_quad: np.ndarray, dst_quad: np.ndarray) -> tuple[float, ...]:
    """Coefficients for PIL's PERSPECTIVE transform (maps dst -> src)."""
    rows: list[list[float]] = []
    rhs: list[float] = []
    for (x, y), (u, v) in zip(src_quad, dst_quad):
        rows.append([x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y])
        rhs.append(u)
        rows.append([0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y])
        rhs.append(v)
    h = np.linalg.solve(np.array(rows), np.array(rhs))
    return tuple(float(v) for v in h)


def gauge_like(width: int, height: int, seed: int = 7) -> Image.Image:
    """A deterministic, detailed stand-in for a dial: rings, ticks, digits."""
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:height, 0:width]
    cx, cy = width / 2.0, height / 2.0
    radius = np.hypot(xx - cx, yy - cy) / min(width, height)

    img = np.zeros((height, width, 3), dtype=np.float64)
    img[..., 2] = 24.0  # dark blue background
    img[..., 0] = 12.0

    ring = (radius > 0.44) & (radius < 0.47)
    img[ring] = (230.0, 120.0, 20.0)  # orange ring

    inner = (radius > 0.30) & (radius < 0.315)
    img[inner] = (200.0, 200.0, 200.0)

    # Radial ticks: fine detail, so a 2 px shift destroys correlation.
    angle = np.arctan2(yy - cy, xx - cx)
    tick = (radius > 0.36) & (radius < 0.43) & (np.sin(angle * 60.0) > 0.55)
    img[tick] = (255.0, 255.0, 255.0)

    # A "needle" and a texture patch so the image is not near-uniform.
    needle = (np.abs((xx - cx) * 0.35 - (yy - cy)) < 2.5) & (radius < 0.40) & (radius > 0.05)
    img[needle] = (240.0, 30.0, 30.0)
    patch = (slice(height // 8, height // 8 + height // 6), slice(width // 8, width // 8 + width // 5))
    img[patch] = rng.integers(30, 210, size=img[patch].shape).astype(np.float64)

    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), mode="RGB")


def run_tool(args: list[str]) -> subprocess.CompletedProcess:
    return subprocess.run(
        [sys.executable, str(TOOL), *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=120,
    )


class ImageCompareSelfTest(unittest.TestCase):
    def setUp(self) -> None:
        self._tmp = tempfile.TemporaryDirectory(prefix="fidelity-selftest-")
        self.root = Path(self._tmp.name)

    def tearDown(self) -> None:
        self._tmp.cleanup()

    def write(self, name: str, image: Image.Image) -> Path:
        path = self.root / name
        image.save(path)
        return path

    def read_result(self, out_dir: Path) -> dict:
        return json.loads((out_dir / "result.json").read_text(encoding="utf-8"))

    def test_identical_image_passes_with_ssim_one(self) -> None:
        ref = self.write("ref.png", gauge_like(640, 480))
        out = self.root / "out-identical"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(ref),
                "--reference-dial-box", "40,30,600,450",
                "--render-dial-ratio", f"{40 / 640},{30 / 480},{600 / 640},{450 / 480}",
                "--out", str(out),
            ]
        )
        self.assertEqual(proc.returncode, 0, proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "PASS")
        self.assertGreater(result["ssim"], 0.9999)
        self.assertLess(result["deltae_mean"], 0.01)
        self.assertEqual(result["size"], [560, 420])
        self.assertTrue((out / "diff_heatmap.png").is_file())
        self.assertTrue((out / "result.md").is_file())

    def test_two_pixel_shift_fails(self) -> None:
        base = gauge_like(640, 480)
        arr = np.asarray(base)
        shifted = np.zeros_like(arr)
        shifted[:, 2:, :] = arr[:, :-2, :]  # 2 px to the right, no wrap
        shifted[:, :2, :] = 0
        ref = self.write("ref.png", base)
        render = self.write("render-shifted.png", Image.fromarray(shifted, mode="RGB"))
        out = self.root / "out-shifted"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(render),
                "--reference-dial-box", "40,30,600,450",
                "--render-dial-box", "40,30,600,450",
                "--out", str(out),
            ]
        )
        self.assertEqual(proc.returncode, 2, proc.stdout + proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "FAIL")
        self.assertLess(result["ssim"], 1.0)
        self.assertLess(result["ssim"], 0.90, "a 2 px shift must fall under the default gate")

    def test_different_size_and_letterbox_is_measured_correctly(self) -> None:
        base = gauge_like(900, 600)
        upscaled = base.resize((1350, 900), Image.Resampling.LANCZOS)

        canvas = Image.new("RGB", (1500, 1000), (0, 0, 0))
        canvas.paste(upscaled, (75, 50))  # 75 px left, 50 px top black letterbox

        ref = self.write("ref.png", base)
        render = self.write("render-letterboxed.png", canvas)
        out = self.root / "out-letterbox"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(render),
                "--reference-dial-box", "0,0,900,600",
                "--render-dial-ratio", "0.05,0.05,0.95,0.95",
                "--out", str(out),
            ]
        )
        self.assertNotEqual(proc.returncode, 3, proc.stderr)
        self.assertEqual(proc.returncode, 0, proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "PASS")
        self.assertEqual(result["size"], [900, 600])
        self.assertEqual(result["box"]["render_px"], [75, 50, 1425, 950])
        self.assertGreaterEqual(result["mask_coverage"], 0.05)

    def test_letterboxed_pair_with_changed_content_fails_not_not_measured(self) -> None:
        base = gauge_like(900, 600)
        changed = np.asarray(base).astype(np.float64)
        changed[..., 0] = np.clip(changed[..., 0] + 70.0, 0, 255)  # strong red lift
        canvas = Image.new("RGB", (1500, 1000), (255, 255, 255))  # white letterbox
        canvas.paste(
            Image.fromarray(changed.astype(np.uint8), mode="RGB").resize(
                (1350, 900), Image.Resampling.LANCZOS
            ),
            (75, 50),
        )
        ref = self.write("ref.png", base)
        render = self.write("render-changed.png", canvas)
        out = self.root / "out-changed"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(render),
                "--reference-dial-box", "0,0,900,600",
                "--render-dial-ratio", "0.05,0.05,0.95,0.95",
                "--out", str(out),
            ]
        )
        self.assertEqual(proc.returncode, 2, proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "FAIL")
        self.assertGreater(result["deltae_mean"], 12.0)

    def test_aspect_fit_crop_removes_side_margins(self) -> None:
        ref = self.write("ref.png", gauge_like(640, 480))
        canvas = Image.new("RGB", (800, 480), (0, 0, 0))
        canvas.paste(gauge_like(640, 480), (80, 0))
        render = self.write("render.png", canvas)

        base = [
            "--reference", str(ref),
            "--reference-dial-box", "0,0,640,480",
            "--render", str(render),
            "--render-dial-box", "0,0,800,480",
        ]
        stretched = self.root / "out-fit-stretch"
        cropped = self.root / "out-fit-crop"
        proc_s = run_tool([*base, "--out", str(stretched)])
        proc_c = run_tool([*base, "--aspect-fit", "crop", "--out", str(cropped)])
        self.assertEqual(proc_s.returncode, 2, proc_s.stdout + proc_s.stderr)
        self.assertEqual(proc_c.returncode, 0, proc_c.stdout + proc_c.stderr)

        stretch_res = self.read_result(stretched)
        crop_res = self.read_result(cropped)
        self.assertEqual(stretch_res["aspect_fit"], "stretch")
        self.assertIsNone(stretch_res["aspect_trim"])
        self.assertEqual(crop_res["aspect_fit"], "crop")
        self.assertEqual(
            crop_res["aspect_trim"],
            {"axis": "width", "from": 800, "to": 640, "offset": 80},
        )
        self.assertAlmostEqual(crop_res["ssim"], 1.0, places=6)
        self.assertLess(stretch_res["ssim"], crop_res["ssim"] - 0.05)

    def test_missing_image_is_not_measured(self) -> None:
        ref = self.write("ref.png", gauge_like(320, 240))
        out = self.root / "out-missing"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(self.root / "does-not-exist.png"),
                "--reference-dial-box", "0,0,320,240",
                "--render-dial-ratio", "0,0,1,1",
                "--out", str(out),
            ]
        )
        self.assertEqual(proc.returncode, 3, proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "NOT MEASURED")
        self.assertIn("not found", result["reason"])

    def test_missing_argument_is_usage_error(self) -> None:
        ref = self.write("ref.png", gauge_like(120, 90))
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(ref),
                "--reference-dial-box", "0,0,120,90",
                "--render-dial-ratio", "0,0,1,1",
            ]
        )
        self.assertEqual(proc.returncode, 4, proc.stdout + proc.stderr)

    def test_same_image_and_same_quad_pass_with_ssim_one(self) -> None:
        ref = self.write("ref.png", gauge_like(640, 480))
        quad = "60,50,580,42,600,430,40,438"
        out = self.root / "out-quad-identity"
        proc = run_tool(
            [
                "--reference", str(ref),
                "--render", str(ref),
                "--reference-quad", quad,
                "--render-quad", quad,
                "--out", str(out),
            ]
        )
        self.assertEqual(proc.returncode, 0, proc.stdout + proc.stderr)
        result = self.read_result(out)
        self.assertEqual(result["verdict"], "PASS")
        self.assertGreater(result["ssim"], 0.9999)
        self.assertLess(result["deltae_mean"], 0.01)
        self.assertIsNone(result["box"]["reference_px"])
        self.assertEqual(
            result["quad"]["reference_px"],
            [60.0, 50.0, 580.0, 42.0, 600.0, 430.0, 40.0, 438.0],
        )
        self.assertEqual(result["quad"]["render_px"], result["quad"]["reference_px"])
        self.assertEqual(result["quad"]["warped_size"]["reference"],
                         result["quad"]["warped_size"]["render"])

        q = np.array([60, 50, 580, 42, 600, 430, 40, 438], dtype=np.float64).reshape(4, 2)
        expected_w = round((np.hypot(*(q[1] - q[0])) + np.hypot(*(q[2] - q[3]))) / 2.0)
        expected_h = round((np.hypot(*(q[3] - q[0])) + np.hypot(*(q[2] - q[1]))) / 2.0)
        self.assertEqual(result["quad"]["warped_size"]["reference"],
                         [expected_w, expected_h])
        self.assertEqual(result["size"], [expected_w, expected_h])

    def test_perspective_quad_recovers_similarity(self) -> None:
        # A second resampling (Pillow bicubic out, bilinear back, Lanczos to the
        # reference size) costs a few percent of SSIM; the geometry is what the
        # quad has to recover, so the rectified pair must sit near 1.0 while the
        # unrectified pair stays clearly below the gate.
        width, height = 640, 480
        base = block_gauge(width, height)
        ref = self.write("ref-persp.png", base)
        angle = np.deg2rad(6.0)
        rotate = np.array(
            [[np.cos(angle), -np.sin(angle)], [np.sin(angle), np.cos(angle)]]
        )
        corners = np.array(
            [[0.0, 0.0], [width, 0.0], [width, height], [0.0, height]]
        )
        quad = corners @ rotate.T + np.array([60.0, 25.0])
        quad[1, 1] -= 5.0  # slight trapezoid, not only a rotation
        quad[3, 1] += 5.0
        canvas = (780, 620)
        coeffs = perspective_coeffs(quad, corners)
        distorted = base.transform(
            canvas, Image.Transform.PERSPECTIVE, coeffs, Image.Resampling.BICUBIC
        )
        render = self.write("render-persp.png", distorted)
        quad_text = ",".join(f"{v:.2f}" for v in quad.reshape(-1))

        rect_out = self.root / "out-persp-rectified"
        rect_proc = run_tool(
            [
                "--reference", str(ref),
                "--reference-quad", "0,0,639,0,639,479,0,479",
                "--render", str(render),
                "--render-quad", quad_text,
                "--out", str(rect_out),
            ]
        )
        self.assertEqual(rect_proc.returncode, 0, rect_proc.stdout + rect_proc.stderr)
        rectified = self.read_result(rect_out)
        self.assertEqual(rectified["verdict"], "PASS")
        self.assertGreater(rectified["ssim"], 0.96)
        self.assertEqual(rectified["quad"]["render_px"],
                         [round(float(v), 2) for v in quad.reshape(-1)])

        flat_out = self.root / "out-persp-flat"
        flat_proc = run_tool(
            [
                "--reference", str(ref),
                "--reference-dial-box", f"0,0,{width},{height}",
                "--render", str(render),
                "--render-dial-box",
                f"{int(np.floor(quad[:, 0].min()))},{int(np.floor(quad[:, 1].min()))},"
                f"{int(np.ceil(quad[:, 0].max()))},{int(np.ceil(quad[:, 1].max()))}",
                "--out", str(flat_out),
            ]
        )
        self.assertEqual(flat_proc.returncode, 2, flat_proc.stdout + flat_proc.stderr)
        flat = self.read_result(flat_out)
        self.assertEqual(flat["verdict"], "FAIL")
        self.assertLess(flat["ssim"], 0.60)
        self.assertGreater(rectified["ssim"] - flat["ssim"], 0.30)

        degenerate = [
            "100,100,100,100,300,300,300,300",  # coincident corners
            "0,0,100,0,200,0,300,0",            # collinear
            "0,0,899,0,899,699,0,700",          # corner outside the 900x700 image
        ]
        for bad in degenerate:
            with self.subTest(quad=bad):
                proc = run_tool(
                    [
                        "--reference", str(ref),
                        "--reference-quad", bad,
                        "--render", str(ref),
                        "--render-dial-box", "0,0,900,700",
                        "--out", str(self.root / "out-quad-bad"),
                    ]
                )
                self.assertEqual(proc.returncode, 4, proc.stdout + proc.stderr)


if __name__ == "__main__":
    unittest.main(verbosity=2)
