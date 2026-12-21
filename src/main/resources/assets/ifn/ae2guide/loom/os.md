---
navigation:
  title: LoomOS
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 21
---

# LoomOS

LoomOS runs on the [factory controller](../factory/controller.md). LoomShell is the command interface you see at a local panel or on a connected wireless terminal. Enter commands there to inspect a machine, open a file or check a job. For a repeatable process, save a script with nano and ask the system to run it.

## Start from the panel

Supply FE to the input hatch, insert the boot disk in A and install at least one 1K factory memory card. A data disk in B is optional. Right-click a formed controller panel. On first use the owner runs `passwd` and enters a new password at the separate prompt. Use `help` for commands, Tab to complete names and paths, and Up to recall the last command.

## Run an executable

Type `kernel` to check for `READY`. Try `check /os/lib/hello.ls`, then `lsc /os/lib/hello.ls -o /bin/hello.exl` as root. Check the returned job number with `ps`. When compilation finishes, type `hello` or `run /bin/hello`. The sample prints `12`. Installed commands are looked up in `/os/bin` then `/bin`. Use `/home` for your scripts.

With K0, `run` on LS source costs 2 CU per user instruction. EXL costs 1 CU. Loading, kernel work and device calls have separate costs. Use `legacy` for scripts that depend on dynamic objects or callback RPC. Run `.js` and `.sfm` files with `run` or their `js` and `sfm` commands. Use `pause 3`, `resume 3` and `send 3 hello` to control job 3 and answer a waiting input request.

## Manage services

`service list` shows startup settings and current state. The owner can register a saved script with `service enable line /home/line.sfm` and start it immediately with `service start line`. Use `restart`, `stop`, `disable` or `remove` to restart, stop, turn off automatic startup or unregister it. Automatic startup requires the original factory, boot volume and owner. Services start from the beginning after a cold boot.

`network`, `storage` and `sshd` start by default. Stopping storage takes disk B and file services offline. To share a page, save `/home/index.html`, run `service start httpd`, then `request localhost httpd get /`. Enable `gitd` or `dfsd` only when you intend to share repository history or files. These read-only services use the in-game network. For another factory, grant a specific method with `firewall allow <factory-uuid> httpd 1 get`. Revoke it with `firewall deny` and the same arguments.

## Boot checks and minimal maintenance mode

Both panels share one Loom L100. It supplies **2 CU/t** exclusively to this factory's scripts, ME orders and interactive calls. The selected external source adds capacity. Local computation continues if the pool drops out. Network operations still require a connection. Use `cpuinfo` for totals and `compute` for sources and usage.

A powered factory that cannot boot shows **Maintenance** and a `[ROM]` prompt. Type `help` for available commands. Use `meminfo`, `devices`, `ping` and read-only `power`. Existing permissions still apply to `ls` and `cat` on mounted volumes. Editing, starting jobs and publishing patterns are disabled. Boot retries automatically after repairs. Use `reboot` to repeat the checks manually.

| Code | Action |
| --- | --- |
| IFN-1001 | Halted. Check idle demand with `power` and supply FE to the input hatch. |
| IFN-1101 | Add a card to the onboard 1 KiB to reach the 2 KiB minimum. |
| IFN-1201 | Insert a factory disk into the first drive slot, A. |
| IFN-1202 to 1204 | Check the volume, kernel or duplicate IDs. Back up before restoring. |
| IFN-1303 | Onboard only. Check pool admission, channels and priority. |

Type `err IFN-1101` or `err 1101` for a remedy, or `err` for all codes. Removing RAM keeps older jobs that still fit. A halt or maintenance stop ends standalone jobs. Restart them manually. Accepted ME orders retain buffered items and resume with the original disks and network, sufficient memory and power.

## Read the prompt

The prompt shows the player, login location and working directory. In `Alex(root)@local:/data $`, Alex is the factory owner working locally in `/data`. Other local users see their own names. A disconnected wireless terminal shows `Alex@wireless $`. SSH replaces the location with the router's IP. Each echoed command keeps the prompt it was submitted under. Password entry is hidden.

Press **Enter** to run a command. Command names ignore case, so `LS` and `ls` both list files. Filenames, LoomScript identifiers and passwords are case-sensitive.

Use `cd /data`, `pwd` and `ls` to enter the data volume, display your location and list the directory. Here `nano card.loom` edits `/data/card.loom`. Use `cd ..` for the parent or `cd /` for root. Each player has a working directory. Reopening the wireless terminal during an SSH login restores it.

| Path | Contents and checks |
| --- | --- |
| `/os/kernel`, `/os/rc.loom` | Kernel notes and startup source on the boot disk. Run `cat /os/kernel` to check disk A. |
| `/os/etc` | `compute.json` stores compute preferences alongside DHCP and routing configuration files. Run `ls /os/etc` to list them. |
| `/os/lib`, `/os/help` | System examples and help. Read a complete sequence with `cat /os/lib/sequence.loom`. |
| `/data` | Root of disk B for your own files. If the volume is missing, check the second drive slot. |
| `/tmp`, `/jobs` | System directories. Use `orders` for live orders. |

## Write, save and publish

Run standalone scripts with `run PATH`. Try `run /os/lib/hello.ls`, then `ps` for the job list and `ps 1` for job 1's output. `top` refreshes every second. Exit with `q` or Ctrl+C. Use `kill 1` to stop job 1 and `deps PATH` to list dependencies. Jobs continue after closing the terminal and stop when the factory unloads or the server restarts.

As root, use `nano <path>` to open or create a file. Press **Ctrl+S** to save and use `cat <path>` to check it after leaving the editor. `run <path>` starts a standalone job. Use the job number it prints with `ps <job>` to read its output. For a file declaring an ME pattern, use `run <path> publish`. This registers an orderable target. Processing begins when ME dispatches the order. Publish again after editing. See [factory patterns](card.md) for a complete file and how to withdraw it.

## Operation, diagnostics and recovery

- `compute` lists sources. Default priority is main-network pool, Neo ECO computing subsystem, Quantum Computer, then AE2 Crafting CPU. Edit `priority` in `/os/etc/compute.json` using `pool`, `neoeco`, `quantum` and `ae2`. Setting `fallback` to false tries only the first entry.
- `resources quartz` searches main-network inventory. `devices` lists local machines and `inspect IP east` checks the east face. Use `dmesg` for recent session messages and `cancel` to cancel interactive waiting or planning.
- `orders` shows order UUIDs and factory buffers. For a missing product, check the machine output first. After a successful callback, hold a matching product and run `deliver UUID` to supply it. `recover UUID` ends this factory's order and retrieves the remaining buffered items. Check the machine for ingredients it already received.
- See [Wireless Terminal](../factory/wireless.md) for remote access and [Energy Hatches](../factory/power.md) for power commands.

## Network and extension commands

`resolve <name>` queries an A record. `ping <address-or-name>` checks reachability. Use `route list` for next hops, `firewall list` for methods this factory allows and `tunnel list` for saved remote services. See [cross-factory communication](network.md) for arguments and permissions at each end.

`mpm index` lists packages discovered in this session, `mpm tools` lists executables and `env` shows environment variables. Available machine commands depend on the modpack. Use `mpm info <package-or-index>` to inspect the local registration. See [MPM package management](mpm.md).

## Keyboard controls

With an empty command line, the right panel shows shortcuts. Type `c` to see matches such as `cancel`, `cat`, `cd` and `compute` with descriptions. Click a suggestion or press **Alt+its number** to insert it. Press **Enter** to execute. **Tab** accepts the current suggestion. **Ctrl+Space** opens completion, Up/Down selects, and **Enter** accepts. This works in narrow windows too. In nano, suggestions include identifiers, declarations and imported libraries.

**Ctrl+F** searches output or the document. **Enter / Shift+Enter** moves to the next or previous match, wrapping at the end. **Ctrl+H** replaces text in the current command or document. **Tab** switches to replacement text. **Enter** replaces one match at a time. Leave the replacement blank to delete matches. **Esc** closes the bar.

Both editors support **Ctrl+A** to select all, **Ctrl+C** to copy a selection and **Ctrl+V** to paste. In nano, **Ctrl+X** cuts selected text or exits with no selection. **Ctrl+S** saves. On an empty selection in the command line, **Ctrl+C** cancels the current request.

## Resume a session

Reopening the same factory's local LoomShell restores your directory, output, last command, unfinished input and scroll position. Nano also restores its draft and cursor. The world saves the session across game restarts. Press **Ctrl+S** to write a draft to disk. Saving checks the original file in case a disk was swapped or another terminal edited it.

SSH pages last for the current login. Reopening the wireless terminal resumes the session. Type `exit` or leave the game to end it. Closing a password prompt cancels password entry.

## Restore factory settings

At the factory's local terminal, the owner can run `factory-reset` to review the scope and then `factory-reset --confirm` to proceed. This erases custom files and settings on A and restores the ROM system files. Save production scripts you want to keep to `/data` on B first. The data disk, inventories and stored energy are preserved.

Resetting stops this factory's scripts and SSH sessions, clears local terminal drafts, published patterns, software routes, firewall rules and tunnels, and restores the default power policy. Use `orders` to check outstanding ME orders and deliver or recover their materials before retrying. After reset, run `passwd` locally to set a new root password.
