# Chunkfleet modules

The servers of our Minecraft 26.3 network, as modules for [Chunkfleet](https://github.com/FF0E/chunkfleet): a Velocity proxy, the only server players connect to, a Pumpkin lobby where they land, and game modes on Paper, Purpur or Pumpkin, so far the Paper SMP and two test modes. LuckPerms holds the ranks and LibertyBans the bans and mutes, both in MariaDB, so a change made on one server reaches every server, and while the database is down nobody can join.

## Deploy the network

One Debian 13 machine runs everything: MariaDB, Chunkfleet's panel and agent, and the network's three servers, Velocity, the lobby and the SMP. The commands use `sudo`; as root, leave it out.

### Before you start

- A Debian 13 x86-64 machine with SSH access as root or as a user with sudo, and at least 8 GB of RAM: the SMP may take 4.9 GB, Velocity 1.4 GB and the lobby 256 MB, and MariaDB and the system need the rest.
- The modules' zips, which each [release](https://github.com/FF0E/chunkfleet-modules/releases) of this repository carries, and which the panel imports from their links. A [build](#build) on your computer makes them too, in `dist/`.
- A Minecraft 26.3 client and your own account for the test.

On a machine with 1 GB of RAM, skip the SMP, give MariaDB the small caches in step 2, and give Velocity 570 MB of memory on its component's page, for a 170 MB heap.

### 1. Chunkfleet

Install Chunkfleet's panel with its agent and log in, as Chunkfleet's README says under [Install](https://github.com/FF0E/chunkfleet/blob/main/README.md#install) and [Log in](https://github.com/FF0E/chunkfleet/blob/main/README.md#log-in).

### 2. The database

MariaDB from Debian holds the databases `luckperms`, for LuckPerms on Velocity and the SMP, and `libertybans`, for LibertyBans on Velocity. Install it, and give it limits as the servers' units have: a memory limit, a high CPU weight, so a busy machine favours it as it favours Velocity and the lobby, and a low out of memory score, so the kernel ends games and the panel before it.

```bash
sudo apt update
sudo apt install mariadb-server
sudo mkdir -p /etc/systemd/system/mariadb.service.d
printf '[Service]\nMemoryMax=512M\nCPUWeight=1000\nOOMScoreAdjust=-600\n' | sudo tee /etc/systemd/system/mariadb.service.d/chunkfleet.conf
sudo systemctl daemon-reload
sudo systemctl restart mariadb
```

On a machine with 1 GB of RAM, also give MariaDB small caches, such as a buffer pool of 32 MB instead of 128 MB:

```bash
printf '[mysqld]\ninnodb_buffer_pool_size = 32M\naria_pagecache_buffer_size = 8M\nkey_buffer_size = 8M\n' | sudo tee /etc/mysql/mariadb.conf.d/60-small.cnf
sudo systemctl restart mariadb
```

Create the two databases, and a user for each of the components `velocity` and `smp`, with a random password:

```bash
sudo mariadb -e 'CREATE DATABASE luckperms; CREATE DATABASE libertybans;'
P=$(tr -dc A-Za-z0-9 </dev/urandom | head -c 32)
sudo mariadb <<EOF
CREATE USER 'velocity'@'127.0.0.1' IDENTIFIED BY '$P';
GRANT ALL PRIVILEGES ON luckperms.* TO 'velocity'@'127.0.0.1';
GRANT ALL PRIVILEGES ON libertybans.* TO 'velocity'@'127.0.0.1';
EOF
echo "velocity: $P"
P=$(tr -dc A-Za-z0-9 </dev/urandom | head -c 32)
sudo mariadb <<EOF
CREATE USER 'smp'@'127.0.0.1' IDENTIFIED BY '$P';
GRANT ALL PRIVILEGES ON luckperms.* TO 'smp'@'127.0.0.1';
EOF
echo "smp: $P"
unset P
```

Copy both passwords now, since MariaDB keeps only hashes of them. They are letters and digits only, because the panel writes them into the plugins' config files as they are. To change one later, run its lines again with `ALTER USER` in place of `CREATE USER` and without the `GRANT` lines, then save the new password on the component's page and restart its server.

### 3. Firewall

Only Velocity's port is open, since the panel and the backends listen on 127.0.0.1.

```bash
sudo apt install ufw
sudo ufw allow OpenSSH
sudo ufw allow 25565/tcp
sudo ufw enable
```

Allow OpenSSH before enabling ufw, or you lock yourself out. `ufw enable` warns that it may disrupt SSH connections and asks whether to go ahead; answer `y`, since OpenSSH is allowed.

### 4. The network on the panel

On the panel's pages:

1. **Settings:** press **Fill in the newest JDK**, which fills in the address and SHA-256 of the newest OpenJDK from jdk.java.net, on 2026-12-11 OpenJDK 27.0.1.1, set the game database address to `127.0.0.1`, and save.
2. **Modules:** import the zips of `velocity`, `lobby` and `smp` from the newest release: on the release's page, copy each zip's link, and paste it under Import from a link. A zip from your own build goes under Upload a module.
3. **Components:** create the component `velocity` from the module of that name first, since it makes the forwarding secret the other servers need, then `lobby` and `smp` from theirs.
4. Velocity and the SMP wait for their database passwords, with a notice that names `{{db-password}}`. Save each password from step 2 as the Database password on its component's page.

Within a few minutes the agent fetches the JDK, the servers and their plugins, checks them, and starts all three, which the Instances page shows running. To check the database, search the logs of `velocity-1` and `smp-1`:

```bash
sudo grep 'Successfully enabled\|Failed to init storage' /var/lib/chunkfleet-agent/instances/velocity-1.log /var/lib/chunkfleet-agent/instances/smp-1.log
```

It must show LuckPerms' `Successfully enabled` for each server, without a `Failed to init storage implementation` before it, which LuckPerms prints when it cannot log in to MariaDB, as with a wrong password. A log keeps the lines of earlier starts, so after a fix only the newest lines count.

### 5. Test

1. Join the machine's address with a 26.3 client and your own account. You land on the lobby's platform with a compass in the first hotbar slot and your own skin.
2. Right click with the compass and pick SMP. You arrive in the SMP world, and `/lobby` takes you back.
3. From your computer, check that the panel's and the backends' ports are closed. Each line must print `closed`:

```bash
for p in 8080 30066 30067; do timeout 3 bash -c "</dev/tcp/MACHINE/$p" && echo open || echo closed; done
```

### 6. Ranks

LuckPerms keeps the ranks in MariaDB, so one change applies on Velocity and on the SMP. There are two groups. Every player is in `default`, which may not use Velocity's `/server`, so players change servers only through the lobby menu and `/lobby`. An `admin` may use every command: on Velocity through `*`, given for the proxy only, and on the SMP as an operator, since LuckPerms makes every player with `luckperms.autoop` an operator there. A `*` on the SMP would also turn on switches that plugins keep off even for operators, such as Grim's exemption from its checks. Operators come only from this group, so `/op` no longer works on the SMP. The lobby runs Pumpkin, which has no LuckPerms and no ranks.

Type these lines once into Velocity's console, on the console page of `velocity-1` (Instances, then `velocity-1`):

```
lpv group default permission set velocity.command.server false
lpv creategroup admin
lpv group admin permission set * true server=proxy
lpv group admin permission set luckperms.autoop true
```

Each line answers in the console, such as `Set velocity.command.server to false for default in context global.`

To make a player an admin, after they joined once, type `lpv user NAME parent set admin` there, with their name, and `lpv user NAME parent set default` makes them a player again. Use `set`, not `add`: `add` keeps them in `default` too, whose ban on `/server` then wins over the admin's `*`. An admin can type the same lines in the game, with a slash in front. To check, a player in `default` who types `/server smp` stays where they are, while an admin goes to the SMP.

Before real players join, also secure the machine: SSH with keys only, and automatic security updates. Backups are not part of this guide.

### Upgrades

- **A server or a plugin:** change its pin in the module's `module.toml` ([conventions](modules/README.md#conventions)), raise the module's `version`, and make a release, as under [releases](#releases), or run `make`. Then import the new zip from its link, or upload it, on the Modules page, choose the new version on the component's page, and restart its server on the Instances page.
- **Java:** around the third Tuesday of each month, when Oracle publishes security fixes, press **Fill in the newest JDK** on the Settings page. For a new build, save it, then restart `velocity-1` and `smp-1`.
- **MariaDB** gets its security updates from Debian with the rest of the system.
- **Chunkfleet:** upgrade it as its [README](https://github.com/FF0E/chunkfleet/blob/main/README.md#upgrade) says, and move this repository's submodule to the same release, as under [build](#build).

### The database on a machine of its own

With MariaDB on a machine of its own, here `10.0.0.5`, and Velocity and the SMP on `10.0.0.2` and `10.0.0.4`, step 2 changes in three places, and the game database address on the Settings page is `10.0.0.5`:

- **It listens on its private address,** through a file that sorts after Debian's `50-server.cnf` and so survives package upgrades. `sudo ss -ltn | grep 3306` must then show `10.0.0.5:3306`, also after the first reboot, since MariaDB cannot listen on an address that is not up yet when it starts.
- **Its firewall** admits port 3306 only from the machines that run Velocity and the Paper servers.
- **Each user** may connect only from its component's machine, such as `'velocity'@'10.0.0.2'` and `'smp'@'10.0.0.4'`, or from a pattern that covers the private network, such as `'velocity'@'10.0.0.%'`.

```bash
printf '[mysqld]\nbind-address = 10.0.0.5\n' | sudo tee /etc/mysql/mariadb.conf.d/60-private-address.cnf
sudo systemctl restart mariadb
sudo apt install ufw
sudo ufw allow OpenSSH
sudo ufw allow from 10.0.0.2 to any port 3306 proto tcp
sudo ufw allow from 10.0.0.4 to any port 3306 proto tcp
sudo ufw enable
```

## Development

### Requirements

- **Go** 1.21 or newer, which fetches the release that Chunkfleet's `go.mod` pins by itself, to build `chunkfleet pack`.
- **A JDK** 25 or newer, in `JAVA_HOME` or on the `PATH`, for the Java plugins.
- **Rust** through [rustup](https://rustup.rs), with a C linker (`build-essential` on Debian or Ubuntu). rustup installs the compiler and target that each Rust plugin's `rust-toolchain.toml` pins.
- **GNU Make** and **git**.

### Build

```
git clone --recurse-submodules https://github.com/FF0E/chunkfleet-modules.git
cd chunkfleet-modules
make
```

`make` builds the Java plugins with Gradle and runs their tests, builds each Rust plugin with Cargo, builds `chunkfleet` from the submodule, and packs one zip per module into `dist/`, such as `dist/smp-0.6.0.zip`. A Java plugin's jar lands in `build/libs/` in its folder, with Chunkfleet's base inside when it is a module's own plugin; a Rust plugin builds into `target/wasm32-wasip2/release/` in its folder. Gradle asks Maven Central first, which sometimes answers 429 for the Velocity API that only PaperMC's repository holds; a retry a little later works.

Chunkfleet comes from the git submodule `chunkfleet/`, at the release this repository pins: its base, which our plugins compile in, and `chunkfleet pack`. To move to a new release, check out its tag in `chunkfleet/`, such as with `git -C chunkfleet fetch --tags` and `git -C chunkfleet checkout v0.2.0`, and commit the submodule.

### Releases

A release carries every module's zip, for a panel to import from its link. On this repository's Actions page, choose the workflow release, then Run workflow, with a name such as `2026-12-11`. It builds the newest commit of `main` as `make` does, tags it with that name, and publishes the zips.

### Layout

| Path | What it holds |
|---|---|
| [modules/](modules/) | One folder per server, and how to write a module and its plugin: the format and our conventions |
| [plugins/](plugins/) | Our plugins that several modules can include, such as [creatures](plugins/creatures/) |
| [tools/test-client/](tools/test-client/) | A real Minecraft client on a virtual screen, for testing the network like a player |
| `chunkfleet/` | Chunkfleet, as a git submodule |
| `gradle/`, `settings.gradle.kts` | The Gradle build of the Java plugins, with each plugin's own `build.gradle.kts` in its folder |
