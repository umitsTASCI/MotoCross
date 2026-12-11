//! A static layer must survive 600 compositor frames without changing its
//! pixels or its spec hash, while the needle keeps moving.

use motocross_render::cache::{Compositor, NeedleSpec, NeedleSprite, StaticLayer};
use motocross_render::color::Srgba8;
use motocross_render::draw_list::{DrawList, Rect, Stroke};
use motocross_render::text::TextEngine;

#[test]
fn six_hundred_frames_reuse_the_same_static_pixels() {
    let mut list = DrawList::with_capacity(8);
    list.rect(Rect::new(0.0, 0.0, 320.0, 240.0), Srgba8::rgb(8, 10, 14));
    list.ring((160.0, 120.0), 92.0, 5.0, Srgba8::rgb(56, 66, 78));
    list.circle(
        (160.0, 120.0),
        88.0,
        None,
        Some(Stroke::new(2.0)),
        Srgba8::rgb(74, 190, 235),
    );

    let mut text = TextEngine::new();
    let layer = StaticLayer::build(&list, 320, 240, &mut text).expect("layer");
    let original_hash = layer.hash();
    let original_pixels = layer.pixmap().data().to_vec();

    let needle = NeedleSprite::build(&NeedleSpec {
        pivot: (160.0, 120.0),
        length: 100.0,
        base_half_width: 5.0,
        tip_half_width: 1.0,
        color: Srgba8::rgb(226, 62, 58),
        hub_radius: 11.0,
        hub_color: Srgba8::rgb(24, 28, 34),
    })
    .expect("needle");
    let mut compositor = Compositor::new(layer, needle, (160.0, 120.0)).expect("compositor");

    let first = compositor.render(0.0).data().to_vec();
    let mut last_above = first.clone();
    for frame in 1..600 {
        let angle = (frame as f32 * 1.7) % 360.0;
        let frame_pixels = compositor.render(angle);
        if frame == 599 {
            last_above = frame_pixels.data().to_vec();
        }
    }

    assert_eq!(compositor.frames(), 600);
    assert_eq!(compositor.static_hash(), original_hash);
    assert_eq!(compositor.static_layer().hash(), original_hash);
    assert_eq!(
        compositor.static_layer().pixmap().data(),
        original_pixels.as_slice(),
        "static layer pixels changed"
    );
    assert_ne!(first, last_above, "needle did not move across 600 frames");

    // A corner far outside the needle sweep must stay identical to the layer.
    let corner_static = &compositor.static_layer().pixmap().data()[0..64];
    let corner_frame = &compositor.frame().data()[0..64];
    assert_eq!(corner_static, corner_frame);
}

#[test]
fn a_changed_list_invalidates_the_cached_hash() {
    let mut list = DrawList::new();
    list.rect(Rect::new(0.0, 0.0, 32.0, 32.0), Srgba8::BLACK);
    let mut text = TextEngine::new();
    let layer = StaticLayer::build(&list, 32, 32, &mut text).expect("layer");
    assert!(layer.matches(&list));
    list.rect(Rect::new(0.0, 0.0, 1.0, 1.0), Srgba8::WHITE);
    assert!(!layer.matches(&list));
}
