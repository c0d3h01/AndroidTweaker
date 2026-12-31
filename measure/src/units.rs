//! Brings what Android and the many kernels report to the same units.

/// Watts, whichever way the current flows.
pub fn power(current_ma: Option<i32>, voltage_mv: Option<i32>) -> Option<f32> {
    let voltage = voltage_mv.filter(|mv| *mv > 0)?;
    Some((f64::from(current_ma?).abs() * f64::from(voltage) / 1e6) as f32)
}

/// Android tells mV; the kernel's `voltage_now` is in µV.
pub fn voltage_mv(told: Option<i32>, sysfs: &[i64]) -> Option<i32> {
    told.filter(|mv| *mv > 1_000).or_else(|| {
        sysfs.iter().map(|uv| uv / 1000).find(|mv| (1_001..=100_000).contains(mv)).map(|mv| mv as i32)
    })
}

/// Most kernels tell millidegrees, but a few old drivers tenths or whole degrees.
pub fn celsius(raw: i64) -> Option<f32> {
    let temp = match raw {
        200_001.. => return None,
        1_000.. => raw as f32 / 1000.0,
        200.. => raw as f32 / 10.0,
        20.. => raw as f32,
        _ => return None,
    };
    (temp <= 150.0).then_some(temp)
}

/// Android and the kernel both tell the battery's temperature in tenths of a degree.
pub fn battery_celsius(raw: i64) -> Option<f32> {
    (-500..=1_500).contains(&raw).then_some(raw as f32 / 10.0)
}

/// Drivers count the charge in mAh or µAh.
pub fn charge_mah(raw: i64) -> Option<i32> {
    plausible(if raw <= 20_000 { raw } else { raw / 1000 })
}

/// `energy_full*` is in µWh, and in mWh or Wh with a few drivers.
pub fn energy_mah(raw: i64, voltage_mv: Option<i32>) -> Option<i32> {
    let uwh = match raw {
        ..=0 => return None,
        1..1_000 => raw * 1_000_000,
        1_000..1_000_000 => raw * 1_000,
        _ => raw,
    };
    plausible(uwh.checked_div(i64::from(voltage_mv.unwrap_or(3_800)))?)
}

fn plausible(mah: i64) -> Option<i32> {
    (1_000..=20_000).contains(&mah).then_some(mah as i32)
}
