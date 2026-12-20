# Test client

A real Minecraft 26.3 client for testing the network like a player, driven from the shell: Fabric Loader, Fabric API and Minescript on a virtual screen with software graphics. It runs on Java 25 or newer, from `JAVA_HOME`, or `java` on the `PATH`.

## Setup

Run the setup as root on Ubuntu, from the repository root, in about half a minute. The game files go to `/tmp/mc`, so run it again once `/tmp` was emptied.

```
sh tools/test-client/setup.sh
```

It installs `xvfb`, a virtual screen, and `mesa-vulkan-drivers`, whose software Vulkan draws the game on the CPU, so the client runs without a GPU, where OpenGL fails on Xvfb. Then `prep.py` downloads the client from Mojang, Fabric Loader from Fabric, and Fabric API and Minescript, and checks each file against its SHA-1.

## Use

```
tools/test-client/run.sh PlayerA 127.0.0.1:25565 &                      # start and join the proxy, about 10 s
tools/test-client/tc.sh '{"fn":"player_set_orientation","args":[90,0]}'  # exact yaw and pitch
tools/test-client/tc.sh '{"fn":"player_press_use","args":[true]}'        # hold right click, then send false
tools/test-client/tc.sh '{"fn":"click_slot","args":[4]}'                 # click a slot in the open menu
tools/test-client/tc.sh '{"fn":"screen","args":["/tmp/view.png"]}'       # capture the whole screen
pkill -f KnotClient                                                      # stop all clients
```

`tc.sh` sends one call to `control.py`, which Minescript starts in the client on joining a server, and prints the result. Any function in the [Minescript docs](https://minescript.net/docs) works, plus two helpers: `click_slot(slot, button)` and `screen(path)`, which captures the whole screen, where Minescript's own `screenshot` leaves out the hotbar and menus. For a second client, put `N=1` in front of `run.sh` and `tc.sh`. Each client takes about 2 GB of RAM and one to one and a half CPU cores at 30 FPS.

## Joining a test network

The client logs in offline. Run the network as the [deploy guide](../../README.md#deploy-the-network) says, then set the `velocity` component's `online-mode` setting to `false`, on its component's page, and restart `velocity-1`. Clear the setting after the test, since offline mode lets anyone join as anyone.

Paper lets the client join but turns its chat off, because the client has no signed profile key, unless the server's `enforce-secure-profile` is false; Velocity's commands, such as `/lobby`, still work. With unsigned chat, Velocity drops a muted player's message instead of disconnecting the player. Online login, skins and signed chat need a real account.

## The minigame loop

`loop.py` tests the loop of a mode end to end on this machine: a panel and an agent of their own run Velocity, the lobby and the Pumpkin test mode, and the test client joins, picks the mode from the lobby's menu, plays its round and lands back in the lobby. Then the mode closes, which takes it out of the menu, and is removed. Run it after `make`, with MariaDB and Velocity's database user as the [deploy guide](../../README.md#2-the-database) makes them, after a change to Chunkfleet or to the network's modules:

```
VELOCITY_DB_PASSWORD=... python3 -I tools/test-client/loop.py /tmp/loop-test
```

It prints each step and ends with `PASS`, or with `FAIL` and what went wrong, and a screenshot `fail.png` in the folder. It uses ports 18090 and 25565 and the agent's 30065, so nothing else may hold them. The folder keeps the agent's downloads for the next run. `CHUNKFLEET_DIST` points it at Chunkfleet's programs from another build, such as a newer one than the submodule's, and `LOBBY` gives the lobby's component another name than `lobby`, such as `hub`, to check that players still land there.

## Versions

Pinned at the top of `prep.py`: Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.167.0+26.3 and Minescript 5.0, from Modrinth. For a new Minecraft version, wait until Fabric API and Minescript have builds for it, then change those lines and their hashes.
