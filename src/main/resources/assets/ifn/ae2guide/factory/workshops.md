---
navigation:
  title: Workshops
  icon: ifn:network_room_controller
  parent: ifn:index.md
  position: 19
item_ids:
  - ifn:workshop_floor
  - ifn:soundproof_wall
  - ifn:reinforced_wall
  - ifn:cleanroom_wall
  - ifn:pressure_wall
  - ifn:sealed_pressure_wall
  - ifn:heatproof_wall
  - ifn:shielded_wall
  - ifn:network_room_controller
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# Workshops

Mark out a rectangle on a formed [factory floor](floor.md). Replace the entire footprint with Workshop Floor, **including the tiles beneath the walls**. Start the walls one block above the floor. Complete every corner, build at least two blocks high and leave no gaps between wall layers. All four rooms below may have open tops. The factory checks the structure every 20 ticks. Right-click the controller for status. Publishing patterns requires factory power, a running LoomOS and an active ME uplink.

## Network room

<BlockImage id="ifn:network_room_controller" scale="3" />

Build a ring of shielded walls. Place at least one Network Room Controller against the floor or an inside wall. A 5×5 example uses 25 floor tiles and 32 wall blocks, leaving a 3×3 interior.

Right-click the controller and use the arrows to browse device names, LAN addresses and connection states. Insert up to three Wireless Range Cards in the top-left slots. The highest count in any one controller applies to the whole factory. Install cards before expanding. Removing a required card deactivates an oversized factory until you restore the card or shrink the floor.

| Cards | Maximum floor | Height above floor |
| --- | --- | --- |
| 0 | 32×32 | 8 |
| 1 | 48×48 | 9 |
| 2 | 80×80 | 10 |
| 3 | 96×96 | 16 |

Each switch inside a valid network room doubles the factory router's base forwarding slots. The total is capped at 4,200,000,000. Actual devices still need [cabling, channels and addresses](lan.md).

## Crafting workshop

<BlockImage id="ifn:crafting_workshop_controller" scale="3" />

Use shielded walls outside and soundproof walls inside. Place one controller against the inner wall. Insert up to nine crafting patterns. All Molecular Assemblers inside share those patterns. Each adds one craft per tick to the pool. Two assemblers can handle an order of 32 crafts in batches of two.

## Simulated crafting and processing

Both rooms need a working network room in the same factory. Place one controller against the inner wall of each room.

- For crafting, build reinforced outer walls and shielded inner walls. Insert up to nine crafting patterns.
- For processing, build reinforced, soundproof and shielded walls from outside to inside. Put a machine item in the first slot and up to eight processing patterns in the others. The machine stays in its slot. Supported machines include furnaces, blast furnaces, smokers, stonecutters, AE2 Inscribers, single-block IFN sequence machines and single-block machines with an adapter. List reusable presses in the outputs too. Unknown machines, fluid processing patterns and mismatched recipes will not publish.

Click the algorithm button to cycle through 1, 2, 4 or 8 bits per CU. A batch can run up to two raised to the power of available CU times bits per CU, minus one. With 2 CU, the 1-bit setting allows 3 runs and the 4-bit setting allows 255. The theoretical limit per simulated workshop is 18,446,744,073,709,551,615 runs per tick across multiple crafting CPUs. Individual jobs still depend on AE2's quantity limits, ingredients, power, CPU capacity and storage space.

Simulation can also accelerate matching patterns published elsewhere on the same ME network. The router holds the products and returned containers until the original network accepts them. Breaking the router puts undelivered products in order recovery cells.

## Recipes

<RecipesFor id="ifn:workshop_floor" />

<RecipesFor id="ifn:soundproof_wall" />

<RecipesFor id="ifn:reinforced_wall" />

<RecipesFor id="ifn:cleanroom_wall" />

<RecipesFor id="ifn:pressure_wall" />

<RecipesFor id="ifn:sealed_pressure_wall" />

<RecipesFor id="ifn:heatproof_wall" />

<RecipesFor id="ifn:shielded_wall" />

<RecipesFor id="ifn:network_room_controller" />

<RecipesFor id="ifn:crafting_workshop_controller" />

<RecipesFor id="ifn:simulated_crafting_controller" />

<RecipesFor id="ifn:simulated_processing_controller" />
