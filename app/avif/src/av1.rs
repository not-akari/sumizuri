// Turns the AV1 data of one picture into its planes of pixels through rav1d.
use rav1d::include::dav1d::data::Dav1dData;
use rav1d::include::dav1d::dav1d::{Dav1dContext, Dav1dSettings};
use rav1d::include::dav1d::headers::*;
use rav1d::include::dav1d::picture::Dav1dPicture;
use rav1d::src::lib::{dav1d_close, dav1d_data_create, dav1d_data_unref, dav1d_default_settings};
use rav1d::src::lib::{dav1d_get_picture, dav1d_open, dav1d_picture_unref, dav1d_send_data};
use std::mem::MaybeUninit;
use std::ptr::{self, NonNull};

pub struct Decoder {
    context: Option<Dav1dContext>,
}

impl Decoder {
    pub fn new(max_pixels: u64) -> Option<Self> {
        unsafe {
            let mut settings = MaybeUninit::<Dav1dSettings>::uninit();
            dav1d_default_settings(NonNull::from(&mut settings).cast());
            let settings = settings.assume_init_mut();
            settings.n_threads = std::thread::available_parallelism().map_or(2, |n| n.get()).min(8) as _;
            // One picture at a time, so each is out as soon as it is read.
            settings.max_frame_delay = 1;
            settings.apply_grain = 1;
            settings.frame_size_limit = max_pixels.min(u32::MAX as u64) as _;
            let mut context = None;
            let result = dav1d_open(Some(NonNull::from(&mut context)), Some(NonNull::from(settings)));
            if result.0 != 0 || context.is_none() {
                return None;
            }
            Some(Self { context })
        }
    }

    // Reads one picture, and for a picture sent in layers keeps the last one, which is the whole of it.
    pub fn decode(&mut self, data: &[u8]) -> Option<Frame> {
        let context = self.context?;
        unsafe {
            let mut packet = Dav1dData::default();
            let buffer = NonNull::new(dav1d_data_create(Some(NonNull::from(&mut packet)), data.len()))?;
            ptr::copy_nonoverlapping(data.as_ptr(), buffer.as_ptr(), data.len());
            let mut last: Option<Frame> = None;
            loop {
                if dav1d_send_data(Some(context), Some(NonNull::from(&mut packet))).0 == 0 {
                    break;
                }
                match Self::take(context) {
                    Some(frame) => last = Some(frame),
                    None => {
                        dav1d_data_unref(Some(NonNull::from(&mut packet)));
                        return None;
                    }
                }
            }
            dav1d_data_unref(Some(NonNull::from(&mut packet)));
            while let Some(frame) = Self::take(context) {
                last = Some(frame);
            }
            last
        }
    }

    unsafe fn take(context: Dav1dContext) -> Option<Frame> {
        let mut picture = Dav1dPicture::default();
        if dav1d_get_picture(Some(context), Some(NonNull::from(&mut picture))).0 != 0 {
            dav1d_picture_unref(Some(NonNull::from(&mut picture)));
            return None;
        }
        Some(Frame(picture))
    }
}

impl Drop for Decoder {
    fn drop(&mut self) {
        unsafe { dav1d_close(Some(NonNull::from(&mut self.context))) };
    }
}

pub struct Frame(Dav1dPicture);

#[derive(Clone, Copy, PartialEq)]
pub enum Layout {
    Gray,
    Half,
    HalfAcross,
    Full,
}

// One plane of samples, one byte each, or two bytes each above eight bits.
pub struct Plane<'a> {
    pub bytes: &'a [u8],
    pub stride: usize,
    pub width: usize,
    pub height: usize,
}

impl Frame {
    pub fn width(&self) -> u32 {
        self.0.p.w.max(0) as u32
    }

    pub fn height(&self) -> u32 {
        self.0.p.h.max(0) as u32
    }

    pub fn bits(&self) -> u32 {
        self.0.p.bpc.max(0) as u32
    }

    pub fn layout(&self) -> Option<Layout> {
        Some(match self.0.p.layout {
            DAV1D_PIXEL_LAYOUT_I400 => Layout::Gray,
            DAV1D_PIXEL_LAYOUT_I420 => Layout::Half,
            DAV1D_PIXEL_LAYOUT_I422 => Layout::HalfAcross,
            DAV1D_PIXEL_LAYOUT_I444 => Layout::Full,
            _ => return None,
        })
    }

    fn sequence(&self) -> Option<&Dav1dSequenceHeader> {
        Some(unsafe { self.0.seq_hdr?.as_ref() })
    }

    pub fn full_range(&self) -> bool {
        self.sequence().is_some_and(|it| it.color_range != 0)
    }

    pub fn matrix(&self) -> Dav1dMatrixCoefficients {
        self.sequence().map_or(DAV1D_MC_BT601, |it| it.mtrx)
    }

    pub fn plane(&self, index: usize) -> Option<Plane<'_>> {
        let data = self.0.data[index]?;
        let (across, down) = match (index, self.layout()?) {
            (0, _) | (_, Layout::Full) => (0, 0),
            (_, Layout::Half) => (1, 1),
            (_, Layout::HalfAcross) => (1, 0),
            (_, Layout::Gray) => return None,
        };
        let width = (self.width() as usize + across) >> across;
        let height = (self.height() as usize + down) >> down;
        let stride = self.0.stride[usize::from(index != 0)];
        let sample = if self.bits() > 8 { 2 } else { 1 };
        if stride <= 0 || (stride as usize) < width * sample || width == 0 || height == 0 {
            return None;
        }
        let stride = stride as usize;
        let bytes = unsafe { std::slice::from_raw_parts(data.as_ptr().cast::<u8>(), stride * height) };
        Some(Plane { bytes, stride, width, height })
    }
}

impl Drop for Frame {
    fn drop(&mut self) {
        unsafe { dav1d_picture_unref(Some(NonNull::from(&mut self.0))) };
    }
}
