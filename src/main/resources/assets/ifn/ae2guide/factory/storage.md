---
navigation:
  title: Data Disks and Working Memory
  icon: ifn:factory_disk_1k
  parent: ifn:index.md
  position: 15
item_ids:
  - ifn:factory_disk_housing
  - ifn:factory_disk_1k
  - ifn:factory_disk_component_1k
  - ifn:factory_disk_4k
  - ifn:factory_disk_component_4k
  - ifn:factory_disk_16k
  - ifn:factory_disk_component_16k
  - ifn:factory_disk_64k
  - ifn:factory_disk_component_64k
  - ifn:factory_disk_256k
  - ifn:factory_disk_component_256k
  - ifn:factory_disk_1m
  - ifn:factory_disk_component_1m
  - ifn:memory_card_1k
  - ifn:memory_card_4k
  - ifn:memory_card_16k
  - ifn:memory_card_64k
  - ifn:memory_card_256k
  - ifn:memory_block
---

# Data Disks and Working Memory

## Make a disk for the drive

Craft a housing and a 1K or 4K component, then combine them in a shapeless recipe. Basic assembly offers cheaper housing and starter components. The 16K and 64K components and disks require Certus, while 256K and 1M require Fluix. Each higher component uses three of the previous tier. To assemble a disk, insert its component at β, fit the housing at α and collect at α. See [Survival Progression](production.md) for ingredients.

Sneak-use an uninitialized empty disk to recover its housing and original component. An initialized volume keeps its identity and files. Prepare a new disk for expansion and keep the original for later use.

## Boot disks, data disks and memory cards

In a formed factory, insert the boot disk in drive slot A and the data disk in B. A mounts at `/os` and B at `/data`. Returning the original disk in the same world restores its files. Run `ls /os` and `ls /data` in LoomShell to check both volumes.

Install **Factory Memory Cards** in the separate memory slot. A 1K card provides 1024 bytes. The kernel and services reserve 640 bytes. Longer jobs need more memory. In the shell, try `print vm.alloc("buf", 16)`, then `print vm.free("buf")`. The Factory Memory Block does not fit in a card slot.

To make your first card, follow the [memory card walkthrough](../loom/card.md) for face assignments and a complete script.
