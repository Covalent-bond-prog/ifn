---
navigation:
  title: LoomOS
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 21
---

# LoomOS

## Start from the panel

Install the boot disk in A, the data disk in B and the memory cards in the memory slot. Right-click a formed controller panel. On first use the owner runs `passwd` and enters a new password at the separate prompt. Use `help` for commands, Tab to complete names and paths, and Up to recall the last command.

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

1. Open `nano /data/test.loom` and enter the complete program from [Part I](language.md). The editor highlights strings, numbers and keywords. Tab completes library names, functions and item IDs.
2. Press **Ctrl+S**, check that the save succeeded, then **Ctrl+X** to exit. Verify with `cat /data/test.loom`.
3. Run `run /data/test.loom publish`. Correct compiler errors at the reported lines and publish again after editing. You can also publish `run /os/lib/sequence.loom publish`. Both examples export the same product, so publish one.
4. Preview the plan with `plan minecraft:lightning_rod 1`. Request one rod in an ME terminal, confirm and follow it with `orders`. Use `unpublish /data/test.loom` to withdraw that file's entry for new orders.

## Operation, diagnostics and recovery

- `compute` lists sources. Default priority is main-network pool, Neo ECO computing subsystem, Quantum Computer, then AE2 Crafting CPU. Edit `priority` in `/os/etc/compute.json` using `pool`, `neoeco`, `quantum` and `ae2`. Setting `fallback` to false tries only the first entry.
- `resources quartz` searches main-network inventory. `devices` lists local machines and `inspect IP east` checks the east face. Use `dmesg` for recent session messages and `cancel` to cancel interactive waiting or planning.
- `orders` shows order UUIDs and factory buffers. For a missing product, check the machine output first. After a successful callback, hold a matching product and run `deliver UUID` to supply it. `recover UUID` ends this factory's order and retrieves the remaining buffered items. Check the machine for ingredients it already received.
- See [Wireless Terminal](../factory/wireless.md) for remote access and [Energy Hatches](../factory/power.md) for power commands.

## Keyboard controls

With an empty command line, the right panel shows shortcuts. Type `c` to see matches such as `cancel`, `cat`, `cd` and `compute` with descriptions. Click a suggestion or press **Alt+its number** to insert it. Press **Enter** to execute. **Tab** accepts the current suggestion. **Ctrl+Space** opens completion, Up/Down selects, and **Enter** accepts. This works in narrow windows too. In nano, suggestions include identifiers, declarations and imported libraries.

**Ctrl+F** searches output or the document. **Enter / Shift+Enter** moves to the next or previous match, wrapping at the end. **Ctrl+H** replaces text in the current command or document. **Tab** switches to replacement text. **Enter** replaces one match at a time. Leave the replacement blank to delete matches. **Esc** closes the bar.

Both editors support **Ctrl+A** to select all, **Ctrl+C** to copy a selection and **Ctrl+V** to paste. In nano, **Ctrl+X** cuts selected text or exits with no selection. **Ctrl+S** saves. On an empty selection in the command line, **Ctrl+C** cancels the current request.

## Resume a session

Reopening the same factory's local LoomShell restores your directory, output, last command, unfinished input and scroll position. Nano also restores its draft and cursor. The world saves the session across game restarts. Press **Ctrl+S** to write a draft to disk. Saving checks the original file in case a disk was swapped or another terminal edited it.

SSH pages last for the current login. Reopening the wireless terminal resumes the session. Type `exit` or leave the game to end it. Closing a password prompt cancels password entry.
