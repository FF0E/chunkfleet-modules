# Modules

A module is one complete kind of server, in a folder of its own with its files, plugin and settings, and its `role` says what it is for: `proxy`, `lobby` or `mode`. `make` packs each into a zip, which the admin uploads to the panel and sets up there as a component, and Chunkfleet's agent writes the module's files into each of the component's servers at every start, with the panel's settings filled in.

- [velocity/](velocity/): the Velocity proxy.
- [lobby/](lobby/): the Pumpkin lobby.
- [smp/](smp/): the Paper SMP, a kept survival world.
- [paper-mode/](paper-mode/) and [pumpkin-mode/](pumpkin-mode/): templates to copy for a new mode on Paper or Pumpkin. Each is also a minimal mode, one round per instance, which serves as the network's test mode on demand.

## The format

A module is a folder with `module.toml`, `files/` with the server's config files exactly as the server gets them, with `{{placeholders}}` where values come from settings, a short `README.md`, and the source of a plugin of its own if it has one. `chunkfleet pack` makes `<name>-<version>.zip` of it, with `module.toml`, the files and the build outputs; downloads stay an address and a SHA-256, and each agent fetches them from the vendor.

```toml
name = "smp"            # lowercase words joined by hyphens
version = "0.2.0"       # MAJOR.MINOR.PATCH, raised with every change
platform = "paper"      # velocity, paper, purpur or pumpkin
role = "mode"           # proxy, lobby, mode or service
kept = true             # true: each instance keeps its files; false: a fresh copy at every start
memory = 4996           # MB, the default for new components
java-overhead = 900     # MB a Java server needs beyond its heap, its files' cache included, so {{heap}} is memory minus this
start = "{{java}} -Xms{{heap}}M -Xmx{{heap}}M -jar paper.jar --nogui"

[env]                   # environment variables for the server, with placeholders
SOME_VARIABLE = "{{some-setting}}"

[[download]]            # one per third party file
path = "paper.jar"      # where it goes in the instance's folder
url = "https://fill-data.papermc.io/v1/objects/..."
sha256 = "0cea5c31..."
executable = false      # true for a program, such as the Pumpkin binary

[[build]]               # one per output of the module's own build, packed into the zip
path = "plugins/lobby.wasm"
from = "target/wasm32-wasip2/release/lobby.wasm"  # relative to the module's folder

[settings]              # each with a default that a component can change
db-password = { secret = true, label = "Database password", help = "Shown on the component's page" }  # no default, so it must be set
round-length = { default = 300 }  # no placeholder uses it, so the server's plugin reads it live through the base
```

- Module and setting names are lowercase words joined by hyphens, named by role, never by machine or provider.
- A module gets a new version whenever what it packs changes: downloads, files, start line or settings. The panel never changes an imported version, and refuses other content under a version it has.
- Unknown keys are refused, so a misspelt one shows at once, and so is a module without `kept`. A default may be text, a whole number or true or false, and reaches the files as text.
- Pack refuses symbolic links in `files/` and a missing build output. The panel checks a zip with the same code when it imports it.

### Files and placeholders

At every start, the agent puts the module's files into the instance's folder. Downloads, and files that are not text, such as jars, become read only links into its cache, and only a file marked `executable` can run. Text files get their placeholders filled and are written afresh, so a hand edit on the machine lasts only until the next start, and a value that must differ becomes a setting. Files the module does not name, such as worlds and plugin data, stay untouched, and a fresh instance starts from an empty folder every time.

`{{name}}` in a text file, the start line or `[env]` becomes the instance's setting of that name, or one of these values, which win over a setting of the same name:

| Placeholder | Value |
|---|---|
| `{{instance}}` | The instance's name, such as `smp-1` |
| `{{component}}` | The component's name |
| `{{port}}` | The instance's port: the lowest free one of its machine's range, or the port its component pins; the proxy's comes from its `bind` setting |
| `{{address}}` | The address to listen on: for a server that takes players, the one where Velocity dials it, or every interface (`0.0.0.0`) when that is a host name; for the proxy, the address of its `bind` setting; for the others, 127.0.0.1 |
| `{{bind}}` | Address and port, such as `127.0.0.1:30066` |
| `{{memory}}` | The component's memory in MB |
| `{{heap}}` | The memory minus the module's `java-overhead`, in MB |
| `{{java}}` | The full path of `java` in the network's JDK, which the panel's settings pin |

A placeholder without a value stops the start, with a notice that names it, so a typo never reaches a config file. The start line is split at spaces before it is filled, so a value never adds or splits arguments, and no shell runs it: a program in the folder starts as `./name`, and a script as `sh script.sh`. Besides the module's `[env]`, the server gets only `AGENT_URL` and `AGENT_TOKEN`, for [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md).

### Settings

A server gets its settings in three layers, each winning over the one before: the module's defaults; the network's values, which are the panel's settings `jdk-url`, `jdk-sha256` and `db-address` and the proxy's `forwarding-secret`; and the component's own values. A setting that none of them gives a value, such as a `db-password` without a default, stops the start until the admin saves one. An empty default counts as none.

- **Live or at the next start.** A setting that a placeholder uses applies at the next start. Every other setting the module declares is live: it reaches a running server's base at once, for the server's plugins to read, and needs no restart. `chunkfleet pack` works this out from the files, so a setting that feeds a file is never live by mistake.
- **Secrets** are the settings marked `secret`, which the panel shows masked. Settings reach config files as they are, unescaped, so secrets are letters and digits only.
- **Ours.** Each component that uses the database has its own user and password in the secret settings `db-user`, which defaults to the component's name, and `db-password`. A mode's entry in the lobby's menu is its settings `menu-label`, `menu-icon` and `menu-order`, and the base sets a Paper server's player limit live from `max-players`.

## Conventions

### Modules

- Every Minecraft server, game modes included, is a module in `modules/`, in a folder named after it. MariaDB runs no Minecraft server, so it has no module, and the [deploy guide](../README.md#2-the-database) sets it up.
- `module.toml` pins the platform build and every third party plugin by address and SHA-256, one `[[download]]` each, under a fixed file name such as `plugins/LuckPerms.jar`, so an upgrade never leaves two jars. LuckPerms and Purpur publish no SHA-256, so compute it with `sha256sum`. Our own builds go in with `[[build]]`. Upgrading means changing the pins and raising the version.
- The README says what the server is for, its platform and version, its port, what we changed from the defaults and why, and its traps.

### Config files

- Track a config file only when we change it or the server needs it to start, and track it complete, as the server writes it, so a start does not rewrite it.
- A file from third party software goes in untouched first, and our edits follow in later commits, so `git log --follow -p <file>` shows every change from the default and why. When a platform upgrade changes a default file, its new default goes in the same way, then our edits again.
- Change a value in the file that owns it. A value that differs per network, machine or instance, and every secret, becomes a `{{placeholder}}` for a setting; anything else stays a plain value.

### Plugins

- Java plugins use only the Paper API and never import `org.purpurmc`, so they run on Paper and Purpur. A Pumpkin plugin is written for Pumpkin, and nothing is ported between platforms.
- A plugin that belongs to one module lives in its folder and takes its version, which its build file reads from `module.toml`. One that several can include lives in `plugins/<name>/` and keeps its own version, `MAJOR.MINOR.PATCH` without `-SNAPSHOT`, as the base does. Built jars carry no version in their names, such as `Smp.jar`.
- The Gradle build has one wrapper, the versions in `gradle/libs.versions.toml`, with the Paper and Velocity APIs pinned to the builds our servers run, as in the base's own build, so an upgrade changes both, and the shared settings in the convention plugins of `gradle/build-logic/`: `java-conventions` for every Java project, and `paper-conventions`, which adds the Paper API. `settings.gradle.kts` includes every folder with a `build.gradle.kts` in `modules/` and `plugins/`, so a new plugin needs no line there, and its own build file is a few lines. A plugin names the base by its module, such as `io.github.ff0e.chunkfleet:base-paper`, never by a path into `chunkfleet/`.
- One source set per plugin, organized by feature. Logic worth a test lives in plain classes without server calls and is tested with plain JUnit, without mocks; the glue (plugin class, listeners, commands, config, `plugin.yml`) is checked by running the plugin on a test server.
- Naming: folder and Gradle project in lowercase words joined by hyphens, without "plugin" (`creatures`); the Java package `com.example.<project without hyphens>` until the network has a name; the main class `<Name>Plugin`; the `plugin.yml` name the folder's name in PascalCase, chosen once, since it names the data folder; one lowercase command word that no vanilla command uses; permissions `<plugin>.<node>`, each declared in `plugin.yml`; config keys in lowercase words joined by hyphens.
- A module's own plugin starts Chunkfleet's base, and only that plugin, so a server keeps one link to its agent. It builds with `implementation("io.github.ff0e.chunkfleet:base-paper")` or `base-velocity`, and its jar carries the base, since neither Paper nor Velocity gives a plugin a class path of its own. A module needs its own plugin for that, even one that only starts the base, as the SMP's does. A Velocity plugin describes itself in a `velocity-plugin.json` written by hand, whose version the build fills in.
- Code: commands through Paper's command API, never `commands:` in `plugin.yml`; messages as Adventure components, with MiniMessage for text from config; the bundled `config.yml` holds the defaults; checks only at boundaries (config, command input, nullable API results); worlds and entities only on the main thread; comments say why. A new plugin build goes live with a restart, since Paper's `/reload` breaks plugins.

### Rust plugins

- A Pumpkin plugin is a crate of its own in its module's folder: crate versions pinned exactly, `Cargo.lock` in git, the compiler and the `wasm32-wasip2` target pinned in `rust-toolchain.toml`, and built with `cargo build --release --locked`. Pumpkin's docs say `wasm32-wasip3`, but Pumpkin 0.2.2 refuses such a build.
- A plugin never waits on a call, such as HTTP or a sleep, since Pumpkin's tick waits for a busy plugin, also one registered as not blocking: it starts a request and looks at it each tick, as the [base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-pumpkin) does. It never keeps its state borrowed across a call into Pumpkin's API, which may call back into the plugin.
- Tests are plain `#[test]` functions, run on the machine's own target with `cargo test --target x86_64-unknown-linux-gnu`, since a WebAssembly test needs a runtime.

## A new mode

1. Copy the template of its platform to `modules/<mode>/`, such as `modules/bedwars/`, and rename it as the template's README says.
2. Write the mode's rules in the plugin, and give the module its settings and menu entry. Set the version to 1.0.0 once it is a real mode.
3. Run `make`, upload the new zip on the panel's Modules page, and create the mode's component.

A fresh mode (`kept = false`) runs on demand: its component's Instances ready sets how many instances wait for players, 1 by default, and Instances at most the most at once, 1 by default ([modes on demand](https://github.com/FF0E/chunkfleet/blob/main/docs/architecture.md#9-modes-on-demand)). The ready one hides the start, which takes about 14 s for a fresh Paper instance, since it patches Mojang's server and makes a new world, and 3 to 5 s for a Pumpkin one. With 0 ready, the mode holds no idle server, and a player who picks it waits for one.

To take a mode out, close it on its component's page, which takes it out of the lobby's menu while its running rounds finish, then remove the component ([Chunkfleet's README](https://github.com/FF0E/chunkfleet/blob/main/README.md#run-the-servers)).

## Choosing the platform

Paper and Purpur run every Paper plugin, LuckPerms and Grim included. Pumpkin starts in seconds and needs far less memory, but runs none of those, has op levels only, and takes plugins written for it in Rust. Its world format is its own, so a world does not move between Pumpkin and Paper or Purpur as it is.

## Every Paper mode

- **No connection throttle:** `bukkit.yml`'s `connection-throttle` is `-1`. Behind Velocity every login comes from Velocity's address, and Paper refuses a second login from one address within 4 s unless it is a loopback address, so on another machine than Velocity players who arrive together are refused.
- **Nothing in a dimension's folder:** Paper 26.3 refuses to start when the nether's folder exists before Paper makes the nether, and the agent writes a module's files before every start, the first included. World settings go in `config/paper-world-defaults.yml`, for every world.
- **LuckPerms with few connections:** a pool of 2 to 4 instead of its 10, so many instances do not exhaust the database.
- **Mojang's server pinned** in a fresh mode, as the [Paper mode template](paper-mode/) does, since a fresh instance would otherwise fetch it from Mojang at every start.
