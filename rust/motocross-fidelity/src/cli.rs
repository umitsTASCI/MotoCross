//! Command-line contract: 0 PASS, 2 FAIL, 3 NOT MEASURED, 4 usage error.

use std::path::PathBuf;

use crate::compare::{
    compare, not_measured_result, write_outputs, AspectFit, Box4, CompareError, Options, Quad,
    ReferenceRegion, RenderRegion, EXIT_NOT_MEASURED, EXIT_USAGE,
};

pub enum ParseOutcome {
    Options(Box<Options>),
    Help,
}

pub fn run<I>(args: I) -> u8
where
    I: IntoIterator<Item = String>,
{
    match parse(args) {
        Err(message) => {
            eprintln!("usage error: {message}");
            EXIT_USAGE
        }
        Ok(ParseOutcome::Help) => {
            print_help();
            0
        }
        Ok(ParseOutcome::Options(options)) => match compare(&options) {
            Ok(report) => {
                print_summary(&report.result);
                report.exit_code
            }
            Err(CompareError::Usage(message)) => {
                eprintln!("usage error: {message}");
                EXIT_USAGE
            }
            Err(CompareError::NotMeasured(reason)) => {
                let result = not_measured_result(&reason);
                let md_line = format!("| NOT MEASURED | {reason} |");
                if let Err(error) = write_outputs(&options.out_dir, &result, None, &md_line) {
                    eprintln!("could not write {}: {error}", options.out_dir.display());
                }
                eprintln!("NOT MEASURED: {reason}");
                EXIT_NOT_MEASURED
            }
        },
    }
}

fn print_summary(result: &serde_json::Value) {
    let verdict = result["verdict"].as_str().unwrap_or("FAIL");
    let ssim = result["ssim"].as_f64().unwrap_or(0.0);
    let deltae_mean = result["deltae_mean"].as_f64().unwrap_or(0.0);
    let deltae_p95 = result["deltae_p95"].as_f64().unwrap_or(0.0);
    let width = result["size"][0].as_u64().unwrap_or(0);
    let height = result["size"][1].as_u64().unwrap_or(0);
    println!(
        "{verdict} ssim={ssim:.4} deltae_mean={deltae_mean:.3} deltae_p95={deltae_p95:.3} size={width}x{height}"
    );
}

pub fn parse<I>(args: I) -> Result<ParseOutcome, String>
where
    I: IntoIterator<Item = String>,
{
    let mut iterator = args.into_iter();
    let mut reference: Option<String> = None;
    let mut render: Option<String> = None;
    let mut out: Option<String> = None;
    let mut reference_dial_box: Option<String> = None;
    let mut reference_quad: Option<String> = None;
    let mut render_dial_box: Option<String> = None;
    let mut render_dial_ratio: Option<String> = None;
    let mut render_quad: Option<String> = None;
    let mut aspect_fit = "stretch".to_string();
    let mut ssim_min = 0.90f64;
    let mut deltae_max = 12.0f64;
    let mut help = false;

    while let Some(argument) = iterator.next() {
        let (flag, inline) = match argument.split_once('=') {
            Some((flag, value)) => (flag.to_string(), Some(value.to_string())),
            None => (argument, None),
        };
        let mut value = |flag: &str| -> Result<String, String> {
            if let Some(value) = inline.clone() {
                Ok(value)
            } else {
                iterator
                    .next()
                    .ok_or_else(|| format!("{flag} needs a value"))
            }
        };
        match flag.as_str() {
            "-h" | "--help" => {
                help = true;
                break;
            }
            "--reference" => reference = Some(value("--reference")?),
            "--render" => render = Some(value("--render")?),
            "--out" => out = Some(value("--out")?),
            "--reference-dial-box" => reference_dial_box = Some(value("--reference-dial-box")?),
            "--reference-quad" => reference_quad = Some(value("--reference-quad")?),
            "--render-dial-box" => render_dial_box = Some(value("--render-dial-box")?),
            "--render-dial-ratio" => render_dial_ratio = Some(value("--render-dial-ratio")?),
            "--render-quad" => render_quad = Some(value("--render-quad")?),
            "--aspect-fit" => aspect_fit = value("--aspect-fit")?,
            "--ssim-min" => {
                ssim_min = value("--ssim-min")?
                    .parse()
                    .map_err(|_| "--ssim-min must be a number".to_string())?
            }
            "--deltae-max" => {
                deltae_max = value("--deltae-max")?
                    .parse()
                    .map_err(|_| "--deltae-max must be a number".to_string())?
            }
            _ => return Err(format!("unrecognized argument {flag:?}")),
        }
    }

    if help {
        return Ok(ParseOutcome::Help);
    }

    let reference = reference.ok_or_else(|| "--reference is required".to_string())?;
    let render = render.ok_or_else(|| "--render is required".to_string())?;
    let out_dir = out.ok_or_else(|| "--out is required".to_string())?;

    let reference_count = reference_dial_box.is_some() as u8 + reference_quad.is_some() as u8;
    if reference_count != 1 {
        return Err("give exactly one of --reference-dial-box or --reference-quad".to_string());
    }
    let reference_region = if let Some(text) = reference_dial_box {
        ReferenceRegion::Box(parse_box(&text, "--reference-dial-box")?)
    } else if let Some(text) = reference_quad {
        ReferenceRegion::Quad(parse_quad(&text, "--reference-quad")?)
    } else {
        unreachable!()
    };

    let render_count = render_dial_box.is_some() as u8
        + render_dial_ratio.is_some() as u8
        + render_quad.is_some() as u8;
    if render_count != 1 {
        return Err(
            "give exactly one of --render-dial-box, --render-dial-ratio or --render-quad"
                .to_string(),
        );
    }
    let render_region = if let Some(text) = render_dial_box {
        RenderRegion::Box(parse_box(&text, "--render-dial-box")?)
    } else if let Some(text) = render_dial_ratio {
        RenderRegion::Ratio(parse_ratio(&text)?)
    } else if let Some(text) = render_quad {
        RenderRegion::Quad(parse_quad(&text, "--render-quad")?)
    } else {
        unreachable!()
    };

    let aspect_fit = match aspect_fit.as_str() {
        "stretch" => AspectFit::Stretch,
        "crop" => AspectFit::Crop,
        other => {
            return Err(format!(
                "--aspect-fit must be 'stretch' or 'crop' (got {other:?})"
            ))
        }
    };
    if !(0.0..=1.0).contains(&ssim_min) {
        return Err("--ssim-min must be within 0..1".to_string());
    }
    if deltae_max < 0.0 {
        return Err("--deltae-max must be >= 0".to_string());
    }

    Ok(ParseOutcome::Options(Box::new(Options {
        reference: PathBuf::from(reference),
        render: PathBuf::from(render),
        out_dir: PathBuf::from(out_dir),
        reference_region,
        render_region,
        aspect_fit,
        ssim_min,
        deltae_max,
    })))
}

fn parse_box(text: &str, name: &str) -> Result<Box4, String> {
    let parts: Vec<&str> = text.split(',').collect();
    if parts.len() != 4 {
        return Err(format!("{name} must be x1,y1,x2,y2 (got {text:?})"));
    }
    let mut values = [0i64; 4];
    for (index, part) in parts.iter().enumerate() {
        let value: f64 = part
            .trim()
            .parse()
            .map_err(|_| format!("{name} must hold four numbers (got {text:?})"))?;
        values[index] = value.round_ties_even() as i64;
    }
    let [x1, y1, x2, y2] = values;
    if x2 <= x1 || y2 <= y1 {
        return Err(format!(
            "{name} has no area: x2<=x1 or y2<=y1 (got {text:?})"
        ));
    }
    Ok(Box4 { x1, y1, x2, y2 })
}

fn parse_ratio(text: &str) -> Result<[f64; 4], String> {
    let parts: Vec<&str> = text.split(',').collect();
    if parts.len() != 4 {
        return Err(format!(
            "--render-dial-ratio must be x1,y1,x2,y2 (got {text:?})"
        ));
    }
    let mut values = [0.0f64; 4];
    for (index, part) in parts.iter().enumerate() {
        values[index] = part
            .trim()
            .parse()
            .map_err(|_| format!("--render-dial-ratio must hold four numbers (got {text:?})"))?;
    }
    if !values.iter().all(|value| (0.0..=1.0).contains(value)) {
        return Err("--render-dial-ratio values must be within 0..1".to_string());
    }
    let [x1, y1, x2, y2] = values;
    if x2 <= x1 || y2 <= y1 {
        return Err("--render-dial-ratio has no area: x2<=x1 or y2<=y1".to_string());
    }
    Ok(values)
}

fn parse_quad(text: &str, name: &str) -> Result<Quad, String> {
    let normalised = text.replace(';', ",");
    let parts: Vec<&str> = normalised.split(',').collect();
    if parts.len() != 8 {
        return Err(format!(
            "{name} must be x1,y1,x2,y2,x3,y3,x4,y4 (4 corners, got {text:?})"
        ));
    }
    let mut values = [0.0f64; 8];
    for (index, part) in parts.iter().enumerate() {
        values[index] = part
            .trim()
            .parse()
            .map_err(|_| format!("{name} must hold eight numbers (got {text:?})"))?;
    }
    Ok(Quad {
        points: [
            [values[0], values[1]],
            [values[2], values[3]],
            [values[4], values[5]],
            [values[6], values[7]],
        ],
    })
}

fn print_help() {
    println!(
        "SSIM + CIE76 comparison of an OEM gauge image and a render.\n\
         \n\
         usage: motocross-fidelity --reference <oem> --render <render> --out <dir>\n\
         \x20      (--reference-dial-box x1,y1,x2,y2 | --reference-quad x1,y1,...)\n\
         \x20      (--render-dial-box x1,y1,x2,y2 | --render-dial-ratio x1,y1,x2,y2 | --render-quad x1,y1,...)\n\
         \x20      [--aspect-fit stretch|crop] [--ssim-min 0.90] [--deltae-max 12.0]\n\
         \n\
         exit codes: 0 PASS, 2 FAIL, 3 NOT MEASURED, 4 usage error\n\
         PASS requires ssim >= --ssim-min AND mean dE76 <= --deltae-max."
    );
}
