---
navigation:
  title: Energy Hatches and Shared Storage
  icon: ifn:energy_input_hatch
  parent: ifn:index.md
  position: 16
item_ids:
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

# Energy Hatches and Shared Storage

Both hatch positions in the [controller](controller.md) connect to one energy reserve. Input hatches draw power and output hatches let other machines use it. Both contribute to storage capacity. Run `power` in LoomShell to read stored and maximum FE. The `idle` figure is the cost per game tick of the controller, installed memory, disks and occupied forwarding slots, even with no script running.

## Charging the reserve

Place an energy source against an input hatch and allow extraction on the face touching the hatch. The hatch draws power automatically. If the reserve stays empty, check that the source can supply power on that face and compare its rate with the factory’s idle consumption. A higher hatch tier raises the intake limit only as far as the source can supply it.

## Drawing from the factory

As root, enter `power output on`. An adjacent machine can now draw power, or you can issue `power send <side> <FE>` to send power once. The direction is measured from the output hatch toward the receiver. The command reports the FE actually accepted. If that is zero, check the output setting and the receiving face and capacity. Use `power output off` to close the output.

External power takes priority. An output hatch drawing from a slower input hatch is limited by the input rate. The source must be dry for 100 consecutive game ticks before output switches to the reserve, so a brief outage can interrupt output even with FE in storage. Use `power reserve-first on` to draw on storage first and `power reserve-first off` to restore the default.

## L2 hatch recipes

<RecipesFor id="ifn:energy_input_hatch" />

<RecipesFor id="ifn:energy_output_hatch" />
