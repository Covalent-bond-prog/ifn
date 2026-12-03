---
navigation:
  title: Universal Sequence Assembler
  icon: ifn:sequence_universal
  parent: index.md
  position: 14
item_ids:
  - ifn:sequence_universal
---

# Universal Sequence Assembler

With Mekanism installed, join **1 to 32 Universal Assembly Units**. Each unit supplies one logical face and uses one channel. The five-block bend shown below has five channels, five logical faces and one shared IP.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../assets/assemblies/universal_1.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/universal_2.snbt" pos="0 1 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

## Build a five-face assembler

1. Place three units in a horizontal line.
2. Attach a fourth to the side of the end unit to form a bend.
3. Place the fifth unit on top of the fourth.

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/universal_1.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="2 0 1" max="3 1 2" thickness="0.035">
    Place the fifth unit directly above this block.
  </BoxAnnotation>
</GameScene>

Units can extend vertically or horizontally and must touch face to face. Groups touching only at edges or corners form independently. Adding a 33rd connected unit invalidates the structure. Leave a gap to keep separate machines.

## Connect to the factory

Fit the whole group inside the [floor's work area](floor.md) and touch a connected factory cable to one unit. Right-click any unit to open the shared interface. The IP identifies the entire machine. Each additional unit needs another local channel.

As with the [Overload Matrix](overload_matrix.md), use LoomScript's `std/sequence` library. After resizing, check `sq.faces(machine)` (with the alias `sq`) before inserting or extracting at a recipe face.

With Mekanism installed, make the units in a Fluix assembler. Modpacks provide Universal processing recipes through data packs or KubeJS.

Each unit adds one parallel recipe. If you shrink the structure below an active batch size, restore enough units before continuing that batch.
