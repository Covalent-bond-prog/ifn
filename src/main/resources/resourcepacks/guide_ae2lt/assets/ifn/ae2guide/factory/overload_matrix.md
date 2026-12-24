---
navigation:
  title: Overload Sequence Assembly Matrix
  icon: ifn:sequence_overload
  parent: ifn:index.md
  position: 13
item_ids:
  - ifn:sequence_overload
  - ifn:sequence_frame
  - ifn:sequence_pigmee
  - ifn:sequence_supply
---

# Overload Sequence Assembly Matrix

The matrix offers **36 logical faces**. Scripts select these by number, independently of which casing faces east. The matrix can assemble an [overloaded wireless root](../network/overload.md). Only the root recipe consumes the matrix. The installed collapse module drops with the product. Modpacks can supply additional recipes.

With AE2 Lightning Tech (`ae2lt`) installed, gather **14 Overload Assembly Blocks, 12 Overload Supply Units and 1 Overload Assembly Core** for a **3×3×3** matrix. Drag each model to rotate it.

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_1.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/overload_2.snbt" pos="0 1 0" />
  <ImportStructure src="../assets/assemblies/overload_3.snbt" pos="0 2 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

## Bottom and top

Place assembly blocks at all four corners and the center. Fill the midpoints of the four edges with supply units. Each layer takes five assembly blocks and four supply units.

| Left | Center | Right |
|---|---|---|
| Assembly | Supply | Assembly |
| Supply | Assembly | Supply |
| Assembly | Supply | Assembly |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_1.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="2 1 2" thickness="0.035">
    The center of the bottom layer supports the controller. Use an assembly block here.
  </BoxAnnotation>
</GameScene>

## Middle

Place the controller in the center. Surround its four horizontal faces with assembly blocks, fill the corners with supply units and repeat the bottom pattern on top.

| Left | Center | Right |
|---|---|---|
| Supply | Assembly | Supply |
| Assembly | Controller | Assembly |
| Supply | Assembly | Supply |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_2.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="2 1 2" thickness="0.035">
    The controller at the center owns the IP that DHCP assigns to this matrix.
  </BoxAnnotation>
</GameScene>

## Connect and operate the matrix

Fit every block inside the [factory floor's work area](floor.md). Touch a connected factory cable to an outer block. The matrix uses **27 channels and one IP**. Right-click its shell to open the controller. If it fails to form, check the four supply units at the corners of the middle layer.

The matrix exposes **36 fixed logical faces** to scripts. Import `"std/sequence" as sq`, bind the matrix and call `sq.faces(machine)`. Follow the modpack recipe with `sq.put`, then collect the result from the specified face with `sq.take`. Hoppers and item pipes cannot access these faces.

## Lightning drive

Put a lightning cell in an ME drive on the same grid as the matrix. Inside a factory, connect both to the same internal cable grid. Keep the AE grid online. Each complete feed draws **one high-voltage bolt** and final assembly draws **three more**. The panel shows the outstanding charge during a shortage. The next feed can start while the arcs are still visible.

One charge covers a whole parallel batch. While idle, insert one Lightning Collapse Matrix on the right to use the same quantities of **extreme-high-voltage lightning** and multiply capacity by 20. Base capacity increases from 16 to 320. With four additional lanes from a sequence workshop, the cap reaches 400. The first feed sets the batch size. Collect all products before switching voltage. Shift-click the batch button from automatic mode to select the maximum.

The [lightning workshop](lightning_processing.md) shares four recipes with the matrix. Only the matrix can make the overloaded root.

## Structure component recipes

<Recipe id="ifn:sequence/make_sequence_frame" fallbackText="" />

<Recipe id="ifn:sequence/make_sequence_supply" fallbackText="" />

<Recipe id="ifn:sequence/make_sequence_overload" fallbackText="" />


## Pigmee Sequence Assembler

The Pigmee assembler has one logical face. Its steps and final assembly finish instantly, and it can process up to 64 copies of one recipe at once.

<RecipesFor id="ifn:sequence_pigmee" />
