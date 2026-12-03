---
navigation:
  title: Integrated Factory Controller
  icon: ifn:factory_controller_panel
  parent: index.md
  position: 10
item_ids:
  - ifn:factory_controller_panel
  - ifn:factory_casing
  - ifn:factory_drive
  - ifn:memory_slot
  - ifn:factory_dhcp
  - ifn:factory_router_l3
  - ifn:factory_router_l6
  - ifn:factory_router_l9
  - ifn:factory_router_max
  - ifn:energy_input_hatch
  - ifn:energy_input_hatch_l4
  - ifn:energy_input_hatch_l6
  - ifn:energy_input_hatch_l8
  - ifn:energy_input_hatch_l10
  - ifn:energy_input_hatch_max
  - ifn:energy_output_hatch
  - ifn:energy_output_hatch_l4
  - ifn:energy_output_hatch_l6
  - ifn:energy_output_hatch_l8
  - ifn:energy_output_hatch_l10
  - ifn:energy_output_hatch_max
---

# Integrated Factory Controller

The controller is **4 blocks wide, 2 deep and 2 high**. Lay the [factory floor](floor.md) first. On the 4×4 floor below, the controller occupies two rows and leaves two for equipment and access.

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_floor.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/factory_lower.snbt" pos="0 1 0" />
  <ImportStructure src="../assets/assemblies/factory_upper.snbt" pos="0 2 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

Drag with the left mouse button to rotate or the right mouse button to pan. Use the + and − buttons to zoom. Hover over an orange outline for placement notes.

## Lower layer · network, power and storage

Each table row shows four adjacent blocks viewed from above. The panels face north in this example and the drive faces south. You can rotate the whole layout horizontally.

| Row | West | West center | East center | East |
|---|---|---|---|---|
| North | Factory Router | Energy Input Hatch | Energy Output Hatch | Factory DHCP |
| South | Casing | Drive | Memory Slot | Casing |

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_lower.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="52" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="3 1 2" thickness="0.035">
    Face the drive and memory slot south and leave one block of air in front of each.
  </BoxAnnotation>
  <BoxAnnotation color="#ff833e" min="0 0 0" max="1 1 1" thickness="0.035">
    The router connects to the parent network. You can swap it with the DHCP unit at the opposite end.
  </BoxAnnotation>
</GameScene>

Use exactly one router and one factory DHCP unit at the ends. Either power position accepts an input or output hatch of any tier. The example uses one of each. The drive and memory slot can swap positions if both face outward and have clear access.

## Upper layer · panels and casings

| Row | West | West center | East center | East |
|---|---|---|---|---|
| North | Casing | Panel | Panel | Casing |
| South | Casing | Casing | Casing | Casing |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_upper.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="48" />
  <BoxAnnotation color="#ff833e" min="1 0 0" max="3 1 1" thickness="0.035">
    Place both controller panels directly above the energy hatches.
  </BoxAnnotation>
</GameScene>

For both layers, gather **8 casings, 2 panels, 2 energy hatches**, one factory router, one factory DHCP unit, one drive and one memory slot. All eight lower blocks must stand on the same valid floor.

## Startup and relocation

About a second after the last block goes in, the eight top textures join. Right-click either panel to open LoomShell. If the controller fails to form, right-click a panel for the coordinates, part or orientation to correct.

The primary panel stores the machine ID. When moving the controller, keep the numbered panel and place it before the second panel.
