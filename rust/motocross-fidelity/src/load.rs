//! Read PNG and JPEG inputs into interleaved RGB8.
//!
//! PNG is lossless and goes through the `image` crate. JPEG uses
//! `jpeg-decoder`, whose IDCT/upsampling is closer to the libjpeg build used by
//! Pillow than the `zune-jpeg` backend bundled with `image`.

use std::io::Cursor;
use std::path::Path;

use jpeg_decoder::PixelFormat;

use crate::imageops::Rgb;

/// A reason string suitable for the NOT MEASURED result.
#[derive(Debug, Clone, PartialEq)]
pub struct LoadError(pub String);

impl std::fmt::Display for LoadError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(&self.0)
    }
}

pub fn load_rgb(path: &Path, role: &str) -> Result<Rgb, LoadError> {
    if !path.is_file() {
        return Err(LoadError(format!(
            "{role} image not found: {}",
            path.display()
        )));
    }
    let bytes = std::fs::read(path).map_err(|error| {
        LoadError(format!(
            "{role} is not a readable image ({}): {error}",
            path.display()
        ))
    })?;

    if bytes.starts_with(&[0xFF, 0xD8, 0xFF]) {
        decode_jpeg(&bytes, path, role)
    } else {
        decode_png_or_other(&bytes, path, role)
    }
}

fn decode_jpeg(bytes: &[u8], path: &Path, role: &str) -> Result<Rgb, LoadError> {
    let mut decoder = jpeg_decoder::Decoder::new(Cursor::new(bytes));
    let pixels = decoder.decode().map_err(|error| {
        LoadError(format!(
            "{role} is not a readable image ({}): {error}",
            path.display()
        ))
    })?;
    let info = decoder.info().ok_or_else(|| {
        LoadError(format!(
            "{role} is not a readable image ({}): missing JPEG info",
            path.display()
        ))
    })?;
    let width = info.width as u32;
    let height = info.height as u32;
    let count = width as usize * height as usize;

    let data = match info.pixel_format {
        PixelFormat::RGB24 => pixels,
        PixelFormat::L8 => {
            let mut data = Vec::with_capacity(count * 3);
            for value in pixels {
                data.extend_from_slice(&[value, value, value]);
            }
            data
        }
        PixelFormat::L16 => {
            let mut data = Vec::with_capacity(count * 3);
            for chunk in pixels.chunks_exact(2) {
                let value = (u16::from_ne_bytes([chunk[0], chunk[1]]) >> 8) as u8;
                data.extend_from_slice(&[value, value, value]);
            }
            data
        }
        PixelFormat::CMYK32 => {
            let mut data = Vec::with_capacity(count * 3);
            for chunk in pixels.chunks_exact(4) {
                let c = chunk[0] as u16;
                let m = chunk[1] as u16;
                let y = chunk[2] as u16;
                let k = chunk[3] as u16;
                data.push(255u16.saturating_sub((c + k).min(255)) as u8);
                data.push(255u16.saturating_sub((m + k).min(255)) as u8);
                data.push(255u16.saturating_sub((y + k).min(255)) as u8);
            }
            data
        }
    };

    if data.len() != count * 3 {
        return Err(LoadError(format!(
            "{role} is not a readable image ({}): decoded size mismatch",
            path.display()
        )));
    }
    Ok(Rgb::new(width, height, data))
}

fn decode_png_or_other(bytes: &[u8], path: &Path, role: &str) -> Result<Rgb, LoadError> {
    let image = image::load_from_memory(bytes).map_err(|error| {
        LoadError(format!(
            "{role} is not a readable image ({}): {error}",
            path.display()
        ))
    })?;
    let rgb = image.to_rgb8();
    let (width, height) = rgb.dimensions();
    Ok(Rgb::new(width, height, rgb.into_raw()))
}
