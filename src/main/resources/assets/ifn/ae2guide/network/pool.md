---
navigation:
  title: Virtual Pools
  icon: ifn:pool_controller
  parent: ifn:index.md
  position: 6
item_ids:
  - ifn:pool_controller
  - ifn:pool_connector
  - ifn:pool_connector_overload
  - ifn:pool_storage
  - ifn:pool_parallel
---

# Virtual Pools

A pool controller gives the main ME network access to equipment on several subnets. Each subnet joins through a connector. Identify the two sides before cabling: the marked front faces the main network, and the other five faces accept pooled devices. A factory drawing pooled compute finds it through the controller on the main network.

## Binding a wired connector

For a wired pool, connect the front ports of the controller and connector to the same ME main network with a root server. Assign the pool controller an address. Connect subnet devices to the other five faces of the connector. Keep the two cable runs separate.

Sneak-use an AE2 Memory Card on the connector. Check its type, MAC, position and dimension in the tooltip, then place the card in the controller's top row. The connector uses one main-network channel and shares the controller's address. The controller aggregates storage from connected subnets. Remove the card to unbind.

## Reading capacity and load

Pool slots determine how much equipment a connector can admit. CU/t measures compute per game tick. A large subsystem can occupy many slots even when it has no work to do.

A standard connector has 16 pool slots. The Overload connector has 128. Goggles show usage, capacity and pending demand. The connector considers nearby devices first, breaking ties by coordinates. It admits multiblocks as a whole and skips any that do not fit.

- Each AE2 Crafting Storage block and Crafting Co-Processing Unit uses one slot.
- Each Neo ECO subsystem host and network exchange module uses one slot. Every available component or pattern inventory slot also counts, even when empty. A pattern bus with 63 accessible inventory slots uses 63 pool slots.
- Quantum Computer structural glass uses no slots. Each other structural unit uses one. Other formed multiblocks use one by default.

The connector gauge shows compute usage for this node. The controller gauge covers the whole pool. Both show used / total in CU/t. Usage includes native crafting load and the peak simultaneous script load across the last 20 complete ticks.

## Ethernet links

Place two to nine Virtual Pool Connectors together, mixing standard and overloaded models as needed, so their device-side faces touch. Bind every port independently to the same pool controller. Each wired or quantum uplink still uses its own main-network channel. Matching icons under the card slots identify ports in the same link.

The device-side network has one channel source and shares the capacity of its online ports. A standard port contributes 16 pool slots and an overloaded port contributes 128. One online port of each type provides 144 slots in total. A port loses its contribution when it loses its main-network channel. Connected devices and multiblocks are counted once across the link.

## Quantum links

Prepare two Quantum Bridge Cards from AE2 Wireless Terminals and one matched pair of entangled singularities. Put one card in the pool controller's top row and one singularity directly below it. Install the other card in the connector's right upgrade slot and its partner in the singularity slot. With both chunks loaded, the link can span dimensions. Hover over the controller column to check its status.

The entire ME network on the connector's front joins the controller's main network. For pooled devices only, leave the front empty and attach drives or other equipment to the remaining five faces. The pool still needs a root server, a controller address, power and channels. Each established quantum link costs an additional 22 AE/t.

Removing either card or singularity, or unloading either chunk, breaks the link. Restoring both ends reconnects it automatically. Extra endpoints on a frequency suspend every link on that frequency until removed. Wired binding takes priority, so remove its memory card before switching to quantum. Only the player who placed a machine can change its quantum items in the menu.

## Pool a Neo ECO computing subsystem

Give the formed subsystem its own connector and put the ECO subnet on the device side. Bind the connector to the main pool by wire or quantum link. Keep the device side isolated from direct main-network cables. Run `compute` in LoomShell to inspect available bytes and parallelism, then `plan <item-ID> <quantity>` for a published product to check its plan and missing ingredients. The factory pooled storage and parallel placeholder blocks have no host menu for disks or compute.

## Recipes

<RecipesFor id="ifn:pool_parallel" />

<RecipesFor id="ifn:pool_storage" />

<RecipesFor id="ifn:pool_controller" />

<RecipesFor id="ifn:pool_connector" />

<RecipesFor id="ifn:pool_connector_overload" />
