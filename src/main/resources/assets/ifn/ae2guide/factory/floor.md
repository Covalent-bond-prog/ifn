---
navigation:
  title: Factory Floor
  icon: ifn:factory_floor
  parent: ifn:index.md
  position: 11
item_ids:
  - ifn:factory_floor
---

# Factory Floor

The floor marks the space in which the factory looks for equipment. A [controller](controller.md) needs a footprint four blocks wide and two deep. The smallest square floor that fits it is **4×4**, or 16 floor blocks. The controller can sit at an edge as long as all eight positions underneath belong to that floor. The orange outline marks its footprint.

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_floor.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="48" />
  <BoxAnnotation color="#ff833e" min="0 0 0" max="4 1 2" thickness="0.035">
    The first two rows support the controller. The other rows belong to the same floor.
  </BoxAnnotation>
</GameScene>

## Area and height

Floor blocks join along horizontal faces at the same height. Fill the entire square, including its corners. Extending one side into a rectangle prevents formation. The default limit is **32×32**. A [network room](workshops.md) raises it to **96×96** with three range cards.

Hold a floor block and **Shift** while aiming at an outside face or the top of an edge block. An orange outline previews two new rows on the aimed side and the adjoining side nearest the crosshair. They share a corner. Right-click to expand 4×4 to 5×5 using nine blocks from your hand and inventory. A red preview gives a reason when clicked, such as an obstruction or missing materials.

By default, the factory covers the first eight blocks above the floor. A 4×4 floor gives a 4×8×4 work area. Every part of a multiblock device must fit inside. Connect its factory cable to the floor or controller.

Wear Network Engineer Goggles and look at a floor block to read the side length, origin and working volume. If the floor is invalid, check for stray edge blocks and holes.

## Recipes

<RecipesFor id="ifn:factory_floor" />
