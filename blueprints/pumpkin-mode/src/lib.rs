//! The template for a game mode on Pumpkin, and the network's test mode: one round per instance. The round starts
//! with the first player, after which the server takes no one new, and is done after the component's setting
//! round-length, in seconds. The panel then deletes the instance, once Chunkfleet's base (chunkfleet/base/rust/)
//! has moved its players to the lobby.

use std::sync::atomic::{AtomicBool, Ordering};

use pumpkin_plugin_api::{
    Context, Plugin, PluginMetadata, Result, Server,
    events::{EventData, EventHandler, EventPriority, PlayerJoinEvent},
    logging::{LogLevel, log},
    scheduler::SchedulerExt,
};

/// Whether the first player has started the round.
static STARTED: AtomicBool = AtomicBool::new(false);

/// The first player starts the round.
struct Join;
impl EventHandler<PlayerJoinEvent> for Join {
    fn handle(&self, server: Server, event: EventData<PlayerJoinEvent>) -> EventData<PlayerJoinEvent> {
        if !STARTED.swap(true, Ordering::Relaxed) {
            base::joinable(false);
            base::phase(Some("in game"));
            server.schedule_delayed_task(round_length() * 20, |_| base::done());
        }
        event
    }
}

/// The setting round-length, which the base hands over live, in seconds; 60 when it is no whole number above 0.
fn round_length() -> u64 {
    let Some(value) = base::settings().get("round-length").cloned() else { return 60 };
    match value.trim().parse() {
        Ok(seconds) if seconds > 0 => seconds,
        _ => {
            log(LogLevel::Warn, &format!("The setting round-length must be a whole number of seconds above 0, not {value}."));
            60
        }
    }
}

struct Mode;
impl Plugin for Mode {
    fn new() -> Self {
        Mode
    }

    fn metadata(&self) -> PluginMetadata {
        PluginMetadata {
            name: "pumpkin-mode".into(),
            version: env!("CARGO_PKG_VERSION").into(),
            authors: vec![],
            description: "The template for a game mode on Pumpkin: one round per instance".into(),
            dependencies: vec![],
            permissions: base::PERMISSIONS.map(String::from).to_vec(),
        }
    }

    fn on_load(&self, context: Context) -> Result<()> {
        context.register_event_handler(Join, EventPriority::Normal, false)?;
        base::phase(Some("waiting"));
        base::start(&context)
    }
}

pumpkin_plugin_api::register_plugin!(Mode);
