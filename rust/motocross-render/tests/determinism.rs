//! Repeat draws must be byte-identical, including a fresh text engine each
//! time: no shaping cache or glyph atlas may leak state into the pixels.

use motocross_render::golden;
use motocross_render::raster::render_draw_list;
use motocross_render::scene::Scene;
use motocross_render::text::TextEngine;

#[test]
fn demo_scene_repeats_byte_identically() {
    let scene = Scene::demo(512, 512);
    let mut engine = TextEngine::new();
    let first = render_draw_list(scene.draw_list(), 512, 512, &mut engine).expect("first");
    for attempt in 1..5 {
        let mut fresh_engine = TextEngine::new();
        let next =
            render_draw_list(scene.draw_list(), 512, 512, &mut fresh_engine).expect("repeat");
        assert_eq!(
            first.data(),
            next.data(),
            "frame bytes changed on attempt {attempt}"
        );
    }
}

#[test]
fn spec_hash_is_stable_across_scene_builds() {
    let a = Scene::demo(800, 480);
    let b = Scene::demo(800, 480);
    assert_eq!(a.draw_list().spec_hash(), b.draw_list().spec_hash());
    assert_eq!(a.draw_list().spec_hash_hex(), b.draw_list().spec_hash_hex());
}

#[test]
fn scaled_golden_repeats_byte_identically() {
    let case = golden::find("text_latin").expect("case");
    let list = case.list.scaled(2.0);
    let mut engine = TextEngine::new();
    let first =
        render_draw_list(&list, case.width * 2, case.height * 2, &mut engine).expect("first");
    let mut other = TextEngine::new();
    let second =
        render_draw_list(&list, case.width * 2, case.height * 2, &mut other).expect("second");
    assert_eq!(first.data(), second.data());
}
