---
navigation:
  title: MPM Package Management
  icon: ifn:program_data
  parent: ifn:index.md
  position: 24
---

# MPM Package Management

MPM stands for **MOD Package Manager**. Its name may remind you of npm. In a factory it manages mod tools and LoomScript libraries. LoomOS ships with built-in integrations, and mod or modpack authors can provide more. The terminal lists the packages registered when the server started.

## Package index, tools and libraries

Run `mpm index` in a local or SSH shell. Numbers follow the sorted package IDs for this server. Inspect version, functions, access and compute costs with `mpm info @1`. List executables with `mpm tools`. Use `mpm import @1` to print a stable declaration for a saved script. Tools appear under `/os/bin` and their libraries under `/os/lib/mpm`.

## Environment variables

Use `env` to list variables and `env get NAME` to read one. Root can persist custom variables with `env set NAME value` and remove them with `env unset NAME`. Names are case-sensitive. Try `$MPM index` to call the built-in executable by variable, or `import "@1" as reactor;` to use the current index interactively.

## Save a shift report as HTML

The `html` library creates text you can save. Connect a [file storage controller](../factory/dfs.md) to the local factory cable. Use `devices` to find its address, replace the IP below and run the script as root.

<ifn:CodeBlock label="LoomScript">

```ls
import "/os/lib/mpm/html.mpm" as html;
import "/os/lib/mpm/dfs.mpm" as dfs;
let ip = "192.168.0.7";
let body = html.heading("A & B") + html.paragraph("OK");
dfs.write(ip, "/shift.html", html.page("Shift", body));
print dfs.read(ip, "/shift.html");
```

</ifn:CodeBlock>

The heading escapes `&` as `&amp;`. Use `paragraph`, `header` and `cell` for other escaped text. Pass cells to `row` and rows to `table`. The `page` function accepts supported fragments only. It does not run scripts or open a browser. HTML results can occupy up to 8 KiB. A single DFS file holds up to 4 KiB.

## Keep versions of a script

Save a file named `demo.ls` in `/jobs`, then run these commands as root. Initialize each directory only once.

<ifn:CodeBlock label="LoomShell">

```text
git.init /jobs
git.commit /jobs/demo.ls "Before shift change"
git.status /jobs/demo.ls
git.log /jobs
git.show /jobs/demo.ls HEAD
```

</ifn:CodeBlock>

After another edit and commit, use `git.show /jobs/demo.ls HEAD~1` to view the previous revision. Use `git.restore /jobs/demo.ls HEAD~1` to restore it. Restore refuses to overwrite changes that have never been saved in history. Each commit records one file. The directory’s `.loomgit` file uses space on that disk, up to 32 commits or 16 KiB. `git.export /jobs` returns a Git fast-import stream. Use a script for long results because the shell clips the display. History is local.

## Read devices from other mods

These queries are read-only and cost 4 CU each. With the matching mod installed, run `mpm info package_name` for details. Replace each IP with an address from `devices`.

- Modular Routers provides `modular_routers.count 192.168.0.8` for the buffer count, `modules` for installed modules and `interval` for the cycle length.
- Apothic Spawners provides `apoth_spawner.entity 192.168.0.9` for the next mob and `apoth_spawner.stat 192.168.0.9 spawn_count` for the spawn count.
- Hostile Neural Networks provides `hostile_neural.runtime 192.168.0.10` for remaining simulation ticks or elapsed fabrication ticks. `hostile_neural.item 192.168.0.10 0` reads the first visible slot.
- The experimental Thermal Expansion adapter reads exposed ports on a specific side. Try `thermal.energy 192.168.0.11 north` for energy or `thermal.amount 192.168.0.11 north 0` for the first tank.

## Control machine ports

Connect a factory cable to the device, then run `devices`. For a multiblock machine use its actual input or output block. Query the port using a world direction such as `up`, `down` or `north`. The cable and the port you inspect can be on different faces. A query costs 4 CU. Changing a setting requires root and 16 CU.

<ifn:WithMod id="immersiveengineering">

### Immersive Engineering

Use `immersive_engineering` to read a capacitor and switch an output face. The example leaves the top face available for charging and sends power through the east face.

<ifn:CodeBlock label="LoomShell">

```text
immersive_engineering.set_side 192.168.0.12 up input
immersive_engineering.energy 192.168.0.12 up
immersive_engineering.set_side 192.168.0.12 east output
immersive_engineering.side 192.168.0.12 east
```

</ifn:CodeBlock>

`set_side` accepts `input`, `output` or `none`. Repeating a command leaves the selected setting in place. LV, MV and HV capacitors support all six directions. Wooden and metal barrels support only `up` and `down`. Try `immersive_engineering.amount 192.168.0.13 up 0` to read the first tank in mB. Use `slots`, `item` and `count` on crates or on exposed machine inventories.

</ifn:WithMod>

<ifn:WithMod id="oritech">

### Oritech

For a machine with several input slots, choose `fill_left_to_right`, `fill_evenly` or `sided`. The following script balances incoming items on an assembler and checks the recipe progress.

<ifn:CodeBlock label="LoomScript">

```ls
import "/os/lib/mpm/oritech.mpm" as ori;
let ip = "192.168.0.14";
print ori.inputs(ip);
print ori.set_input(ip, "fill_evenly");
print ori.progress(ip);
```

</ifn:CodeBlock>

`input` reads the current mode. A single-input pulverizer returns `E_SINGLE_INPUT` on a mode change. A progress value of 7500 means 75 percent. The `active` query follows Oritech’s recent work indicator. Use `oritech.count 192.168.0.14 up 0` to watch the first exposed slot. Port indices start at zero. `E_NO_PORT` means that the chosen face exposes no matching resource handler.

</ifn:WithMod>

<ifn:WithMod id="mekanismgenerators">

## Built-in Mekanism fission reactor package

Use the built-in `mek_fission` package directly. Run `mpm info mek_fission` to inspect its registered operations.

With Mekanism Generators installed, connect factory cable to a formed fission reactor port or logic adapter. Run `devices` to find its local IP. As root, replace the placeholder on the first line with the port address. In the example, 600 is the target in kelvin and 1 is the burn ceiling in mB/t. Choose values for your machine.

<ifn:CodeBlock label="LoomShell">

```text
env set REACTOR <port-IP>
mek_fission.target $REACTOR 600 1
mek_fission.start $REACTOR
mek_fission.temperature $REACTOR
```

</ifn:CodeBlock>

The target is in kelvin and the burn ceiling in mB/t. Every 10 ticks the controller reduces the burn limit across the last 25 K before the target, reaching zero at the target. Actual temperature depends on fuel, cooling and residual heat. Use `stop` to scram or `manual` to release control and restore the previous burn limit. Temperature control never starts the reactor. The setpoint is saved in the world and takes effect while the selected port is loaded. Read operations cost 4 CU. Changes cost 16 CU and require root. Standalone scripts use the same functions.

<ifn:CodeBlock label="LoomScript">

```ls
import "std/env" as env;
import "/os/lib/mpm/mek_fission.mpm" as reactor;
let ip = env.get("REACTOR");
print reactor.temperature(ip);
print reactor.active(ip);
```

</ifn:CodeBlock>

</ifn:WithMod>
