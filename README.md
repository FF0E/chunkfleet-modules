# Chunkfleet blueprints

The servers of our Minecraft 26.3 network, as blueprints for [Chunkfleet](https://github.com/FF0E/chunkfleet): a Velocity proxy that every player connects to, a Pumpkin lobby where they land, and game modes on Paper, Purpur or Pumpkin, whichever fits each. Each server is a blueprint, a folder in [blueprints/](blueprints/), and Chunkfleet's agent writes the blueprint's files into the server's folder at every start, with the panel's settings filled in.

## Requirements

- **Go** 1.21 or newer, which fetches the release that Chunkfleet's `go.mod` pins by itself, to build `chunkfleet pack`.
- **A JDK** 25 or newer, in `JAVA_HOME` or on the `PATH`, for the Java plugins.
- **Rust** through [rustup](https://rustup.rs), with a C linker (`build-essential` on Debian or Ubuntu). rustup installs the compiler and target that each Rust plugin's `rust-toolchain.toml` pins.
- **GNU Make** and **git**.

## Build

```
git clone --recurse-submodules https://github.com/FF0E/chunkfleet-blueprint.git
cd chunkfleet-blueprint
make
```

`make` builds the Java plugins with Gradle and runs their tests, builds each Rust plugin with Cargo, builds `chunkfleet` from the submodule, and packs one zip per blueprint into `dist/`, such as `dist/smp-0.5.0.zip`. A Java plugin's jar lands in `build/libs/` in its folder, such as `blueprints/velocity/build/libs/Proxy.jar`, and the build copies `Base.jar` into `build/base/`, where the Paper blueprints take it. A Rust plugin builds into `target/wasm32-wasip2/release/` in its folder. Gradle asks Maven Central first, which sometimes answers 429 for the Velocity API that only PaperMC's repository holds; a retry a little later works.

Chunkfleet comes from the git submodule `chunkfleet/`, at the commit this repository pins: its base, which our plugins compile in, and `chunkfleet pack`. `make` in `chunkfleet/` builds Chunkfleet's panel and agent at the same commit into `chunkfleet/dist/`, and needs Node.js as well. `git submodule update --remote chunkfleet` moves the submodule to Chunkfleet's newest commit, which a commit here then pins.

## Layout

| Path | What it holds |
|---|---|
| [blueprints/](blueprints/) | One folder per server: Velocity with our plugin Proxy, the lobby with its Rust plugin, the SMP, and two templates for new modes that also serve as test modes |
| [plugins/](plugins/) | Our plugins that several blueprints can include, such as [creatures](plugins/creatures/) |
| [docs/deploy.md](docs/deploy.md) | The runbook that deploys the network on one machine |
| [docs/database.md](docs/database.md) | The runbook for MariaDB, the one database, which runs no Minecraft server and so has no blueprint |
| [tools/test-client/](tools/test-client/) | A real Minecraft client on a virtual screen, for testing the network like a player |
| `chunkfleet/` | Chunkfleet, as a git submodule |
| `gradle/`, `settings.gradle.kts`, `build.gradle.kts` | The Gradle build of the Java plugins |

## How the parts fit

Players connect to Velocity on port 25565, the only public port, and land in the lobby. The lobby's compass menu lists the modes from the panel's menu view, and a click sends the player through Velocity, which picks an instance of the mode from the panel's registry view ([the views](https://github.com/FF0E/chunkfleet/blob/main/docs/local-api.md#the-views)). Velocity checks every account with Mojang, while the backends run in offline mode and trust Velocity's modern forwarding, signed with the forwarding secret the panel makes. So only Velocity may reach them, and each listens only where Velocity dials it, 127.0.0.1 while everything runs on one machine ([addresses](https://github.com/FF0E/chunkfleet/blob/main/docs/blueprints.md#addresses)). Traffic between Velocity and its backends is unencrypted on every platform, so across machines it belongs on a private network.

LuckPerms holds the ranks and LibertyBans the bans and mutes, both on Velocity, with LuckPerms also on Paper modes and Grim as their anti cheat. They keep their data in MariaDB, so a change made anywhere reaches every server, and while the database is down nobody can join. Pumpkin runs none of these: Velocity's mutes cover Pumpkin servers too, but the lobby has no ranks.

## Conventions

### Blueprints

- Each server is one folder: `blueprint.toml`, `files/`, a short `README.md`, and the source of a plugin of its own beside them ([the format](https://github.com/FF0E/chunkfleet/blob/main/docs/blueprints.md)). Every blueprint, game modes included, goes in `blueprints/`, in a folder named after it.
- `blueprint.toml` pins the platform build and every third party plugin by address and SHA-256, one `[[download]]` each, under a fixed file name such as `plugins/LuckPerms.jar`, so an upgrade never leaves two jars. LuckPerms and Purpur publish no SHA-256, so compute it with `sha256sum`. Our own builds go in with `[[build]]`. Upgrading means changing the pins and raising the version.
- The README says what the server is for, its platform and version, its port, what we changed from the defaults and why, and its traps.

### Config files

- Track a config file only when we change it or the server needs it to start, and track it complete, as the server writes it, so a start does not rewrite it.
- A file from third party software goes in untouched first, and our edits follow in later commits, so `git log --follow -p <file>` shows every change from the default and why. When a platform upgrade changes a default file, its new default goes in the same way, then our edits again.
- Change a value in the file that owns it. A value that differs per network, machine or instance, and every secret, becomes a `{{placeholder}}` for a setting; anything else stays a plain value.

### Plugins

- Java plugins use only the Paper API and never import `org.purpurmc`, so they run on Paper and Purpur. A Pumpkin plugin is written for Pumpkin, and nothing is ported between platforms.
- A plugin that belongs to one blueprint lives in its folder and takes its version, which its build file reads from `blueprint.toml`. One that several can include lives in `plugins/<name>/` and keeps its own version, `MAJOR.MINOR.PATCH` without `-SNAPSHOT`, as the base does. Built jars carry no version in their names, such as `Base.jar`.
- The Gradle build has one wrapper, the versions in `gradle/libs.versions.toml`, with the Paper and Velocity APIs pinned to the builds our servers run, as in the base's own build, so an upgrade changes both, and the shared settings in the convention plugins of `gradle/build-logic/`: `java-conventions` for every Java project, and `paper-conventions`, which adds the Paper API. `settings.gradle.kts` includes every folder with a `build.gradle.kts` in `blueprints/` and `plugins/`, so a new plugin needs no line there, and its own build file is a few lines. A plugin names the base by its module, such as `io.github.ff0e.chunkfleet:base-paper`, never by a path into `chunkfleet/`.
- One source set per plugin, organized by feature. Logic worth a test lives in plain classes without server calls and is tested with plain JUnit, without mocks; the glue (plugin class, listeners, commands, config, `plugin.yml`) is checked by running the plugin on a test server.
- Naming: folder and Gradle project in lowercase words joined by hyphens, without "plugin" (`creatures`); the Java package `com.example.<project without hyphens>` until the network has a name; the main class `<Name>Plugin`; the `plugin.yml` name the folder's name in PascalCase, chosen once, since it names the data folder; one lowercase command word that no vanilla command uses; permissions `<plugin>.<node>`, each declared in `plugin.yml`; config keys in lowercase words joined by hyphens.
- A plugin that runs the base carries the base's core in its own jar, since neither Paper nor Velocity gives a plugin a class path of its own. A Velocity plugin describes itself in a `velocity-plugin.json` written by hand, whose version the build fills in.
- Code: commands through Paper's command API, never `commands:` in `plugin.yml`; messages as Adventure components, with MiniMessage for text from config; the bundled `config.yml` holds the defaults; checks only at boundaries (config, command input, nullable API results); worlds and entities only on the main thread; comments say why. A new plugin build goes live with a restart, since Paper's `/reload` breaks plugins.

### Rust plugins

- A Pumpkin plugin is a crate of its own in its blueprint's folder: crate versions pinned exactly, `Cargo.lock` in git, the compiler and the `wasm32-wasip2` target pinned in `rust-toolchain.toml`, and built with `cargo build --release --locked`. Pumpkin's docs say `wasm32-wasip3`, but Pumpkin 0.2.2 refuses such a build.
- A plugin never waits on a call, such as HTTP or a sleep, since Pumpkin's tick waits for a busy plugin, also one registered as not blocking: it starts a request and looks at it each tick, as the [base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-pumpkin) does. It never keeps its state borrowed across a call into Pumpkin's API, which may call back into the plugin.
- Tests are plain `#[test]` functions, run on the machine's own target with `cargo test --target x86_64-unknown-linux-gnu`, since a WebAssembly test needs a runtime.
