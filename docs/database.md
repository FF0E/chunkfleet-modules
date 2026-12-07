# The database

MariaDB is the network's one database, for LuckPerms and LibertyBans. It runs no Minecraft server, so it has no blueprint: it stays a plain system service, set up with this runbook, with a drop in that gives it limits like the servers' own units. Deploy it before the network: Velocity and the SMP log in to it at their start, and while it is down nobody can join. With the whole network on one machine, as the [deploy runbook](deploy.md) sets it up, MariaDB runs on that machine and stays on 127.0.0.1. On a machine of its own, it listens on its private address. Steps marked **(untested)** have not been run anywhere.

Official docs: [MariaDB](https://mariadb.com/docs/server/) (server options, CREATE USER, GRANT) and [systemd.resource-control](https://www.freedesktop.org/software/systemd/man/latest/systemd.resource-control.html) (the drop in's limits).

## What runs there

- **Software:** MariaDB 11.8 from Debian 13 (package `mariadb-server`), updated with the system.
- **Port:** 3306, on 127.0.0.1 when the network runs on one machine. On a machine of its own, on its private address only, and the firewall admits it only from the machines that run Velocity and the Paper or Purpur servers.
- **Databases:** `luckperms` for LuckPerms on the proxy and the SMP, and `libertybans` for LibertyBans on the proxy.
- **Users:** one per component, named after it, and allowed in only from the machines that run it and only to the databases its plugins use: `velocity` (both databases) and `smp` (`luckperms`). Each component keeps its user and password in its secret settings `db-user` and `db-password`, so instances that come and go share their component's login.
- **Changes from Debian's defaults:** the drop in with its limits; on a machine of its own, the listening address; on a machine with 1 GB of RAM, a small buffer pool and small caches.

## Before you start

- A Debian 13 x86-64 machine with SSH access as root or as a user with sudo. The commands use `sudo`; as root, leave it out.
- With the whole network on one machine, that is the machine of the [deploy runbook](deploy.md). Follow steps 1, 2 and 5 below, skip steps 3, 4 and 6, and use 127.0.0.1 for every address.
- For a database machine of its own, its private address and those of the machines that use it. Below, `10.0.0.5` stands for the database machine, and `10.0.0.2` and `10.0.0.4` for the machines that run Velocity and the SMP. 2 GB of RAM is ample at our size.

## 1. Install MariaDB

```bash
sudo apt update
sudo apt install mariadb-server
```

Debian starts MariaDB at once and at every boot. It listens only on 127.0.0.1, and its root user logs in only through `sudo mariadb`, without a password.

## 2. Limits

A drop in for MariaDB's unit, as for the servers' units ([Chunkfleet's architecture, section 7](https://github.com/FF0E/chunkfleet/blob/main/docs/architecture.md#7-isolation-and-resources)): a memory limit, a high CPU weight, so a busy machine favours the database as it favours Velocity and the lobby, and protection when the whole machine runs out of memory, so the kernel ends games and the panel before it.

```bash
sudo mkdir -p /etc/systemd/system/mariadb.service.d
printf '[Service]\nMemoryMax=512M\nCPUWeight=1000\nOOMScoreAdjust=-600\n' | sudo tee /etc/systemd/system/mariadb.service.d/chunkfleet.conf
sudo systemctl daemon-reload
sudo systemctl restart mariadb
systemctl show mariadb -p MemoryMax -p CPUWeight -p OOMScoreAdjust
```

The last line must show `MemoryMax=536870912`, `CPUWeight=1000` and `OOMScoreAdjust=-600`.

**On a machine with 1 GB of RAM** ([Chunkfleet's architecture, section 9](https://github.com/FF0E/chunkfleet/blob/main/docs/architecture.md#9-deployment-shapes)), also give MariaDB a small buffer pool, its cache of table data, 32 MB instead of 128 MB, and 8 MB instead of 128 MB each for the caches of two table formats our plugins do not use, Aria and MyISAM:

```bash
printf '[mysqld]\ninnodb_buffer_pool_size = 32M\naria_pagecache_buffer_size = 8M\nkey_buffer_size = 8M\n' | sudo tee /etc/mysql/mariadb.conf.d/60-small.cnf
sudo systemctl restart mariadb
sudo mariadb -e 'SELECT @@innodb_buffer_pool_size, @@aria_pagecache_buffer_size, @@key_buffer_size'
```

The last line must show `33554432`, `8388608` and `8388608`. In a test VM, MariaDB then held about 100 MB with Velocity's LuckPerms and LibertyBans connected, 73 MB of it its own, against 128 MB with the small buffer pool alone.

## 3. Listen on the private address (untested)

Only for a database machine of its own. Debian's `/etc/mysql/mariadb.conf.d/50-server.cnf` sets `bind-address = 127.0.0.1`. A file that sorts after it overrides that and survives package upgrades:

```bash
printf '[mysqld]\nbind-address = 10.0.0.5\n' | sudo tee /etc/mysql/mariadb.conf.d/60-private-address.cnf
sudo systemctl restart mariadb
sudo ss -ltn | grep 3306
```

The last line must show `10.0.0.5:3306`, not `127.0.0.1:3306` or `0.0.0.0:3306`. Check it again after the first reboot, because MariaDB cannot listen on an address that is not up yet when it starts.

## 4. Firewall (untested)

Only for a database machine of its own. Port 3306 is open only to the proxy and the SMP:

```bash
sudo apt install ufw
sudo ufw allow OpenSSH
sudo ufw allow from 10.0.0.2 to any port 3306 proto tcp
sudo ufw allow from 10.0.0.4 to any port 3306 proto tcp
sudo ufw enable
```

Allow OpenSSH before enabling ufw, or you lock yourself out. The lobby and other Pumpkin machines get no rule, because they never use the database. Each new Paper or Purpur machine that runs LuckPerms gets a line like the SMP's, and a user as in step 5.

## 5. Databases and users

One database per plugin and one user per component. Each user may connect only from the machines that run its component, and only to the databases its plugins use. Passwords are letters and digits only, because the panel writes them into the plugins' config files as they are.

Create the two databases:

```bash
sudo mariadb -e 'CREATE DATABASE luckperms; CREATE DATABASE libertybans;'
```

For the proxy's component, `velocity`, make a password, create the user with it, and show the password:

```bash
P=$(tr -dc A-Za-z0-9 </dev/urandom | head -c 32)
sudo mariadb <<EOF
CREATE USER 'velocity'@'10.0.0.2' IDENTIFIED BY '$P';
GRANT ALL PRIVILEGES ON luckperms.* TO 'velocity'@'10.0.0.2';
GRANT ALL PRIVILEGES ON libertybans.* TO 'velocity'@'10.0.0.2';
EOF
echo "$P"
```

Copy the password now, since MariaDB keeps only a hash of it. It goes into the `db-password` setting of the `velocity` component, as in [step 4 of the deploy runbook](deploy.md#4-the-networks-settings-the-blueprints-and-the-components), and `db-user` keeps its default, the component's name.

For the SMP's component, `smp`, do the same with its own password and only the LuckPerms database. It goes into the `db-password` setting of the `smp` component.

```bash
P=$(tr -dc A-Za-z0-9 </dev/urandom | head -c 32)
sudo mariadb <<EOF
CREATE USER 'smp'@'10.0.0.4' IDENTIFIED BY '$P';
GRANT ALL PRIVILEGES ON luckperms.* TO 'smp'@'10.0.0.4';
EOF
echo "$P"
unset P
```

When a component may run on several machines, give the same user and password a `CREATE USER` and `GRANT` for each machine's address, or one for a pattern that covers the private network, such as `'velocity'@'10.0.0.%'`.

To change a password later, run the same lines with `ALTER USER` instead of `CREATE USER` and without the `GRANT` lines, then put the new password in the component's `db-password` setting and restart its instances. To remove a component's user, for example after a test: `sudo mariadb -e "DROP USER 'smp'@'10.0.0.4';"`.

## 6. Test

On a database machine of its own, each line prints `open` or `closed` **(untested)**:

```bash
# on the machines that run Velocity and the SMP: must print open
timeout 3 bash -c '</dev/tcp/10.0.0.5/3306' && echo open || echo closed
# on your computer: must print closed
timeout 3 bash -c '</dev/tcp/DB_PUBLIC_ADDRESS/3306' && echo open || echo closed
```

The full test is Velocity and the SMP starting: [step 4 of the deploy runbook](deploy.md#4-the-networks-settings-the-blueprints-and-the-components) says what to look for.

## Upgrades and backups

MariaDB gets its security updates from Debian with the rest of the system (`sudo apt upgrade`); nothing is pinned here. The drop in and the small buffer pool live in their own files, so upgrades keep them. Backups of the database are not set up yet.
