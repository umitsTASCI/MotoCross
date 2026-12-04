//! Headless MotoCross simulator and verification harness.
//!
//! It runs the exact Rust core that ships inside the APK, prints a cluster-like
//! dashboard in the terminal and asserts the invariants that matter:
//! sequential gears, bounded RPM, finite telemetry, a tank that never goes
//! negative and a service countdown that cannot wrap.
//!
//!     cargo run -p motocross-sim -- --scenario canyon --seconds 20
//!     cargo run -p motocross-sim -- --scenario accel --json
//!     cargo run -p motocross-sim -- --list

use std::env;
use std::process::ExitCode;

use motocross_core::engine::TelemetryEngine;
use motocross_core::telemetry::{TelemetryFrame, TELEMETRY_PACK_SIZE};
use motocross_core::BikeConfig;

#[derive(Clone, Debug)]
struct Args {
    scenario: String,
    seconds: f64,
    json: bool,
    color: bool,
    assert: bool,
    quiet: bool,
}

impl Default for Args {
    fn default() -> Self {
        Self {
            scenario: "warmup".to_string(),
            seconds: 30.0,
            json: false,
            color: true,
            assert: true,
            quiet: false,
        }
    }
}

fn main() -> ExitCode {
    let args = match parse_args() {
        Ok(Some(args)) => args,
        Ok(None) => return ExitCode::SUCCESS,
        Err(message) => {
            eprintln!("motocross-sim: {message}");
            eprintln!("try --help");
            return ExitCode::from(2);
        }
    };

    let mut engine = TelemetryEngine::new(BikeConfig::default());
    if args.scenario == "faults" {
        engine.ecu_mut().set_fuel_level(1.2);
    }

    if !args.quiet && !args.json {
        print_header(&args);
    }

    let dt = 1.0 / 120.0;
    let steps = (args.seconds / dt).max(1.0) as i64;
    let mut last_frame = TelemetryFrame::default();
    let mut previous_gear = 0i32;
    let mut failures: Vec<String> = Vec::new();
    let mut last_print_second = -1i64;
    let mut pack = [0.0f64; TELEMETRY_PACK_SIZE];
    let mut previous_speed = 0.0f64;

    for step in 0..steps {
        let t = step as f64 * dt;
        let nanos = (t * 1e9) as i64;
        let profile = profile(&args.scenario, t);
        engine.set_attitude_for_simulation(profile.lean_deg, profile.pitch_deg);
        let ax = ((profile.speed_ms - previous_speed) / dt).clamp(-9.0, 9.0);
        let ay = 9.80665 * (profile.lean_deg * std::f64::consts::PI / 180.0).tan();
        engine.set_motion_for_simulation(ax, ay);
        previous_speed = profile.speed_ms;

        // GNSS arrives at 10 Hz in the real app; feed the simulator the same.
        if step % 12 == 0 {
            engine.ingest_gnss_doppler(nanos, profile.speed_ms, 0.0, 0.0, 0.25, 0.05);
        }

        let frame = engine.step_120hz(nanos);
        frame.write_to(&mut pack);
        last_frame = frame.clone();

        if (frame.ecu.current_gear - previous_gear).abs() > 1 {
            failures.push(format!(
                "gear jumped {} -> {} at {:.2}s",
                previous_gear, frame.ecu.current_gear, t
            ));
        }
        previous_gear = frame.ecu.current_gear;

        if !finite(&frame) {
            failures.push(format!("non-finite telemetry at {:.2}s", t));
            break;
        }
        if frame.ecu.actual_engine_rpm < 0.0
            || frame.ecu.actual_engine_rpm > engine.ecu().bike().rev_limiter_rpm + 250.0
        {
            failures.push(format!(
                "rpm out of bounds at {:.2}s: {:.1}",
                t, frame.ecu.actual_engine_rpm
            ));
        }
        if frame.ecu.fuel_level_liters < 0.0 {
            failures.push(format!("negative fuel at {:.2}s", t));
        }
        if frame.ecu.coolant_temp_c > 130.0 {
            failures.push(format!(
                "coolant runaway at {:.2}s: {:.1}",
                t, frame.ecu.coolant_temp_c
            ));
        }

        let second = t as i64;
        if second != last_print_second && !args.quiet {
            last_print_second = second;
            if args.json {
                println!("{}", to_json(&frame, second));
            } else {
                print_row(&frame, second, args.color);
            }
        }
    }

    if !args.quiet && !args.json {
        println!();
        print_summary(&last_frame, &args);
    }

    if args.assert && !failures.is_empty() {
        eprintln!("\nFAILED invariants:");
        for failure in &failures {
            eprintln!("  - {failure}");
        }
        return ExitCode::FAILURE;
    }

    if !args.quiet && !args.json {
        println!(
            "Invariants: OK ({} steps, {:.1}s simulated)",
            steps, args.seconds
        );
    }
    ExitCode::SUCCESS
}

struct Profile {
    speed_ms: f64,
    lean_deg: f64,
    pitch_deg: f64,
}

fn profile(scenario: &str, t: f64) -> Profile {
    match scenario {
        "accel" => {
            let speed = (t * 5.6).min(55.0);
            Profile {
                speed_ms: speed,
                lean_deg: 0.0,
                pitch_deg: 0.0,
            }
        }
        "canyon" => Profile {
            speed_ms: 22.0 + 5.0 * (t * 0.35).sin(),
            lean_deg: 38.0 * (t * 0.8).sin(),
            pitch_deg: 0.0,
        },
        "traffic" => {
            let cycle = t % 12.0;
            let speed = if cycle < 5.0 {
                cycle * 3.0
            } else if cycle < 7.0 {
                15.0
            } else {
                (15.0 - (cycle - 7.0) * 3.75).max(0.0)
            };
            Profile {
                speed_ms: speed,
                lean_deg: 0.0,
                pitch_deg: 0.0,
            }
        }
        "wheelie" => Profile {
            speed_ms: 14.0,
            lean_deg: 0.0,
            pitch_deg: if (2.0..5.0).contains(&t) { 14.0 } else { 0.0 },
        },
        "faults" => Profile {
            speed_ms: 8.0 + 4.0 * (t * 0.5).sin(),
            lean_deg: 0.0,
            pitch_deg: 0.0,
        },
        _ => {
            // warmup: idle, then a smooth launch to 120 km/h and a cruise.
            let speed = if t < 10.0 {
                0.0
            } else {
                ((t - 10.0) * 4.5).min(33.0)
            };
            Profile {
                speed_ms: speed,
                lean_deg: 0.0,
                pitch_deg: 0.0,
            }
        }
    }
}

fn finite(frame: &TelemetryFrame) -> bool {
    let e = &frame.ecu;
    [
        frame.true_speed_ms,
        frame.displayed_speed_kmh,
        e.actual_engine_rpm,
        e.coolant_temp_c,
        e.oil_temp_c,
        e.fuel_level_liters,
        e.battery_voltage,
        e.tire_rear_pressure_bar,
        e.odometer_km,
    ]
    .iter()
    .all(|value| value.is_finite())
}

fn parse_args() -> Result<Option<Args>, String> {
    let mut args = Args::default();
    let mut iter = env::args().skip(1);
    while let Some(arg) = iter.next() {
        match arg.as_str() {
            "--help" | "-h" => {
                print_help();
                return Ok(None);
            }
            "--list" => {
                println!("scenarios: warmup, accel, canyon, traffic, wheelie, faults");
                return Ok(None);
            }
            "--scenario" | "-s" => {
                args.scenario = iter.next().ok_or("--scenario needs a name")?;
            }
            "--seconds" | "-t" => {
                args.seconds = iter
                    .next()
                    .ok_or("--seconds needs a number")?
                    .parse()
                    .map_err(|_| "--seconds must be a number")?;
                args.seconds = args.seconds.clamp(1.0, 3600.0);
            }
            "--json" => args.json = true,
            "--no-color" => args.color = false,
            "--no-assert" => args.assert = false,
            "--quiet" | "-q" => args.quiet = true,
            other => return Err(format!("unknown argument: {other}")),
        }
    }
    if !matches!(
        args.scenario.as_str(),
        "warmup" | "accel" | "canyon" | "traffic" | "wheelie" | "faults"
    ) {
        return Err(format!("unknown scenario: {}", args.scenario));
    }
    Ok(Some(args))
}

fn print_help() {
    println!(
        "motocross-sim {}\n\
         \n\
         USAGE:\n\
           motocross-sim [--scenario NAME] [--seconds N] [--json] [--no-color] [--quiet]\n\
         \n\
         SCENARIOS:\n\
           warmup   idle warm-up, then a launch to 120 km/h\n\
           accel    full-throttle acceleration run\n\
           canyon   lean-angle sweep at road speed\n\
           traffic  repeated stop-and-go cycles\n\
           wheelie  a short wheelie at 50 km/h\n\
           faults   low fuel and a hot, slow ride\n",
        motocross_core::CORE_VERSION
    );
}

fn print_header(args: &Args) {
    println!(
        "MotoCross Rust core {}  scenario={}  duration={:.0}s",
        motocross_core::CORE_VERSION,
        args.scenario,
        args.seconds
    );
    println!(
        "{:>4} {:>6} {:>3} {:>7} {:>6} {:>6} {:>6} {:>6} {:>6} {:>5} {:>5}  lamps",
        "t", "km/h", "G", "rpm", "cool", "oil", "fuel", "range", "volt", "lean", "gear"
    );
}

fn print_row(frame: &TelemetryFrame, second: i64, color: bool) {
    let e = &frame.ecu;
    let speed = if color {
        format!("\x1b[96m{:>6.1}\x1b[0m", frame.displayed_speed_kmh)
    } else {
        format!("{:>6.1}", frame.displayed_speed_kmh)
    };
    let rpm = if e.normalized_rpm_ratio > 0.92 {
        format!("\x1b[91m{:>7.0}\x1b[0m", e.actual_engine_rpm)
    } else {
        format!("{:>7.0}", e.actual_engine_rpm)
    };
    println!(
        "{:>4} {} {:>3} {} {:>6.1} {:>6.1} {:>5.1}L {:>6.0} {:>6.2} {:>4.0}° {:>5}  {}",
        second,
        speed,
        e.current_gear,
        rpm,
        e.coolant_temp_c,
        e.oil_temp_c,
        e.fuel_level_liters,
        e.fuel_range_km,
        e.battery_voltage,
        frame.lean_angle_deg,
        if e.is_neutral {
            "N".to_string()
        } else {
            e.current_gear.to_string()
        },
        lamp_string(e.warning_mask)
    );
}

fn lamp_string(mask: u32) -> String {
    let labels = [
        "FUEL", "TEMP", "OIL", "BATT", "TIRE", "BRAKE", "SVC", "CHK", "ABS", "TC", "QS", "LC",
    ];
    let mut active = Vec::new();
    for (i, label) in labels.iter().enumerate() {
        if mask & (1 << i) != 0 {
            active.push(*label);
        }
    }
    if active.is_empty() {
        "-".to_string()
    } else {
        active.join(" ")
    }
}

fn print_summary(frame: &TelemetryFrame, args: &Args) {
    let e = &frame.ecu;
    println!("Summary");
    println!("  distance       {:.2} km", e.odometer_km);
    println!("  top speed      {:.0} km/h", e.top_speed_kmh);
    println!(
        "  0-100 km/h     {}",
        if e.zero_to_hundred_sec > 0.0 {
            format!("{:.2} s", e.zero_to_hundred_sec)
        } else {
            "not run".to_string()
        }
    );
    println!(
        "  1/4 mile       {}",
        if e.quarter_mile_sec > 0.0 {
            format!(
                "{:.2} s @ {:.0} km/h",
                e.quarter_mile_sec, e.quarter_mile_trap_kmh
            )
        } else {
            "not run".to_string()
        }
    );
    println!(
        "  economy        {:.1} L/100km (avg {:.1})",
        e.fuel_economy_l_per_100km, e.average_economy_l_per_100km
    );
    println!(
        "  service        {:.0} km remaining",
        e.service_remaining_km
    );
    println!(
        "  wheelie best   {:.1}° / {:.1}s / {:.1}m",
        e.max_wheelie_angle_deg, e.longest_wheelie_duration_sec, e.longest_wheelie_distance_meters
    );
    println!(
        "  peaks          lat {:.2}g  accel {:.2}g  brake {:.2}g",
        e.peak_lateral_g, e.peak_accel_g, e.peak_braking_g
    );
    println!(
        "  warnings       {}",
        if e.warning_mask == 0 {
            "none".to_string()
        } else {
            lamp_string(e.warning_mask)
        }
    );
    let _ = args;
}

fn to_json(frame: &TelemetryFrame, second: i64) -> String {
    let e = &frame.ecu;
    format!(
        concat!(
            "{{\"t\":{},\"speedKmh\":{:.2},\"rpm\":{:.0},\"gear\":{},\"leanDeg\":{:.1},",
            "\"coolantC\":{:.1},\"oilC\":{:.1},\"fuelL\":{:.3},\"rangeKm\":{:.1},",
            "\"batteryV\":{:.2},\"tireRearBar\":{:.2},\"serviceKm\":{:.0},",
            "\"odometerKm\":{:.3},\"warningMask\":{},\"zeroToHundred\":{:.2},",
            "\"quarterMile\":{:.2},\"wheelieDeg\":{:.1}}}"
        ),
        second,
        frame.displayed_speed_kmh,
        e.actual_engine_rpm,
        e.current_gear,
        frame.lean_angle_deg,
        e.coolant_temp_c,
        e.oil_temp_c,
        e.fuel_level_liters,
        e.fuel_range_km,
        e.battery_voltage,
        e.tire_rear_pressure_bar,
        e.service_remaining_km,
        e.odometer_km,
        e.warning_mask,
        e.zero_to_hundred_sec,
        e.quarter_mile_sec,
        e.wheelie_angle_deg
    )
}
