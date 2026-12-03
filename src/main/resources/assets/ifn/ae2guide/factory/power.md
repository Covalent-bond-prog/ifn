---
navigation:
  title: Energy Hatches and Shared Storage
  icon: ifn:energy_input_hatch
  parent: ifn:index.md
  position: 16
---

# Energy Hatches and Shared Storage

Fit the hatches as shown in the [controller layout](controller.md). Both hatches share the controller's energy reserve. Memory, installed disks, forwarding slots and the controller itself contribute to idle consumption.

- Place a power source against the input hatch and enable extraction on that face. The hatch draws power up to its tier limit and the source's available rate.
- Run `power` to check supply. Place a machine that accepts FE east of the output hatch, run `power output on`, then `power send east 1000`. The return value is the FE actually delivered.
- External power takes priority by default. The slower hatch limits throughput. After about five seconds of continuous external shortage, the factory switches to its reserve. Use `power reserve-first on` to prefer stored energy or `power reserve-first off` to restore the default.
- Use `power output off` to stop output. If no power moves, check the output switch, the receiving face, its free capacity and the energy left after idle consumption.
