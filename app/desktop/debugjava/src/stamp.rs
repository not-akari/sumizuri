// Writes a name and an icon into a copy of this program, which is what Windows and Task Manager show for it. The MinGW that comes with Rust cannot build resource files, so they are written with the calls of Windows instead.
use std::os::windows::ffi::OsStrExt;
use windows_sys::Win32::Foundation::FALSE;
use windows_sys::Win32::System::LibraryLoader::{BeginUpdateResourceW, EndUpdateResourceW, UpdateResourceW};

const RT_ICON: u16 = 3;
const RT_GROUP_ICON: u16 = 14;
const RT_VERSION: u16 = 16;
const ENGLISH: u16 = 0x0409;

// Takes the program to change, the icon file, and the name to show.
pub fn run(args: &[String]) -> i32 {
    let (Some(target), Some(icon)) = (args.first(), args.get(1)) else {
        eprintln!("--stamp needs the program and the icon");
        return 2;
    };
    let name = args.get(2).map(String::as_str).unwrap_or("Sumizuri Debug");
    let icon = match std::fs::read(icon) {
        Ok(bytes) => bytes,
        Err(error) => {
            eprintln!("Could not read the icon: {error}");
            return 1;
        }
    };
    match unsafe { write(target, &icon, name) } {
        Ok(()) => 0,
        Err(error) => {
            eprintln!("Could not change {target}: {error}");
            1
        }
    }
}

unsafe fn write(target: &str, icon: &[u8], name: &str) -> Result<(), String> {
    let path: Vec<u16> = std::ffi::OsStr::new(target).encode_wide().chain(Some(0)).collect();
    let update = BeginUpdateResourceW(path.as_ptr(), FALSE);
    if update.is_null() {
        return Err(std::io::Error::last_os_error().to_string());
    }
    let put = |kind: u16, id: u16, data: &[u8]| -> Result<(), String> {
        let ok = UpdateResourceW(update, kind as usize as *const u16, id as usize as *const u16, ENGLISH, data.as_ptr() as *const _, data.len() as u32);
        if ok == 0 { Err(std::io::Error::last_os_error().to_string()) } else { Ok(()) }
    };
    let result = (|| {
        let pictures = icon_pictures(icon).ok_or("the icon file is not an icon")?;
        let mut group = Vec::new();
        push16(&mut group, 0);
        push16(&mut group, 1);
        push16(&mut group, pictures.len() as u16);
        for (at, (entry, data)) in pictures.iter().enumerate() {
            put(RT_ICON, at as u16 + 1, data)?;
            group.extend_from_slice(&entry[..12]);
            push16(&mut group, at as u16 + 1);
        }
        put(RT_GROUP_ICON, 1, &group)?;
        put(RT_VERSION, 1, &version_info(name))
    })();
    let ok = EndUpdateResourceW(update, if result.is_ok() { FALSE } else { 1 });
    result?;
    if ok == 0 { Err(std::io::Error::last_os_error().to_string()) } else { Ok(()) }
}

// Each picture of an .ico file, with the first twelve bytes of its entry, which the group of the icon repeats.
fn icon_pictures(ico: &[u8]) -> Option<Vec<(Vec<u8>, Vec<u8>)>> {
    let count = u16::from_le_bytes([*ico.get(4)?, *ico.get(5)?]) as usize;
    (0..count)
        .map(|at| {
            let entry = ico.get(6 + at * 16..6 + at * 16 + 16)?;
            let size = u32::from_le_bytes(entry[8..12].try_into().ok()?) as usize;
            let offset = u32::from_le_bytes(entry[12..16].try_into().ok()?) as usize;
            Some((entry.to_vec(), ico.get(offset..offset + size)?.to_vec()))
        })
        .collect()
}

fn push16(out: &mut Vec<u8>, value: u16) {
    out.extend_from_slice(&value.to_le_bytes());
}

fn pad(out: &mut Vec<u8>) {
    while out.len() % 4 != 0 {
        out.push(0);
    }
}

// One block of a version resource: its length, the length of its value, whether the value is text, its key, then its value and the blocks inside it, each on a four byte boundary.
fn block(key: &str, value: &[u8], value_length: u16, text: bool, children: &[Vec<u8>]) -> Vec<u8> {
    let mut out = vec![0, 0];
    push16(&mut out, value_length);
    push16(&mut out, text as u16);
    for unit in key.encode_utf16().chain(Some(0)) {
        push16(&mut out, unit);
    }
    pad(&mut out);
    out.extend_from_slice(value);
    for child in children {
        pad(&mut out);
        out.extend_from_slice(child);
    }
    let length = out.len() as u16;
    out[0..2].copy_from_slice(&length.to_le_bytes());
    out
}

fn text_entry(key: &str, value: &str) -> Vec<u8> {
    let units: Vec<u16> = value.encode_utf16().chain(Some(0)).collect();
    let bytes: Vec<u8> = units.iter().flat_map(|u| u.to_le_bytes()).collect();
    block(key, &bytes, units.len() as u16, true, &[])
}

fn version_info(name: &str) -> Vec<u8> {
    let mut fixed = Vec::new();
    for value in [0xFEEF04BDu32, 0x0001_0000, 0, 0, 0, 0, 0x3F, 0, 0x0004_0004, 1, 0, 0, 0] {
        fixed.extend_from_slice(&value.to_le_bytes());
    }
    let strings = block(
        "040904B0",
        &[],
        0,
        true,
        &[
            text_entry("FileDescription", name),
            text_entry("ProductName", name),
            text_entry("CompanyName", "Sumizuri"),
            text_entry("OriginalFilename", "java.exe"),
            text_entry("FileVersion", "0.0.0"),
            text_entry("ProductVersion", "0.0.0"),
        ],
    );
    let string_info = block("StringFileInfo", &[], 0, true, &[strings]);
    let mut translation = Vec::new();
    push16(&mut translation, ENGLISH);
    push16(&mut translation, 0x04B0);
    let var_info = block("VarFileInfo", &[], 0, true, &[block("Translation", &translation, 4, false, &[])]);
    block("VS_VERSION_INFO", &fixed, fixed.len() as u16, false, &[string_info, var_info])
}
