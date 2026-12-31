//! The numbers behind the app's flowers and its garden. Drawing them is up to the app.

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

/// A circle of the garden, around its center.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct Plot {
    x: f64,
    y: f64,
    radius: f64,
}

/// Every circle, and how high the whole is.
#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Garden {
    plots: Vec<Plot>,
    height: f64,
}

const TRIES: u32 = 16;
const STEPS: u32 = 420;
/// What the circles float to, and the least that stays between two of them.
const GAP: f64 = 7.0;
const LEAST_GAP: f64 = 5.0;

/// Packs circles of these sizes into `width`, loosely like stones: all float up and push each
/// other aside. The flattest of a few tries wins. The same input always gives the same garden.
pub fn pack(sizes: &[f64], width: f64) -> Garden {
    let gardens = (0..TRIES).map(|attempt| grow(sizes, width, attempt));
    gardens.min_by(|a, b| a.height.total_cmp(&b.height)).expect("there is more than one try")
}

fn grow(sizes: &[f64], width: f64, attempt: u32) -> Garden {
    let mut random = Mulberry32(attempt * 97 + 5);
    let place = |(index, size): (usize, &f64)| {
        let radius = size / 2.0;
        Plot { x: radius + random.next() * (width - size), y: index as f64 * 46.0 + radius, radius }
    };
    let mut plots: Vec<Plot> = sizes.iter().enumerate().map(place).collect();
    for step in 0..STEPS {
        plots.iter_mut().for_each(|plot| plot.y -= 1.5 * (1.0 - f64::from(step) / 430.0));
        for _ in 0..3 {
            each_pair(&mut plots, push_apart);
            for plot in &mut plots {
                plot.x = plot.x.min(width - plot.radius).max(plot.radius);
                plot.y = plot.y.max(plot.radius);
            }
        }
    }
    settle(&mut plots);
    let height = plots.iter().map(|plot| plot.y + plot.radius).fold(0.0, f64::max);
    Garden { plots, height }
}

fn each_pair(plots: &mut [Plot], mut change: impl FnMut(&mut Plot, &mut Plot)) {
    for first in 0..plots.len() {
        let (head, tail) = plots.split_at_mut(first + 1);
        tail.iter_mut().for_each(|other| change(&mut head[first], other));
    }
}

/// Where little room is left, two circles can still touch. The lower one then makes room downwards.
fn settle(plots: &mut [Plot]) {
    for _ in 0..STEPS {
        let mut clear = true;
        each_pair(plots, |a, b| {
            let (upper, lower) = if a.y <= b.y { (a, b) } else { (b, a) };
            let over = upper.radius + lower.radius + LEAST_GAP - (lower.x - upper.x).hypot(lower.y - upper.y);
            if over > 0.0 {
                lower.y += over / 2.0 + 1.0;
                clear = false;
            }
        });
        if clear {
            return;
        }
    }
}

fn push_apart(a: &mut Plot, b: &mut Plot) {
    let (dx, dy) = (b.x - a.x, b.y - a.y);
    let near = a.radius + b.radius + GAP;
    let distance = Some(dx.hypot(dy)).filter(|distance| *distance != 0.0).unwrap_or(1.0);
    if distance < near {
        let share = (near - distance) / 2.0 / distance;
        a.x -= dx * share;
        a.y -= dy * share;
        b.x += dx * share;
        b.y += dy * share;
    }
}
