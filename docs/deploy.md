# Deploy the network

One Debian 13 machine runs everything: MariaDB, Chunkfleet's panel and agent, and the network's three servers, Velocity, the Pumpkin lobby and the Paper SMP. The agent runs each server from its blueprint as a systemd unit of its own. Chunkfleet's [install guide](https://github.com/FF0E/chunkfleet/blob/main/docs/install.md) installs the panel and the agent, and this runbook does the rest. The commands use `sudo`; as root, leave it out.

## Before you start

- One Debian 13 x86-64 machine with SSH access as root or as a user with sudo, and at least 8 GB of RAM: the SMP may take 4.9 GB, Velocity 1.4 GB and the lobby 256 MB, and MariaDB and the system need the rest.
- On your computer, this repository and its build: `make` makes one zip per blueprint in `dist/`, and `make` in `chunkfleet/` makes Chunkfleet's panel and agent in `chunkfleet/dist/` ([README](../README.md#build)).
- A Minecraft 26.3 client and your own account for the test.

On a machine with 1 GB of RAM, skip the SMP, use the database runbook's settings for 1 GB, and give Velocity `"memory":570` when you create it in step 4, for a 170 MB heap.

## 1. The database

Set up MariaDB with the [database runbook](database.md): its steps 1, 2 and 5, with 127.0.0.1 for every address. Keep the passwords it shows for `velocity` and `smp`.

## 2. Firewall

Only Velocity's port is open; the panel and the backends listen on 127.0.0.1.

```bash
sudo apt update
sudo apt install curl ufw
sudo ufw allow OpenSSH
sudo ufw allow 25565/tcp
sudo ufw enable
```

Allow OpenSSH before enabling ufw, or you lock yourself out.

## 3. Chunkfleet

Install the panel and the agent with steps 1 to 3 of Chunkfleet's [install guide](https://github.com/FF0E/chunkfleet/blob/main/docs/install.md), with the programs and units from `chunkfleet/dist/`, and copy the zips from `dist/` to the machine as well. Keep the shell with `api` from its step 2 for the steps below.

## 4. The network's settings, the blueprints and the components

Set the network's JDK, OpenJDK 27.0.1.1 from jdk.java.net, and the database's address:

```bash
api -X PATCH -d '{"jdk-url":"https://download.java.net/java/GA/jdk27.0.1.1/c3a705caf5044be8aa0b09e62be69b20/4/GPL/openjdk-27.0.1.1_linux-x64_bin.tar.gz","jdk-sha256":"82172b79a4e4a8546e2538c525b63e020f419922a5d30f9873bbb832ce95637b","db-address":"127.0.0.1"}' 127.0.0.1:8080/v1/settings
```

Import the blueprints:

```bash
for z in ~/*.zip; do api --data-binary @"$z" 127.0.0.1:8080/v1/blueprints; done
```

Create the three components, each with the password the database runbook made for it. The lobby and the SMP take the next free ports of the machine's range, and Velocity learns from the panel where they listen.

```bash
read -rs VPW   # the velocity user's database password
api -d '{"name":"velocity","blueprint":"velocity","version":"0.6.1","settings":{"db-password":"'"$VPW"'"}}' 127.0.0.1:8080/v1/components
api -d '{"name":"lobby","blueprint":"lobby","version":"0.3.1"}' 127.0.0.1:8080/v1/components
read -rs SPW   # the smp user's database password
api -d '{"name":"smp","blueprint":"smp","version":"0.5.0","settings":{"db-password":"'"$SPW"'"}}' 127.0.0.1:8080/v1/components
unset VPW SPW
```

The same works on the panel's pages: Settings takes the JDK and the database's address, Blueprints uploads the zips, and Components creates the components, `velocity` first, since it makes the forwarding secret the other two need. A server then waits for its database password, with a notice that names `{{db-password}}`, until you save the password on its component's page.

Within a few minutes the agent fetches the JDK, the servers and their plugins, checks every SHA-256 and starts all three, each as its own unit. `api 127.0.0.1:8080/v1/instances` shows each with `"state":"running"`, and `systemctl list-units 'chunkfleet*'` shows the panel, the agent and the three servers, such as `chunkfleet-smp-1.service`.

To check the database, search the two servers' logs, which only root can read:

```bash
sudo grep 'Successfully enabled\|Failed to init storage' /var/lib/chunkfleet-agent/instances/velocity-1.log /var/lib/chunkfleet-agent/instances/smp-1.log
```

It must show LuckPerms' `Successfully enabled` for each server, and no `Failed to init storage implementation`: LuckPerms prints that when it cannot log in to MariaDB, as with a wrong password, and then still says `Successfully enabled`. A log keeps the lines of earlier starts, so after a fix only the newest lines count. The console pages of `velocity-1` and `smp-1` show the same lines while they start.

## 5. Test

1. Join the machine's address with a 26.3 client and your own account. You land on the lobby's platform with a compass in the first hotbar slot and your own skin. **(untested: only offline logins have been tested)**
2. Right click with the compass and pick SMP. You arrive in the SMP world, and `/lobby` takes you back.
3. From your computer, the panel's and the backends' ports are closed. Each line must print `closed` **(untested)**:

```bash
for p in 8080 30066 30067; do timeout 3 bash -c "</dev/tcp/MACHINE/$p" && echo open || echo closed; done
```

## 6. Ranks

LuckPerms keeps the ranks in MariaDB, so one change applies on Velocity and on the SMP. There are two groups. Every player is in `default`, which may not use Velocity's `/server`, so players change servers only through the lobby menu and `/lobby`. An `admin` may use every command: on Velocity through `*`, given for the proxy only, and on the SMP as an operator, since LuckPerms makes every player with `luckperms.autoop` an operator there. A `*` on the SMP would also turn on switches that plugins keep off even for operators, such as Grim's exemption from its checks. Operators come only from this group, so `/op` no longer works on the SMP. The lobby runs Pumpkin, which has no LuckPerms and no ranks.

Type these lines once into Velocity's console, on the console page of `velocity-1` (Instances, then `velocity-1`):

```
lpv group default permission set velocity.command.server false
lpv creategroup admin
lpv group admin permission set * true server=proxy
lpv group admin permission set luckperms.autoop true
```

Each line answers in the console, such as `Set velocity.command.server to false for default in context global.` With the API, send each line as a console command, such as `api -d '{"op":"console","line":"lpv creategroup admin"}' 127.0.0.1:8080/v1/instances/velocity-1/commands`.

To make a player an admin, after they joined once, type `lpv user NAME parent set admin` there, with their name, and `lpv user NAME parent set default` makes them a player again. Use `set`, not `add`: `add` keeps them in `default` too, whose ban on `/server` then wins over the admin's `*`. An admin can type the same lines in the game, with a slash in front. To check, a player in `default` who types `/server smp` stays where they are, while an admin goes to the SMP.

Before real players join, also secure the machine: SSH with keys only, and automatic security updates.

## Daily work

Daily work happens on the panel's pages, as Chunkfleet's install guide describes under [daily work](https://github.com/FF0E/chunkfleet/blob/main/docs/install.md#daily-work). Ranks change on the console of `velocity-1`, as in [step 6](#6-ranks).

## Upgrades

- **A server or a plugin:** change its pin in the blueprint's `blueprint.toml` ([pins](../README.md#blueprints)), raise its `version`, run `make`, and upload the new zip and choose the new version, as Chunkfleet's install guide says under [upgrades](https://github.com/FF0E/chunkfleet/blob/main/docs/install.md#upgrades).
- **Java:** check https://jdk.java.net/27 around the third Tuesday of each month, when Oracle publishes security fixes. For a new build, change its address and SHA-256 in step 4 of this runbook, set them on the Settings page or with that step's command, and restart `velocity-1` and `smp-1`.
- **Chunkfleet:** move the submodule to a newer commit ([README](../README.md#build)), run `make` in `chunkfleet/`, and install the new programs as Chunkfleet's install guide says under [upgrades](https://github.com/FF0E/chunkfleet/blob/main/docs/install.md#upgrades).
