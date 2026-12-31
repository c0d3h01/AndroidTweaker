//! The functions behind `Native` in the app's `:domain` module.
//!
//! Only numbers and byte arrays cross over: strings from kernel files needn't be valid text,
//! and Java aborts the app for a string that isn't.

use std::any::Any;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::ptr::null_mut;

use jni_sys::{jboolean, jbyteArray, jclass, jdouble, jdoubleArray, jint, jlong, jlongArray, jsize, JNIEnv};

use crate::ask::ask;
use crate::meter::{Counted, Meter, Metered, Raw};
use crate::nodes;

/// How many numbers `Native.addReading` fills in.
const RESULTS: usize = 12;

#[no_mangle]
pub extern "system" fn Java_com_c0d3h01_androidtweaker_domain_measure_Native_newMeter(
    _env: *mut JNIEnv,
    _class: jclass,
) -> jlong {
    Box::into_raw(Box::<Meter>::default()) as jlong
}

/// # Safety
/// `meter` comes from `newMeter` and isn't used again.
#[no_mangle]
pub unsafe extern "system" fn Java_com_c0d3h01_androidtweaker_domain_measure_Native_freeMeter(
    _env: *mut JNIEnv,
    _class: jclass,
    meter: jlong,
) {
    drop(unsafe { Box::from_raw(meter as *mut Meter) });
}

/// The smallest number stands for null on the way in, NaN on the way out.
///
/// # Safety
/// `meter` comes from `newMeter`, and one thread at a time uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_com_c0d3h01_androidtweaker_domain_measure_Native_addReading(
    env: *mut JNIEnv,
    _class: jclass,
    meter: jlong,
    elapsed_ms: jlong,
    level: jint,
    charging: jboolean,
    plugged: jboolean,
    screen_on: jboolean,
    current_now: jlong,
    current_average: jlong,
    counter: jlong,
    design_mah: jint,
    full_mah: jint,
    current_sysfs: jlongArray,
    results: jdoubleArray,
) {
    let int = |value: jint| Some(value).filter(|value| *value != jint::MIN);
    let long = |value: jlong| Some(value).filter(|value| *value != jlong::MIN);
    guarded(env, (), || {
        let raw = Raw {
            elapsed_ms,
            level: int(level),
            charging,
            plugged,
            screen_on,
            current_now: long(current_now),
            current_sysfs: unsafe { longs(env, current_sysfs) },
            current_average: long(current_average),
            counter: long(counter),
            design_mah: int(design_mah),
            full_mah: int(full_mah),
        };
        let meter = unsafe { &mut *(meter as *mut Meter) };
        let packed = pack(&meter.add(&raw));
        unsafe { ((**env).v1_1.SetDoubleArrayRegion)(env, results, 0, RESULTS as jsize, packed.as_ptr()) };
    });
}

/// Folders and files are lists with one entry per line; the answer is what `nodes::read` found.
///
/// # Safety
/// Called by Java, with its own arrays.
#[no_mangle]
pub unsafe extern "system" fn Java_com_c0d3h01_androidtweaker_domain_measure_Native_readNodes(
    env: *mut JNIEnv,
    _class: jclass,
    folders: jbyteArray,
    files: jbyteArray,
) -> jbyteArray {
    guarded(env, null_mut(), || {
        let (folders, files) = unsafe { (bytes(env, folders), bytes(env, files)) };
        let (folders, files) = (String::from_utf8_lossy(&folders), String::from_utf8_lossy(&files));
        let folders: Vec<&str> = folders.lines().collect();
        let files: Vec<&str> = files.lines().collect();
        unsafe { java_bytes(env, &nodes::read(&folders, &files)) }
    })
}

/// Name and question as in `ask::ask`; the answer is JSON too.
///
/// # Safety
/// Called by Java, with its own arrays.
#[no_mangle]
pub unsafe extern "system" fn Java_com_c0d3h01_androidtweaker_domain_measure_Native_ask(
    env: *mut JNIEnv,
    _class: jclass,
    name: jbyteArray,
    question: jbyteArray,
) -> jbyteArray {
    guarded(env, null_mut(), || {
        let (name, question) = unsafe { (bytes(env, name), bytes(env, question)) };
        let answer = ask(&String::from_utf8_lossy(&name), &question).expect("both sides agree on the fields");
        unsafe { java_bytes(env, &answer) }
    })
}

fn pack(metered: &Metered) -> [jdouble; RESULTS] {
    let number = |value: Option<f64>| value.unwrap_or(f64::NAN);
    let counted = |drain: Option<Counted>| match drain {
        Some(drain) => [f64::from(drain.per_hour), f64::from(drain.error), drain.ms as f64],
        None => [f64::NAN; 3],
    };
    let ([on, on_error, on_ms], [off, off_error, off_ms]) =
        (counted(metered.screen_on), counted(metered.screen_off));
    [
        number(metered.current_ma.map(f64::from)),
        number(metered.counter_uah.map(|uah| uah as f64)),
        number(metered.average_ma.map(f64::from)),
        number(metered.now_per_hour.map(f64::from)),
        on,
        on_error,
        on_ms,
        off,
        off_error,
        off_ms,
        number(metered.capacity_mah.map(f64::from)),
        f64::from(u8::from(metered.capacity_for_health)),
    ]
}

unsafe fn longs(env: *mut JNIEnv, array: jlongArray) -> Vec<i64> {
    unsafe {
        let length = ((**env).v1_1.GetArrayLength)(env, array);
        let mut values = vec![0; length as usize];
        ((**env).v1_1.GetLongArrayRegion)(env, array, 0, length, values.as_mut_ptr());
        values
    }
}

unsafe fn bytes(env: *mut JNIEnv, array: jbyteArray) -> Vec<u8> {
    unsafe {
        let length = ((**env).v1_1.GetArrayLength)(env, array);
        let mut values = vec![0u8; length as usize];
        ((**env).v1_1.GetByteArrayRegion)(env, array, 0, length, values.as_mut_ptr().cast());
        values
    }
}

unsafe fn java_bytes(env: *mut JNIEnv, values: &[u8]) -> jbyteArray {
    let length = values.len() as jsize;
    unsafe {
        let array = ((**env).v1_1.NewByteArray)(env, length);
        // Null when Java is out of memory, which it then throws itself.
        if !array.is_null() {
            ((**env).v1_1.SetByteArrayRegion)(env, array, 0, length, values.as_ptr().cast());
        }
        array
    }
}

/// A mistake in here throws in Java, where the caller can handle it, instead of ending the app.
fn guarded<T>(env: *mut JNIEnv, otherwise: T, work: impl FnOnce() -> T) -> T {
    let throw = |_: Box<dyn Any + Send>| unsafe {
        let class = ((**env).v1_1.FindClass)(env, c"java/lang/IllegalStateException".as_ptr());
        if !class.is_null() {
            ((**env).v1_1.ThrowNew)(env, class, c"libmeasure panicked".as_ptr());
        }
        otherwise
    };
    catch_unwind(AssertUnwindSafe(work)).unwrap_or_else(throw)
}
