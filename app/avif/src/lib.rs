// AVIF pictures for the computers and the older phones, whose own picture readers cannot open them.
mod av1;
mod jni;
mod pixels;

// The most pixels a picture may have, about a long strip of 1000 by 40000, so a broken file cannot ask for all the memory.
const MAX_PIXELS: u64 = 40_000_000;

// A picture read out of a file, its pixels four bytes each in the order red, green, blue and alpha, the colors already multiplied by alpha.
pub struct Picture {
    pub width: u32,
    pub height: u32,
    pub rgba: Vec<u8>,
}

// Reads the AVIF file, or gives nothing when it is not one or cannot be read.
pub fn decode(file: &[u8]) -> Option<Picture> {
    let mut reader = file;
    let avif = avif_parse::read_avif(&mut reader).ok()?;
    let mut decoder = av1::Decoder::new(MAX_PIXELS)?;
    let mut picture = {
        let frame = decoder.decode(&avif.primary_item)?;
        pixels::to_rgba(&frame, MAX_PIXELS)?
    };
    if let Some(alpha) = &avif.alpha_item {
        let frame = decoder.decode(alpha)?;
        pixels::put_alpha(&mut picture, &frame)?;
        if !avif.premultiplied_alpha {
            pixels::premultiply(&mut picture.rgba);
        }
    }
    Some(picture)
}
