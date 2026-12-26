mod app;
mod math;
mod models;
mod theme;
mod ui_charts;
mod ui_modals;

use app::SplitLedgerApp;
use std::path::PathBuf;

fn parse_screenshot_arg() -> Option<PathBuf> {
    let mut args = std::env::args().skip(1);
    while let Some(arg) = args.next() {
        if arg == "--screenshot" {
            return args.next().map(PathBuf::from);
        }
        if let Some(val) = arg.strip_prefix("--screenshot=") {
            return Some(PathBuf::from(val));
        }
    }
    None
}

fn main() -> eframe::Result<()> {
    let screenshot_path = parse_screenshot_arg();
    let is_screenshot = screenshot_path.is_some();

    let mut viewport = egui::ViewportBuilder::default()
        .with_title("SplitLedger — Expense Splitter")
        .with_inner_size([1180.0, 760.0])
        .with_min_inner_size([880.0, 560.0]);

    if is_screenshot {
        viewport = viewport.with_active(false);
        #[cfg(target_os = "windows")]
        {
            viewport = viewport.with_window_level(egui::WindowLevel::AlwaysOnBottom);
        }
    }

    let options = eframe::NativeOptions {
        viewport,
        ..Default::default()
    };

    eframe::run_native(
        "SplitLedger",
        options,
        Box::new(move |cc| Ok(Box::new(SplitLedgerApp::new(cc, screenshot_path)))),
    )
}
