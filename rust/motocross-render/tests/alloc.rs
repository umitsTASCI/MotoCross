//! Proves that a compositor frame performs zero heap allocations.
//!
//! The allocator counts only on threads that explicitly enable counting, so
//! the test harness and parallel test threads cannot pollute the result.

use std::alloc::{GlobalAlloc, Layout, System};
use std::cell::Cell;

use motocross_render::cache::{Compositor, NeedleSpec, NeedleSprite, StaticLayer};
use motocross_render::color::Srgba8;
use motocross_render::draw_list::{DrawList, Rect, Stroke};
use motocross_render::text::TextEngine;

struct CountingAllocator;

thread_local! {
    static ACTIVE: Cell<bool> = const { Cell::new(false) };
    static ALLOCATIONS: Cell<usize> = const { Cell::new(0) };
}

impl CountingAllocator {
    fn record() {
        ACTIVE
            .try_with(|active| {
                if active.get() {
                    ALLOCATIONS.with(|count| count.set(count.get() + 1));
                }
            })
            .ok();
    }
}

unsafe impl GlobalAlloc for CountingAllocator {
    unsafe fn alloc(&self, layout: Layout) -> *mut u8 {
        Self::record();
        unsafe { System.alloc(layout) }
    }

    unsafe fn alloc_zeroed(&self, layout: Layout) -> *mut u8 {
        Self::record();
        unsafe { System.alloc_zeroed(layout) }
    }

    unsafe fn realloc(&self, pointer: *mut u8, layout: Layout, new_size: usize) -> *mut u8 {
        Self::record();
        unsafe { System.realloc(pointer, layout, new_size) }
    }

    unsafe fn dealloc(&self, pointer: *mut u8, layout: Layout) {
        unsafe { System.dealloc(pointer, layout) }
    }
}

#[global_allocator]
static GLOBAL: CountingAllocator = CountingAllocator;

#[test]
fn ten_compositor_frames_allocate_nothing() {
    let mut list = DrawList::with_capacity(8);
    list.rect(Rect::new(0.0, 0.0, 256.0, 256.0), Srgba8::rgb(7, 9, 13));
    list.ring((128.0, 128.0), 100.0, 6.0, Srgba8::rgb(60, 70, 82));
    list.rounded_rect(
        Rect::new(56.0, 56.0, 144.0, 144.0),
        18.0,
        None,
        Some(Stroke::new(3.0)),
        Srgba8::rgb(74, 190, 235),
    );

    let mut text = TextEngine::new();
    let layer = StaticLayer::build(&list, 256, 256, &mut text).expect("static layer");
    let needle = NeedleSprite::build(&NeedleSpec {
        pivot: (128.0, 128.0),
        length: 96.0,
        base_half_width: 5.0,
        tip_half_width: 1.2,
        color: Srgba8::rgb(226, 62, 58),
        hub_radius: 10.0,
        hub_color: Srgba8::rgb(24, 28, 34),
    })
    .expect("needle");
    let mut compositor = Compositor::new(layer, needle, (128.0, 128.0)).expect("compositor");

    // Warm every code path before counting.
    compositor.render(0.0);
    compositor.render(45.0);

    ALLOCATIONS.with(|count| count.set(0));
    ACTIVE.with(|active| active.set(true));
    for frame in 0..10 {
        compositor.render(frame as f32 * 27.0);
    }
    ACTIVE.with(|active| active.set(false));

    let allocations = ALLOCATIONS.with(|count| count.get());
    assert_eq!(compositor.frames(), 12);
    assert_eq!(
        allocations, 0,
        "compositor frames must not allocate, saw {allocations} allocations"
    );
}
