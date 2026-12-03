---
navigation:
  title: Factory Floor
  icon: ifn:factory_floor
  parent: index.md
  position: 11
item_ids:
  - ifn:factory_floor
---

# Factory Floor

Start with **16 blocks** in a solid 4×4 square. This is the smallest square that fits the [factory controller](controller.md). Build the controller at one end.

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_floor.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="48" />
  <BoxAnnotation color="#ff833e" min="0 0 0" max="4 1 2" thickness="0.035">
    The first two rows support the controller. The other rows belong to the same floor.
  </BoxAnnotation>
</GameScene>

## Area and height

Floor blocks join along horizontal faces at the same height. Fill the entire square, including its corners. Extending one side into a rectangle prevents formation. The largest floor is **32×32**.

Hold a floor block and **Shift** while aiming at an outside face or the top of an edge block. An orange outline previews two new rows on the aimed side and the adjoining side nearest the crosshair. They share a corner. Right-click to expand 4×4 to 5×5 using nine blocks from your hand and inventory. A red preview gives a reason when clicked, such as an obstruction or missing materials.

The factory covers the first eight blocks above the floor. A 4×4 floor gives a 4×8×4 work area. Every part of a multiblock device must fit inside. Connect its factory cable to the floor or controller.

Wear Network Engineer Goggles and look at a floor block to read the side length, origin and working volume. If the floor is invalid, check for stray edge blocks and holes.
