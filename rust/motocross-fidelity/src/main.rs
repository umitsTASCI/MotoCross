use std::process::ExitCode;

fn main() -> ExitCode {
    ExitCode::from(motocross_fidelity::cli::run(std::env::args().skip(1)))
}
