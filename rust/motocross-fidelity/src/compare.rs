//! Comparison orchestration and the result/report contract.

use std::path::{Path, PathBuf};

use serde_json::{json, Value};

use crate::imageops::{AspectTrim, Rgb};
use crate::load::load_rgb;
use crate::metrics::{self, MetricsError, SSIM_C1, SSIM_C2, SSIM_L, SSIM_WINDOW};

pub const EXIT_PASS: u8 = 0;
pub const EXIT_FAIL: u8 = 2;
pub const EXIT_NOT_MEASURED: u8 = 3;
pub const EXIT_USAGE: u8 = 4;

const MIN_QUAD_SIDE: f64 = 8.0;
const QUAD_POINT_EPS: f64 = 1.5;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Box4 {
    pub x1: i64,
    pub y1: i64,
    pub x2: i64,
    pub y2: i64,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Quad {
    pub points: [[f64; 2]; 4],
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum ReferenceRegion {
    Box(Box4),
    Quad(Quad),
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum RenderRegion {
    Box(Box4),
    Ratio([f64; 4]),
    Quad(Quad),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AspectFit {
    Stretch,
    Crop,
}

impl AspectFit {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Stretch => "stretch",
            Self::Crop => "crop",
        }
    }
}

#[derive(Debug, Clone)]
pub struct Options {
    pub reference: PathBuf,
    pub render: PathBuf,
    pub out_dir: PathBuf,
    pub reference_region: ReferenceRegion,
    pub render_region: RenderRegion,
    pub aspect_fit: AspectFit,
    pub ssim_min: f64,
    pub deltae_max: f64,
}

#[derive(Debug)]
pub enum CompareError {
    Usage(String),
    NotMeasured(String),
}

impl CompareError {
    pub fn usage(message: impl Into<String>) -> Self {
        Self::Usage(message.into())
    }

    pub fn not_measured(message: impl Into<String>) -> Self {
        Self::NotMeasured(message.into())
    }

    pub fn exit_code(&self) -> u8 {
        match self {
            Self::Usage(_) => EXIT_USAGE,
            Self::NotMeasured(_) => EXIT_NOT_MEASURED,
        }
    }

    pub fn message(&self) -> &str {
        match self {
            Self::Usage(message) | Self::NotMeasured(message) => message,
        }
    }
}

#[derive(Debug)]
pub struct Report {
    pub exit_code: u8,
    pub result: Value,
    pub md_line: String,
}

struct ResolvedCrop {
    crop: Rgb,
    box4: Option<Box4>,
    ratio: Option<[f64; 4]>,
    quad: Option<Quad>,
    warp: Option<(u32, u32)>,
}

/// Run one comparison and write `result.json`, `result.md` and the heatmap.
pub fn compare(options: &Options) -> Result<Report, CompareError> {
    let reference_image = load_rgb(&options.reference, "reference")
        .map_err(|error| CompareError::NotMeasured(error.0))?;
    let render_image =
        load_rgb(&options.render, "render").map_err(|error| CompareError::NotMeasured(error.0))?;

    let reference = resolve_reference(&reference_image, options.reference_region)?;
    let render = resolve_render(&render_image, options.render_region)?;

    let size = (reference.crop.width, reference.crop.height);
    let (render_crop, aspect_trim) = match options.aspect_fit {
        AspectFit::Stretch => (render.crop, AspectTrim::None),
        AspectFit::Crop => {
            let target_aspect = size.0 as f64 / size.1 as f64;
            render.crop.centre_trim_to_aspect(target_aspect)
        }
    };
    let render_crop = render_crop.resize_lanczos(size.0, size.1);

    let metrics =
        metrics::compute(&reference.crop, &render_crop).map_err(metrics_error_to_compare)?;
    let passed = metrics.ssim >= options.ssim_min && metrics.deltae_mean <= options.deltae_max;
    let verdict = if passed { "PASS" } else { "FAIL" };

    let width = size.0;
    let height = size.1;
    let result = json!({
        "verdict": verdict,
        "ssim": round_to(metrics.ssim, 6),
        "ssim_min": options.ssim_min,
        "deltae_mean": round_to(metrics.deltae_mean, 4),
        "deltae_p95": round_to(metrics.deltae_p95, 4),
        "deltae_max": options.deltae_max,
        "box": {
            "reference_px": reference.box4.map(|b| vec![b.x1, b.y1, b.x2, b.y2]),
            "render_px": render.box4.map(|b| vec![b.x1, b.y1, b.x2, b.y2]),
            "render_box_source": if render.quad.is_some() {
                "quad"
            } else if render.ratio.is_some() {
                "ratio"
            } else {
                "pixels"
            },
            "render_ratio": render.ratio.map(|r| r.to_vec()),
        },
        "quad": {
            "corner_order": "clockwise from top-left",
            "reference_px": reference.quad.map(|q| q.points.iter().flatten().copied().collect::<Vec<_>>()),
            "render_px": render.quad.map(|q| q.points.iter().flatten().copied().collect::<Vec<_>>()),
            "warped_size": {
                "reference": reference.warp.map(|(w, h)| vec![w, h]),
                "render": render.warp.map(|(w, h)| vec![w, h]),
            },
        },
        "aspect_fit": options.aspect_fit.as_str(),
        "aspect_trim": aspect_trim_json(aspect_trim),
        "size": [width, height],
        "mask_coverage": round_to(metrics.mask_coverage, 4),
        "mask_rule": "compare unless luma<12 or >243 in both images (letterbox)",
        "ssim_window": SSIM_WINDOW,
        "ssim_constants": {"C1": SSIM_C1, "C2": SSIM_C2, "L": SSIM_L},
        "inputs": {
            "reference": options.reference.display().to_string(),
            "reference_size": [reference_image.width, reference_image.height],
            "render": options.render.display().to_string(),
            "render_size": [render_image.width, render_image.height],
        },
        "note": "SSIM and dE are similarity measurements against one alignment, not proof of pixel identity.",
        "measured_at": metrics::rfc3339_now(),
    });

    let md_line = markdown_line(
        verdict,
        metrics.ssim,
        options.ssim_min,
        metrics.deltae_mean,
        metrics.deltae_p95,
        options.deltae_max,
        reference.box4,
        reference.quad,
        reference.warp,
        render.box4,
        render.quad,
        render.warp,
        width,
        height,
        metrics.mask_coverage,
    );

    write_outputs(&options.out_dir, &result, Some(&metrics.heatmap), &md_line).map_err(
        |error| {
            CompareError::Usage(format!(
                "could not write {}: {error}",
                options.out_dir.display()
            ))
        },
    )?;

    Ok(Report {
        exit_code: if passed { EXIT_PASS } else { EXIT_FAIL },
        result,
        md_line,
    })
}

fn metrics_error_to_compare(error: MetricsError) -> CompareError {
    CompareError::NotMeasured(error.to_string())
}

fn resolve_reference(image: &Rgb, region: ReferenceRegion) -> Result<ResolvedCrop, CompareError> {
    match region {
        ReferenceRegion::Box(box4) => {
            let crop = crop(image, box4, "reference").map_err(CompareError::NotMeasured)?;
            Ok(ResolvedCrop {
                crop,
                box4: Some(box4),
                ratio: None,
                quad: None,
                warp: None,
            })
        }
        ReferenceRegion::Quad(quad) => {
            validate_quad(&quad, image.width, image.height, "--reference-quad")
                .map_err(CompareError::Usage)?;
            let (warped, size) =
                rectify_quad(image, &quad, "--reference-quad").map_err(CompareError::Usage)?;
            Ok(ResolvedCrop {
                crop: warped,
                box4: None,
                ratio: None,
                quad: Some(quad),
                warp: Some(size),
            })
        }
    }
}

fn resolve_render(image: &Rgb, region: RenderRegion) -> Result<ResolvedCrop, CompareError> {
    match region {
        RenderRegion::Box(box4) => {
            let crop = crop(image, box4, "render").map_err(CompareError::NotMeasured)?;
            Ok(ResolvedCrop {
                crop,
                box4: Some(box4),
                ratio: None,
                quad: None,
                warp: None,
            })
        }
        RenderRegion::Ratio(ratio) => {
            let box4 = ratio_to_box(ratio, image.width, image.height)?;
            let crop = crop(image, box4, "render").map_err(CompareError::NotMeasured)?;
            Ok(ResolvedCrop {
                crop,
                box4: Some(box4),
                ratio: Some(ratio),
                quad: None,
                warp: None,
            })
        }
        RenderRegion::Quad(quad) => {
            validate_quad(&quad, image.width, image.height, "--render-quad")
                .map_err(CompareError::Usage)?;
            let (warped, size) =
                rectify_quad(image, &quad, "--render-quad").map_err(CompareError::Usage)?;
            Ok(ResolvedCrop {
                crop: warped,
                box4: None,
                ratio: None,
                quad: Some(quad),
                warp: Some(size),
            })
        }
    }
}

fn crop(image: &Rgb, box4: Box4, role: &str) -> Result<Rgb, String> {
    let width = image.width as i64;
    let height = image.height as i64;
    if box4.x1 < 0
        || box4.y1 < 0
        || box4.x2 > width
        || box4.y2 > height
        || box4.x1 >= box4.x2
        || box4.y1 >= box4.y2
    {
        return Err(format!(
            "{role} dial box {},{},{},{} is outside the image (size {}x{})",
            box4.x1, box4.y1, box4.x2, box4.y2, image.width, image.height
        ));
    }
    Ok(image.crop(
        box4.x1 as u32,
        box4.y1 as u32,
        box4.x2 as u32,
        box4.y2 as u32,
    ))
}

fn ratio_to_box(ratio: [f64; 4], width: u32, height: u32) -> Result<Box4, CompareError> {
    let x1 = (ratio[0] * width as f64).round_ties_even() as i64;
    let y1 = (ratio[1] * height as f64).round_ties_even() as i64;
    let x2 = (ratio[2] * width as f64).round_ties_even() as i64;
    let y2 = (ratio[3] * height as f64).round_ties_even() as i64;
    if x2 <= x1 || y2 <= y1 {
        return Err(CompareError::NotMeasured(format!(
            "--render-dial-ratio resolves to an empty box {x1},{y1},{x2},{y2} on a {width}x{height} render"
        )));
    }
    Ok(Box4 { x1, y1, x2, y2 })
}

fn aspect_trim_json(trim: AspectTrim) -> Value {
    match trim {
        AspectTrim::None => Value::Null,
        AspectTrim::Width { from, to, offset } => {
            json!({"axis": "width", "from": from, "to": to, "offset": offset})
        }
        AspectTrim::Height { from, to, offset } => {
            json!({"axis": "height", "from": from, "to": to, "offset": offset})
        }
    }
}

fn round_to(value: f64, places: i32) -> f64 {
    let factor = 10f64.powi(places);
    (value * factor).round() / factor
}

fn validate_quad(quad: &Quad, width: u32, height: u32, name: &str) -> Result<(), String> {
    let points = quad.points;
    for i in 0..4 {
        for j in (i + 1)..4 {
            let dx = points[i][0] - points[j][0];
            let dy = points[i][1] - points[j][1];
            if (dx * dx + dy * dy).sqrt() < QUAD_POINT_EPS {
                return Err(format!(
                    "{name} corners {} and {} coincide (degenerate quad)",
                    i + 1,
                    j + 1
                ));
            }
        }
    }
    for (index, point) in points.iter().enumerate() {
        if point[0] < 0.0
            || point[1] < 0.0
            || point[0] > width as f64 - 1.0
            || point[1] > height as f64 - 1.0
        {
            return Err(format!(
                "{name} corner {} ({},{}) is outside the {}x{} image",
                index + 1,
                format_float(point[0]),
                format_float(point[1]),
                width,
                height
            ));
        }
    }

    let mut crosses = [0.0f64; 4];
    for i in 0..4 {
        let a = points[i];
        let b = points[(i + 1) % 4];
        let c = points[(i + 2) % 4];
        crosses[i] = (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
    }
    if crosses.iter().any(|cross| cross.abs() < 1e-6) {
        return Err(format!(
            "{name} has three collinear corners (degenerate quad)"
        ));
    }
    if !(crosses.iter().all(|cross| *cross > 0.0) || crosses.iter().all(|cross| *cross < 0.0)) {
        return Err(format!(
            "{name} is self-intersecting or concave; give the four TFT corners clockwise from the top-left"
        ));
    }

    if quad_area(&points) < MIN_QUAD_SIDE * MIN_QUAD_SIDE {
        return Err(format!(
            "{name} encloses no measurable area (degenerate quad)"
        ));
    }
    let (tw, th) = quad_target_size(&points);
    if tw < MIN_QUAD_SIDE as u32 || th < MIN_QUAD_SIDE as u32 {
        return Err(format!(
            "{name} rectifies to {tw}x{th}, smaller than {} px",
            MIN_QUAD_SIDE as u32
        ));
    }
    Ok(())
}

fn quad_area(points: &[[f64; 2]; 4]) -> f64 {
    let mut sum = 0.0;
    for i in 0..4 {
        let j = (i + 1) % 4;
        sum += points[i][0] * points[j][1] - points[j][0] * points[i][1];
    }
    0.5 * sum.abs()
}

fn quad_target_size(points: &[[f64; 2]; 4]) -> (u32, u32) {
    let distance = |a: [f64; 2], b: [f64; 2]| {
        let dx = b[0] - a[0];
        let dy = b[1] - a[1];
        (dx * dx + dy * dy).sqrt()
    };
    let top = distance(points[0], points[1]);
    let bottom = distance(points[3], points[2]);
    let left = distance(points[0], points[3]);
    let right = distance(points[1], points[2]);
    (
        ((top + bottom) / 2.0).round_ties_even() as u32,
        ((left + right) / 2.0).round_ties_even() as u32,
    )
}

fn rectify_quad(image: &Rgb, quad: &Quad, name: &str) -> Result<(Rgb, (u32, u32)), String> {
    let (tw, th) = quad_target_size(&quad.points);
    let dst = [
        [0.0, 0.0],
        [tw as f64, 0.0],
        [tw as f64, th as f64],
        [0.0, th as f64],
    ];
    let matrix = homography(&quad.points, &dst, name)?;
    let inverse = invert3x3(&matrix)
        .ok_or_else(|| format!("{name} cannot be rectified (singular homography)"))?;

    let mut warped = Rgb::filled(tw, th, [0, 0, 0]);
    for y in 0..th {
        for x in 0..tw {
            let grid_x = x as f64 + 0.5;
            let grid_y = y as f64 + 0.5;
            let denominator = inverse[2][0] * grid_x + inverse[2][1] * grid_y + inverse[2][2];
            if denominator.abs() < 1e-9 {
                return Err(format!(
                    "{name} maps outside the image (degenerate homography)"
                ));
            }
            let sx =
                (inverse[0][0] * grid_x + inverse[0][1] * grid_y + inverse[0][2]) / denominator;
            let sy =
                (inverse[1][0] * grid_x + inverse[1][1] * grid_y + inverse[1][2]) / denominator;
            let sample = bilinear_sample(image, sx, sy);
            warped.set_pixel(
                x,
                y,
                [
                    sample[0].clamp(0.0, 255.0).round_ties_even() as u8,
                    sample[1].clamp(0.0, 255.0).round_ties_even() as u8,
                    sample[2].clamp(0.0, 255.0).round_ties_even() as u8,
                ],
            );
        }
    }
    Ok((warped, (tw, th)))
}

fn bilinear_sample(image: &Rgb, sx: f64, sy: f64) -> [f64; 3] {
    let width = image.width as i64;
    let height = image.height as i64;
    let ix = sx - 0.5;
    let iy = sy - 0.5;
    let x0 = ix.floor() as i64;
    let y0 = iy.floor() as i64;
    let fx = ix - x0 as f64;
    let fy = iy - y0 as f64;
    let x0c = x0.clamp(0, width - 1) as u32;
    let x1c = (x0 + 1).clamp(0, width - 1) as u32;
    let y0c = y0.clamp(0, height - 1) as u32;
    let y1c = (y0 + 1).clamp(0, height - 1) as u32;

    let a = image.pixel(x0c, y0c);
    let b = image.pixel(x1c, y0c);
    let c = image.pixel(x0c, y1c);
    let d = image.pixel(x1c, y1c);
    let mut out = [0.0f64; 3];
    for channel in 0..3 {
        let top = a[channel] as f64 * (1.0 - fx) + b[channel] as f64 * fx;
        let bottom = c[channel] as f64 * (1.0 - fx) + d[channel] as f64 * fx;
        out[channel] = top * (1.0 - fy) + bottom * fy;
    }
    out
}

fn homography(
    src: &[[f64; 2]; 4],
    dst: &[[f64; 2]; 4],
    name: &str,
) -> Result<[[f64; 3]; 3], String> {
    let mut matrix = [[0.0f64; 8]; 8];
    let mut rhs = [0.0f64; 8];
    for i in 0..4 {
        let (x, y) = (src[i][0], src[i][1]);
        let (u, v) = (dst[i][0], dst[i][1]);
        matrix[i * 2] = [x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y];
        rhs[i * 2] = u;
        matrix[i * 2 + 1] = [0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y];
        rhs[i * 2 + 1] = v;
    }
    let solution = solve8(matrix, rhs)
        .ok_or_else(|| format!("{name} cannot be rectified (singular homography)"))?;
    Ok([
        [solution[0], solution[1], solution[2]],
        [solution[3], solution[4], solution[5]],
        [solution[6], solution[7], 1.0],
    ])
}

fn solve8(mut matrix: [[f64; 8]; 8], mut rhs: [f64; 8]) -> Option<[f64; 8]> {
    for column in 0..8 {
        let mut pivot = column;
        for row in (column + 1)..8 {
            if matrix[row][column].abs() > matrix[pivot][column].abs() {
                pivot = row;
            }
        }
        if matrix[pivot][column].abs() < 1e-12 {
            return None;
        }
        if pivot != column {
            matrix.swap(pivot, column);
            rhs.swap(pivot, column);
        }
        let divisor = matrix[column][column];
        for entry in matrix[column].iter_mut().skip(column) {
            *entry /= divisor;
        }
        rhs[column] /= divisor;
        for row in 0..8 {
            if row == column {
                continue;
            }
            let factor = matrix[row][column];
            if factor == 0.0 {
                continue;
            }
            for index in column..8 {
                matrix[row][index] -= factor * matrix[column][index];
            }
            rhs[row] -= factor * rhs[column];
        }
    }
    Some(rhs)
}

fn invert3x3(matrix: &[[f64; 3]; 3]) -> Option<[[f64; 3]; 3]> {
    let a = matrix[0][0];
    let b = matrix[0][1];
    let c = matrix[0][2];
    let d = matrix[1][0];
    let e = matrix[1][1];
    let f = matrix[1][2];
    let g = matrix[2][0];
    let h = matrix[2][1];
    let i = matrix[2][2];
    let determinant = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
    if determinant.abs() < 1e-15 {
        return None;
    }
    let inv = 1.0 / determinant;
    Some([
        [
            (e * i - f * h) * inv,
            (c * h - b * i) * inv,
            (b * f - c * e) * inv,
        ],
        [
            (f * g - d * i) * inv,
            (a * i - c * g) * inv,
            (c * d - a * f) * inv,
        ],
        [
            (d * h - e * g) * inv,
            (b * g - a * h) * inv,
            (a * e - b * d) * inv,
        ],
    ])
}

#[allow(clippy::too_many_arguments)]
fn markdown_line(
    verdict: &str,
    ssim: f64,
    ssim_min: f64,
    deltae_mean: f64,
    deltae_p95: f64,
    deltae_max: f64,
    reference_box: Option<Box4>,
    reference_quad: Option<Quad>,
    reference_warp: Option<(u32, u32)>,
    render_box: Option<Box4>,
    render_quad: Option<Quad>,
    render_warp: Option<(u32, u32)>,
    width: u32,
    height: u32,
    coverage: f64,
) -> String {
    let reference_description = if let Some(quad) = reference_quad {
        let mut description = format!(
            "ref quad {}",
            quad.points
                .iter()
                .flatten()
                .map(|value| format_float(*value))
                .collect::<Vec<_>>()
                .join(",")
        );
        if let Some((w, h)) = reference_warp {
            description.push_str(&format!(" -> {w}x{h}"));
        }
        description
    } else if let Some(box4) = reference_box {
        format!("box {},{},{},{}", box4.x1, box4.y1, box4.x2, box4.y2)
    } else {
        "box unresolved".to_string()
    };

    let render_description = if let Some(quad) = render_quad {
        let mut description = format!(
            "render quad {}",
            quad.points
                .iter()
                .flatten()
                .map(|value| format_float(*value))
                .collect::<Vec<_>>()
                .join(",")
        );
        if let Some((w, h)) = render_warp {
            description.push_str(&format!(" -> {w}x{h}"));
        }
        description
    } else if let Some(box4) = render_box {
        format!("render box {},{},{},{}", box4.x1, box4.y1, box4.x2, box4.y2)
    } else {
        "render box unresolved".to_string()
    };

    format!(
        "| {verdict} | SSIM {ssim:.4} (min {ssim_min:.2}) | dE76 mean {deltae_mean:.2} / p95 {deltae_p95:.2} (max {deltae_max:.2}) | {reference_description} | {render_description} | size {width}x{height} | mask {:.1}% |",
        coverage * 100.0
    )
}

fn format_float(value: f64) -> String {
    if value == value.trunc() {
        format!("{}", value as i64)
    } else {
        format!("{value}")
    }
}

/// Write the report files. Used by both the measured and NOT MEASURED paths.
pub fn write_outputs(
    out_dir: &Path,
    result: &Value,
    heatmap: Option<&Rgb>,
    md_line: &str,
) -> std::io::Result<()> {
    std::fs::create_dir_all(out_dir)?;
    let json_text = serde_json::to_string_pretty(result).map_err(std::io::Error::other)?;
    std::fs::write(out_dir.join("result.json"), format!("{json_text}\n"))?;
    std::fs::write(
        out_dir.join("result.md"),
        format!("{}\n", md_line.trim_end()),
    )?;
    if let Some(heatmap) = heatmap {
        let path = out_dir.join("diff_heatmap.png");
        image::save_buffer(
            path,
            &heatmap.data,
            heatmap.width,
            heatmap.height,
            image::ColorType::Rgb8,
        )
        .map_err(std::io::Error::other)?;
    }
    Ok(())
}

/// The NOT MEASURED result shape from the Python tool.
pub fn not_measured_result(reason: &str) -> Value {
    json!({
        "verdict": "NOT MEASURED",
        "reason": reason,
        "measured_at": metrics::rfc3339_now(),
        "note": "No number was produced; this is not a pass.",
    })
}
