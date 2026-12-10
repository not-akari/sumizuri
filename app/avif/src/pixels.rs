// Turns the planes of a picture into plain colored pixels.
use crate::av1::{Frame, Layout, Plane};
use crate::Picture;
use rav1d::include::dav1d::headers::*;
use std::borrow::Cow;
use yuv::{YuvGrayImage, YuvPlanarImage, YuvRange, YuvStandardMatrix};

// A plane with one byte for each sample, made smaller from a picture of more than eight bits.
struct Bytes<'a> {
    data: Cow<'a, [u8]>,
    stride: usize,
}

fn bytes<'a>(plane: &Plane<'a>, bits: u32) -> Bytes<'a> {
    if bits <= 8 {
        return Bytes { data: Cow::Borrowed(plane.bytes), stride: plane.stride };
    }
    let shift = bits - 8;
    let mut out = Vec::with_capacity(plane.width * plane.height);
    for row in plane.bytes.chunks(plane.stride).take(plane.height) {
        for pair in row[..plane.width * 2].chunks_exact(2) {
            out.push((u16::from_ne_bytes([pair[0], pair[1]]) >> shift).min(255) as u8);
        }
    }
    Bytes { data: Cow::Owned(out), stride: plane.width }
}

fn matrix(frame: &Frame) -> YuvStandardMatrix {
    match frame.matrix() {
        DAV1D_MC_BT709 => YuvStandardMatrix::Bt709,
        DAV1D_MC_BT2020_NCL | DAV1D_MC_BT2020_CL => YuvStandardMatrix::Bt2020,
        DAV1D_MC_SMPTE240 => YuvStandardMatrix::Smpte240,
        DAV1D_MC_FCC => YuvStandardMatrix::Fcc,
        _ => YuvStandardMatrix::Bt601,
    }
}

pub fn to_rgba(frame: &Frame, max_pixels: u64) -> Option<Picture> {
    let (width, height) = (frame.width(), frame.height());
    if width == 0 || height == 0 || width as u64 * height as u64 > max_pixels {
        return None;
    }
    let mut rgba = vec![0u8; width as usize * height as usize * 4];
    let stride = width * 4;
    let range = if frame.full_range() { YuvRange::Full } else { YuvRange::Limited };
    let layout = frame.layout()?;
    let y = bytes(&frame.plane(0)?, frame.bits());
    if layout == Layout::Gray {
        let gray = YuvGrayImage { y_plane: &y.data, y_stride: y.stride as u32, width, height };
        yuv::yuv400_to_rgba(&gray, &mut rgba, stride, range, matrix(frame)).ok()?;
        return Some(Picture { width, height, rgba });
    }
    let u = bytes(&frame.plane(1)?, frame.bits());
    let v = bytes(&frame.plane(2)?, frame.bits());
    if frame.matrix() == DAV1D_MC_IDENTITY && layout == Layout::Full {
        // Saved as green, blue and red planes with no mixing of colors.
        for row in 0..height as usize {
            for col in 0..width as usize {
                let at = (row * width as usize + col) * 4;
                rgba[at] = v.data[row * v.stride + col];
                rgba[at + 1] = y.data[row * y.stride + col];
                rgba[at + 2] = u.data[row * u.stride + col];
                rgba[at + 3] = 255;
            }
        }
        return Some(Picture { width, height, rgba });
    }
    let planar = YuvPlanarImage {
        y_plane: &y.data,
        y_stride: y.stride as u32,
        u_plane: &u.data,
        u_stride: u.stride as u32,
        v_plane: &v.data,
        v_stride: v.stride as u32,
        width,
        height,
    };
    let done = match layout {
        Layout::Half => yuv::yuv420_to_rgba(&planar, &mut rgba, stride, range, matrix(frame)),
        Layout::HalfAcross => yuv::yuv422_to_rgba(&planar, &mut rgba, stride, range, matrix(frame)),
        _ => yuv::yuv444_to_rgba(&planar, &mut rgba, stride, range, matrix(frame)),
    };
    done.ok()?;
    Some(Picture { width, height, rgba })
}

// Puts the see-through amounts of the alpha picture into the pixels.
pub fn put_alpha(picture: &mut Picture, frame: &Frame) -> Option<()> {
    if frame.width() != picture.width || frame.height() != picture.height {
        return None;
    }
    let alpha = bytes(&frame.plane(0)?, frame.bits());
    let full = frame.full_range();
    let width = picture.width as usize;
    for row in 0..picture.height as usize {
        for col in 0..width {
            let value = alpha.data[row * alpha.stride + col];
            let value = if full { value } else { ((value.saturating_sub(16) as u32 * 255 + 109) / 219).min(255) as u8 };
            picture.rgba[(row * width + col) * 4 + 3] = value;
        }
    }
    Some(())
}

pub fn premultiply(rgba: &mut [u8]) {
    for pixel in rgba.chunks_exact_mut(4) {
        let alpha = pixel[3] as u32;
        if alpha == 255 {
            continue;
        }
        for color in &mut pixel[..3] {
            *color = ((*color as u32 * alpha + 127) / 255) as u8;
        }
    }
}
