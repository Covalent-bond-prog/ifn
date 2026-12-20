---
navigation:
  title: Factory Data Storage Cells and Working Memory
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

# Factory Data Storage Cells and Working Memory

Two capacities matter to a program. Its source file occupies space on a data cell in the drive. Its variables and temporary data occupy working memory on cards in the memory slot. A missing volume points to the drive, while a failed memory allocation calls for checking the available RAM.

## Make a disk for the drive

<Row>
  <ItemImage id="ifn:factory_disk_component_1k" scale="2" />
  <ItemImage id="ifn:factory_disk_housing" scale="2" />
  <ItemImage id="ifn:factory_disk_1k" scale="2" />
</Row>

Combine a **1k ME Factory Data Storage Component** and an **ME Factory Data Cell Housing** in a shapeless recipe to make a **1k ME Factory Data Storage Cell**. The 4k tier also supports crafting-table assembly. Basic assembly offers cheaper housing and starter components. The 16K and 64K components and disks require Certus, while 256K and 1M require Fluix. Each higher component uses three of the previous tier. To assemble a disk, insert its component at β, fit the housing at α and collect at α. See [Survival Progression](production.md) for ingredients.

Sneak-use an uninitialized empty disk to recover its housing and original component. An initialized volume keeps its identity and files. Prepare a new disk for expansion and keep the original for later use.

## Boot disks, data disks and memory cards

In a formed factory, insert the boot disk in drive slot A and the data disk in B. A mounts at `/os` and B at `/data`. Returning the original disk in the same world restores its files. Run `ls /os` and `ls /data` in LoomShell to check both volumes.

Each memory slot includes 1 KiB of onboard RAM and four expansion slots. Only expansion cards add item and fluid I/O. Install at least one 1K card for a total of 2048 bytes. The kernel and services reserve 640 bytes, leaving 1408 bytes before jobs and shell allocations. Check current reservations with `meminfo`. Longer jobs need more memory. In the shell, try `print vm.alloc("buf", 16)`, then `print vm.free("buf")`. The Factory Memory Block does not fit in a card slot.

To make memory cards orderable at an ME terminal, see [publishing a factory recipe](../loom/card.md).

## 1K data cell and memory card recipes

<RecipesFor id="ifn:factory_disk_housing" />

<RecipesFor id="ifn:factory_disk_component_1k" />

<RecipesFor id="ifn:factory_disk_1k" />

<RecipesFor id="ifn:memory_card_1k" />
