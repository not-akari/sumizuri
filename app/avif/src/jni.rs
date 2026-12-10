// The one call the app makes, the same on a computer and on Android.
use jni_sys::{jbyte, jbyteArray, jclass, jint, jintArray, jsize, JNIEnv};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::ptr::null_mut;

// Gives the pixels of the file, and puts its width and height in the size array, or gives null when it cannot be read.
#[no_mangle]
pub extern "system" fn Java_com_sumizuri_app_ui_kit_image_AvifNative_decode(
    env: *mut JNIEnv,
    _class: jclass,
    file: jbyteArray,
    size: jintArray,
) -> jbyteArray {
    catch_unwind(AssertUnwindSafe(|| unsafe { decode(env, file, size) })).unwrap_or(null_mut())
}

unsafe fn decode(env: *mut JNIEnv, file: jbyteArray, size: jintArray) -> jbyteArray {
    let calls = &**env;
    let length = (calls.GetArrayLength.unwrap())(env, file);
    if length <= 0 {
        return null_mut();
    }
    let mut data = vec![0u8; length as usize];
    (calls.GetByteArrayRegion.unwrap())(env, file, 0, length, data.as_mut_ptr().cast::<jbyte>());
    let Some(picture) = crate::decode(&data) else {
        return null_mut();
    };
    drop(data);
    let Ok(out_length) = jsize::try_from(picture.rgba.len()) else {
        return null_mut();
    };
    let out = (calls.NewByteArray.unwrap())(env, out_length);
    if out.is_null() {
        return null_mut();
    }
    (calls.SetByteArrayRegion.unwrap())(env, out, 0, out_length, picture.rgba.as_ptr().cast::<jbyte>());
    let dimensions: [jint; 2] = [picture.width as jint, picture.height as jint];
    (calls.SetIntArrayRegion.unwrap())(env, size, 0, 2, dimensions.as_ptr());
    out
}
