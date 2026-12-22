//! Carbon icon generator — pure Rust, no external art.
//! Renders the Jett mark: angular square "C" monogram (teal, open right)
//! with a teal diamond core, on matte black. 4x supersampling, then writes
//! src-tauri/icons/icon.png (512) and icon.ico (16..256, PNG entries).

use image::{ImageBuffer, Rgba};

const TEAL: [u8; 4] = [0x3E, 0xE6, 0xC4, 0xFF];
const BLACK: [u8; 4] = [0x0A, 0x0B, 0x0D, 0xFF];

fn diamond(img: &mut ImageBuffer<Rgba<u8>, Vec<u8>>, cx: f64, cy: f64, r: f64, color: [u8; 4]) {
    let (w, h) = img.dimensions();
    for y in 0..h {
        for x in 0..w {
            let dx = (x as f64 + 0.5 - cx) / r;
            let dy = (y as f64 + 0.5 - cy) / r;
            if dx.abs() + dy.abs() <= 1.0 {
                img.put_pixel(x, y, Rgba(color));
            }
        }
    }
}

fn hex_half(ay: f64, rr: f64) -> f64 {
    if (rr <= 0.0 || ay >= rr) {
        return 0.0;
    }
    let k = f64::sqrt(3.0) / 2.0;
    if ay <= rr / 2.0 {
        k * rr
    } else {
        2.0 * k * (rr - ay)
    }
}

fn hex_ring(img: &mut ImageBuffer<Rgba<u8>, Vec<u8>>, cx: f64, cy: f64, r: f64, t: f64, color: [u8; 4]) {
    let (w, h) = img.dimensions();
    let r2 = r - t;
    for y in 0..h {
        let ay = (y as f64 + 0.5 - cy).abs();
        let wo = hex_half(ay, r);
        if wo <= 0.0 {
            continue;
        }
        let wi = hex_half(ay, r2);
        for x in 0..w {
            let ax = (x as f64 + 0.5 - cx).abs();
            if ax <= wo && ax > wi {
                img.put_pixel(x, y, Rgba(color));
            }
        }
    }
}

fn render(size: u32) -> ImageBuffer<Rgba<u8>, Vec<u8>> {
    const SS: u32 = 4; // supersample factor
    let big = size * SS;
    let mut img = ImageBuffer::from_pixel(big, big, Rgba(BLACK));
    let c = big as f64 / 2.0;
    // Hexagonal (carbon/benzene) ring + diamond core.
    let r = big as f64 * 0.42;
    let t = (r / 4.0).ceil();
    hex_ring(&mut img, c, c, r, t, TEAL);
    diamond(&mut img, c, c, r / 3.0, TEAL);

    let mut out = ImageBuffer::new(size, size);
    for y in 0..size {
        for x in 0..size {
            let mut acc = [0u32; 4];
            for sy in 0..SS {
                for sx in 0..SS {
                    let p = img.get_pixel(x * SS + sx, y * SS + sy);
                    for i in 0..4 {
                        acc[i] += p.0[i] as u32;
                    }
                }
            }
            let n = (SS * SS) as u32;
            let px: [u8; 4] = acc.iter().map(|v| (v / n) as u8).collect::<Vec<u8>>().try_into().unwrap();
            out.put_pixel(x, y, Rgba(px));
        }
    }
    out
}

fn png_bytes(img: &ImageBuffer<Rgba<u8>, Vec<u8>>) -> Vec<u8> {
    let mut buf = Vec::new();
    let mut cur = std::io::Cursor::new(&mut buf);
    img.write_to(&mut cur, image::ImageFormat::Png).unwrap();
    buf
}

/// Minimal ICO container: ICONDIR + entries + PNG blobs.
fn ico(entries: &[(u32, Vec<u8>)]) -> Vec<u8> {
    let mut out = Vec::new();
    out.extend_from_slice(&0u16.to_le_bytes()); // reserved
    out.extend_from_slice(&1u16.to_le_bytes()); // type: icon
    out.extend_from_slice(&(entries.len() as u16).to_le_bytes());
    let mut offset = 6 + 16 * entries.len() as u32;
    for (size, data) in entries {
        let dim = if *size >= 256 { 0u8 } else { *size as u8 }; // 0 means 256
        out.push(dim); // width
        out.push(dim); // height
        out.push(0); // palette
        out.push(0); // reserved
        out.extend_from_slice(&1u16.to_le_bytes()); // planes
        out.extend_from_slice(&32u16.to_le_bytes()); // bpp
        out.extend_from_slice(&(data.len() as u32).to_le_bytes());
        out.extend_from_slice(&offset.to_le_bytes());
        offset += data.len() as u32;
    }
    for (_, data) in entries {
        out.extend_from_slice(data);
    }
    out
}

fn main() {
    let icons_dir = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../../src-tauri/icons");
    let png512 = png_bytes(&render(512));
    std::fs::write(icons_dir.join("icon.png"), &png512).unwrap();
    std::fs::write(icons_dir.join("app-icon.png"), &png512).unwrap();
    let entries: Vec<(u32, Vec<u8>)> = [16u32, 24, 32, 48, 64, 128, 256]
        .iter()
        .map(|s| (*s, png_bytes(&render(*s))))
        .collect();
    std::fs::write(icons_dir.join("icon.ico"), ico(&entries)).unwrap();
    println!("wrote icon.png + icon.ico to {}", icons_dir.display());
}