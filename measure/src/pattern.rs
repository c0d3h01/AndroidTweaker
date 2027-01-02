//! The numbers behind the app's flowers. Drawing them is up to the app.

use std::f64::consts::TAU;

use serde::Serialize;

/// A tiny random generator that gives the same numbers on every phone and in the design prototype.
struct Mulberry32(u32);

impl Mulberry32 {
    /// From 0 up to 1.
    fn next(&mut self) -> f64 {
        self.0 = self.0.wrapping_add(0x6D2B_79F5);
        let state = self.0;
        let mut t = (state ^ (state >> 15)).wrapping_mul(1 | state);
        t = t.wrapping_add((t ^ (t >> 7)).wrapping_mul(61 | t)) ^ t;
        f64::from(t ^ (t >> 14)) / 4_294_967_296.0
    }
}

/// What makes one phone's pattern its own.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Trait {
    direction: i32,
    rotation: f32,
    /// Seeds in the heart: a Fibonacci number, as in real flowers.
    heart: i32,
    fatness: f32,
    wobble: f32,
    wobble_rate: i32,
    length: f32,
}

impl Trait {
    /// The same seed number always gives the same trait.
    pub fn of(seed: i32) -> Trait {
        let mut random = Mulberry32(seed.wrapping_mul(7919) as u32);
        Trait {
            direction: if random.next() < 0.5 { -1 } else { 1 },
            rotation: (random.next() * TAU) as f32,
            heart: [5, 8, 13, 21][(random.next() * 4.0) as usize],
            fatness: (0.9 + random.next() * 0.2) as f32,
            wobble: (random.next() * 0.2) as f32,
            wobble_rate: 2 + (random.next() * 5.0) as i32,
            length: (random.next() * 0.45) as f32,
        }
    }
}
