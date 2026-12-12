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

```js
import "std/env" as env;
import "/os/lib/mpm/mek_fission.mpm" as reactor;
let ip = env.get("REACTOR");
print reactor.temperature(ip);
print reactor.active(ip);
```

</ifn:CodeBlock>

</ifn:WithMod>
