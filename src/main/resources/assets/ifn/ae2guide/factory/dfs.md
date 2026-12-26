---
navigation:
  title: Distributed File Storage Server Controller
  icon: ifn:dfs_controller
  parent: ifn:index.md
  position: 18
item_ids:
  - ifn:dfs_controller
---

# Distributed File Storage Server Controller

<BlockImage id="ifn:dfs_controller" scale="4" />

Each controller stores a private set of text files for one [factory LAN](lan.md). You can use one to pass a short production report between two scripts. This prototype runs in `local` mode. Two controllers have independent files, even if both use the same filename. The prototype has no automatic replication or cross-factory access.

## Save a shift report

Place a controller beside a connected factory cable inside the factory. It uses one local channel and a DHCP lease. Right-click with an empty hand or run `devices` to find its address. As root, replace the example address with your own in these [MPM commands](../loom/mpm.md).

<ifn:CodeBlock label="LoomShell">

```text
dfs.status 192.168.0.7
dfs.write 192.168.0.7 /shift.txt "Line A ready"
dfs.list 192.168.0.7
dfs.read 192.168.0.7 /shift.txt
```

</ifn:CodeBlock>

The write returns the new file size in bytes. Reading the file returns `Line A ready`. To delete it, run `dfs.remove 192.168.0.7 /shift.txt`. Writing and deleting require root. Anyone with access to this factory shell can read these files.

## Capacity and relocation

Each node holds up to **32 files** totaling **16 KiB**. Each file holds at most **4 KiB** of UTF-8 text. A rejected overwrite leaves the old file intact. Use a slash followed by 1–64 letters, digits, hyphens, underscores or dots. The first character after the slash cannot be a dot. Paths are case-sensitive and have one level.

Run `mpm info dfs` for costs and functions. `dfs.capacity` and `dfs.used` report bytes. The world saves the files with the block. When mined normally, the dropped item carries the files and the UUID shown by `dfs.id`. After placing it again, check its new address before running scripts.

## Recipe

<RecipesFor id="ifn:dfs_controller" />
