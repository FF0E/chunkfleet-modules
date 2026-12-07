//! Lobby plugin for Pumpkin: a void world with one small platform, and a
//! compass that opens a menu of the game modes, from the panel's menu view.
//! Chunkfleet's base (chunkfleet/base/rust/) links it to the agent: status,
//! console lines, the drain and the menu view.
//!
//! Performance: it only handles rare events (join, right click with an item,
//! inventory click, drop, swap hands). There is no move or tick handler.
//! Block breaking, PvP and mob spawning are switched off by config and game
//! rules instead of code.

use pumpkin_plugin_api::{
    Context, ItemStack, Player, Plugin, PluginMetadata, Result, Screen, Server,
    events::{
        EventData, EventHandler, EventPriority, InventoryClickEvent, PlayerDropItemEvent,
        PlayerItemConsumeEvent, PlayerJoinEvent, PlayerSwapHandsEvent,
    },
    gui::Gui,
    text::TextComponent,
    wit::pumpkin::plugin::game_rules::{GameRule, GameRuleValue},
    world::resolve_block_state,
    worldgen::{ChunkBuffer, ChunkGenerator, GeneratorManager, PluginBiome},
};

/// The menu is one chest row, so it shows the first nine modes.
const ROW: usize = 9;

/// The platform is 17 by 17 blocks around the world spawn, at this height.
const FLOOR_Y: i32 = 64;
const HALF: i32 = 8;
/// Invisible barrier wall around the platform, too high to jump over.
const WALL: i32 = 2;

fn compass() -> ItemStack {
    ItemStack::new("compass", 1)
}

/// Each mode in the slot of its place in the view, which is sorted by the
/// modes' order, then name.
fn open_menu(player: &Player) {
    let gui = Gui::new(Screen::Generic9x1, TextComponent::text("Servers"));
    for (slot, mode) in base::menu().iter().take(ROW).enumerate() {
        let mut item = ItemStack::new(&mode.icon, 1);
        // Pumpkin makes air of an empty or unknown item name, which would
        // hide the mode.
        if item.get_registry_key().trim_start_matches("minecraft:") == "air" {
            item = ItemStack::new("paper", 1);
        }
        item.set_custom_name(Some(TextComponent::text(&mode.label)));
        let status = format!("{}, {} playing", mode.state, mode.players);
        item.set_lore(vec![TextComponent::text(&status)]);
        gui.set_item(slot as u32, item);
    }
    player.open_gui(gui);
}

/// Player data is not saved (pumpkin.toml), so every join starts with an
/// empty inventory: put the compass in the first hotbar slot.
struct Join;
impl EventHandler<PlayerJoinEvent> for Join {
    fn handle(&self, _: Server, event: EventData<PlayerJoinEvent>) -> EventData<PlayerJoinEvent> {
        event.player.set_inventory_item(0, Some(compass()));
        event
    }
}

/// Pumpkin fires this event once for every right click with an item in hand,
/// so it is the cheapest hook for the compass. Recheck on Pumpkin upgrades.
struct UseItem;
impl EventHandler<PlayerItemConsumeEvent> for UseItem {
    fn handle(
        &self,
        _: Server,
        mut event: EventData<PlayerItemConsumeEvent>,
    ) -> EventData<PlayerItemConsumeEvent> {
        if event.item_name == "compass" {
            open_menu(&event.player);
            event.cancelled = true;
        }
        event
    }
}

/// Cancels every inventory click so the compass stays put, and sends the
/// player to the mode they click, through Velocity.
struct Click;
impl EventHandler<InventoryClickEvent> for Click {
    fn handle(
        &self,
        _: Server,
        mut event: EventData<InventoryClickEvent>,
    ) -> EventData<InventoryClickEvent> {
        event.cancelled = true;
        if event.window_type == Some(Screen::Generic9x1)
            && let Ok(slot) = usize::try_from(event.slot)
            && slot < ROW
            && let Some(mode) = base::menu().get(slot)
        {
            base::send(&event.player, &mode.name);
        }
        event
    }
}

/// Cancels dropping. The client already removed the compass, so send it again.
struct NoDrop;
impl EventHandler<PlayerDropItemEvent> for NoDrop {
    fn handle(
        &self,
        _: Server,
        mut event: EventData<PlayerDropItemEvent>,
    ) -> EventData<PlayerDropItemEvent> {
        event.cancelled = true;
        event.player.set_inventory_item(0, Some(compass()));
        event
    }
}

/// Cancels moving the compass to the off hand.
struct NoSwap;
impl EventHandler<PlayerSwapHandsEvent> for NoSwap {
    fn handle(
        &self,
        _: Server,
        mut event: EventData<PlayerSwapHandsEvent>,
    ) -> EventData<PlayerSwapHandsEvent> {
        event.cancelled = true;
        event
    }
}

/// Void world: every chunk is empty except the platform and its walls.
struct Platform {
    x: i32,
    z: i32,
    floor: u16,
    barrier: u16,
}

impl ChunkGenerator for Platform {
    fn generate_biomes(&self, chunk: &mut ChunkBuffer) {
        chunk.fill_biome(PluginBiome::TheVoid);
    }

    fn generate_noise(&self, chunk: &mut ChunkBuffer) {
        // The part of the block range lo..=hi that lies in this chunk, in
        // chunk local coordinates.
        let local = |lo: i32, hi: i32, base: i32| {
            let (lo, hi) = ((lo - base).max(0), (hi - base).min(15));
            (lo <= hi).then_some((lo as u8, hi as u8))
        };
        let (bx, bz) = (chunk.x() * 16, chunk.z() * 16);
        // A barrier box one block wider than the platform, then the floor and
        // air inside it, leaves a floor walled by barriers.
        let (Some((x0, x1)), Some((z0, z1))) = (
            local(self.x - HALF - 1, self.x + HALF + 1, bx),
            local(self.z - HALF - 1, self.z + HALF + 1, bz),
        ) else {
            return;
        };
        chunk.fill_cuboid(x0, FLOOR_Y, z0, x1, FLOOR_Y + WALL, z1, self.barrier);
        if let (Some((x0, x1)), Some((z0, z1))) = (
            local(self.x - HALF, self.x + HALF, bx),
            local(self.z - HALF, self.z + HALF, bz),
        ) {
            chunk.fill_cuboid(x0, FLOOR_Y, z0, x1, FLOOR_Y, z1, self.floor);
            chunk.fill_cuboid(x0, FLOOR_Y + 1, z0, x1, FLOOR_Y + WALL, z1, 0);
        }
    }
}

struct Lobby;
impl Plugin for Lobby {
    fn new() -> Self {
        Lobby
    }

    fn metadata(&self) -> PluginMetadata {
        PluginMetadata {
            name: "lobby".into(),
            version: env!("CARGO_PKG_VERSION").into(),
            authors: vec![],
            description: "Void lobby with a compass menu of the game modes".into(),
            dependencies: vec![],
            permissions: base::PERMISSIONS.map(String::from).to_vec(),
        }
    }

    fn on_load(&self, context: Context) -> Result<()> {
        let world = context
            .get_server()
            .get_world_by_name("minecraft:overworld")
            .ok_or("overworld not found")?;
        let spawn = world.get_spawn_location().pos;
        let state = |name| resolve_block_state(name, &[]).ok_or("unknown block");
        let platform = Platform {
            x: spawn.x,
            z: spawn.z,
            floor: state("minecraft:stone")?,
            barrier: state("minecraft:barrier")?,
        };
        world.set_chunk_generator(GeneratorManager::register(platform));
        world.set_game_rule(GameRule::SpawnMobs, GameRuleValue::Bool(false));

        context.register_event_handler(Join, EventPriority::Normal, false)?;
        context.register_event_handler(UseItem, EventPriority::Normal, true)?;
        context.register_event_handler(Click, EventPriority::Normal, true)?;
        context.register_event_handler(NoDrop, EventPriority::Normal, true)?;
        context.register_event_handler(NoSwap, EventPriority::Normal, true)?;
        // Last, so only a lobby that loaded completely reports to the agent.
        base::start_lobby(&context)
    }
}

pumpkin_plugin_api::register_plugin!(Lobby);
