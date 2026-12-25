# Chunkfleet modules

The servers of a Minecraft network that [Chunkfleet](https://github.com/FF0E/chunkfleet) runs. Every folder is one module. It holds the official files of a program and its plugins with our few changes to them, and a `module.toml` that tells Chunkfleet how to run it.

| Module | What it is | Link for the panel |
|---|---|---|
| `velocity` | Velocity with LuckPerms, the way into the network | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/velocity.zip |
| `lobby` | The lobby on Pumpkin: a platform in the void, a compass, and a menu of the other modules | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/lobby.zip |
| `common-paper` | What every Paper and Folia server has: LuckPerms, and usage statistics switched off. It is no server itself: a module that names it in `base` gets its files. | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/common-paper.zip |
| `smp-paper` | A survival world on Paper | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/smp-paper.zip |
| `smp-folia` | A survival world on Folia, only for testing | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/smp-folia.zip |
| `smp-fabric` | A survival world on Fabric | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/smp-fabric.zip |
| `smp-pumpkin` | A survival world on Pumpkin, which is in early development | https://github.com/FF0E/chunkfleet-modules/releases/latest/download/smp-pumpkin.zip |

In the panel, open Modules, choose Import from addresses and paste the links, all seven at once if you like, in any order. Then switch each module on, on its own page, Velocity first. The lobby says in its `module.toml` that it is one, so the network takes it as its lobby by itself. The links always give the newest state of `main`: GitHub zips every module again a minute after each push.

## What is official and what is ours

The branch `official` holds nothing but official files, as their makers publish them or as the program itself writes them at its first start. It has only the files we change or need, not everything a server writes. The branch `main` is the same with our changes on top. Git can therefore always tell the two apart. This shows every line of an official file that we changed:

```bash
git diff --diff-filter=M origin/official origin/main
```

[The same comparison on GitHub](https://github.com/FF0E/chunkfleet-modules/compare/official...main) also shows the files we added.

| Official file | What we changed |
|---|---|
| `velocity/velocity.toml` | The text in the server list and the online mode are settings in the panel. |
| LuckPerms' `config.yml` for Velocity and for Paper | It saves in the network's PostgreSQL and holds three connections instead of ten. On Paper and Folia the server goes by the name of its module. |
| bStats' `config.txt` for Velocity and `config.yml` for Paper and Folia | They send no usage statistics. |
| `server.properties` for Paper, Folia and Fabric | Difficulty, allowlist, seed, view distance and simulation distance are settings in the panel. |
| `lobby/pumpkin.toml` | Adventure mode, no fighting, full light, a short view distance, nothing about players is saved, and no usage statistics are sent. |

A value such as `${MOTD}` is filled in by Chunkfleet each time the server starts. Chunkfleet also sets the addresses, the ports, the player limit, the forwarding between Velocity and the servers, and the list of servers. Those values still look official here, and there is no need to change them.

The SMP on Pumpkin still sends usage statistics to Pumpkin's makers, because its settings file is made on the server and is not part of the module.

One thing in `official` differs from what the programs write: `management-server-secret` is empty, since every server makes a random one of its own.

## Moving to a new official version

1. Switch to `official`, replace the old files with the new official ones, and commit. A jar comes from its maker's page. A configuration file comes from the program itself: start it once in an empty folder, stop it, and take the file it wrote.
2. Bring the new files into `main`. Git keeps our changes and asks only when both sides changed the same line.
   ```bash
   git switch main
   git merge official
   ```
3. For a new version of the server program, write its `version` and `build` into `module.toml`.
4. Push both branches. In the panel, open the module's page, press Look for a new version, make the new version active, and restart the server. The settings and the world stay.

## Plugins and other changes

A plugin's jar goes into the module's `plugins` folder, or `mods` for Fabric. At every start Chunkfleet replaces the jars on the server with the ones from the module, so an old version never stays behind. A jar that someone copies onto the server by hand is therefore gone after the next start. What plugins save in folders of their own stays.

Any other file is copied once, when the server is created, unless `module.toml` names it in `render` or `managed`. Files in `render` have their `${NAME}` values filled in again at every start, and what `managed` names is replaced at every start.

To change an official file that is not here yet, add the untouched one on `official` first and change it on `main`, so the comparison stays complete. Then name it in `managed`, or in `render` if it has `${NAME}` values, so that it also reaches servers that already exist.

The memory, the player limit and the other settings in `module.toml` are only defaults. What is set in the panel wins and stays when a new version comes.

A new module is a new folder with a `module.toml`. [Chunkfleet's design](https://github.com/FF0E/chunkfleet/blob/main/docs/DESIGN.md#5-modules) explains every field. To try a module before it is pushed, `./zip.sh` makes the same zips in `zips/`, ready to upload.

## Memory and players

Making new land is the hardest work a Minecraft server does, and a player who explores needs far more memory than one who stays at home. A test with simulated players who all explored without a break, on a machine with 4 cores, showed what a Paper world can take:

| Memory | What happened |
|---|---|
| 1.5 GB | With 10 or more players the world froze after about two minutes, and Paper ended it. Good for trying things out. |
| 3 GB | 50 players held out for five minutes, slow at the end. It should suit about 20. |
| 4 GB | 10 players for five minutes at full speed, and 50 players with short dips. The least for 50. |

So raise the memory in the panel before you raise the player limit. Before opening a survival world to many players at once, generate its land in advance, for example with the plugin Chunky, and set a world border. Then nobody has to wait for land, and the server has little to do.

## Where the files come from

| File | Source | Licence |
|---|---|---|
| `LuckPerms-Bukkit-5.5.95.jar`, `LuckPerms-Velocity-5.5.95.jar` | [LuckPerms](https://modrinth.com/plugin/luckperms) | MIT |
| `FabricProxy-Lite-2.12.0.jar` | [FabricProxy-Lite](https://modrinth.com/mod/fabricproxy-lite), which lets a Fabric server accept players from Velocity | MIT |
| `fabric-api-0.170.0+26.3.jar` | [Fabric API](https://modrinth.com/mod/fabric-api), which FabricProxy-Lite needs | Apache 2.0 |
| `lobby.wasm` | Our own plugin. [Its source](https://github.com/FF0E/chunkfleet/tree/main/crates/lobby) is part of Chunkfleet, and every build of Chunkfleet publishes it. | |
| The configuration files | Written by Velocity 4.4.1 build 1, Paper 26.3 build 277, Folia 26.3 build 31, Fabric 26.3 with loader 0.20.1, and Pumpkin 0.2.2+26.3-26.60 | |

The server programs themselves are not in this repository. `version` and `build` in `module.toml` name the exact one, and Chunkfleet downloads it once from its maker and shares it between modules. Pumpkin's program has 129 MB, more than GitHub allows for a file, and a finished Paper, Folia or Fabric server contains Mojang's code, which nobody else may pass on.

## The first modules

The branch `old-modules` keeps what this repository held before: the templates for the first Chunkfleet, and the source of the creatures plugin.
