---
navigation:
  title: Factory Cables and Local Addresses
  icon: ifn:factory_cable
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:factory_cable
  - ifn:factory_cable_orange
  - ifn:factory_cable_magenta
  - ifn:factory_cable_light_blue
  - ifn:factory_cable_yellow
  - ifn:factory_cable_lime
  - ifn:factory_cable_pink
  - ifn:factory_cable_gray
  - ifn:factory_cable_light_gray
  - ifn:factory_cable_cyan
  - ifn:factory_cable_purple
  - ifn:factory_cable_blue
  - ifn:factory_cable_brown
  - ifn:factory_cable_green
  - ifn:factory_cable_red
  - ifn:factory_cable_black
---

# Factory Cables and Local Addresses

Build the [floor](floor.md) and [controller](controller.md). The floor defines the work area. Factory cables connect machines to the internal LAN. The factory router's WAN port faces the parent network. All sixteen factory cable colors interconnect, so you can use color to label production lines.

## Following a cable to its device

1. Touch a cable to the floor or controller inside the work area. Extend or branch the cable in any of the six directions. A machine may touch its end or side.
2. A visible cable arm indicates a compatible face. Check that the cable run has an anchor, then check the machine face, power and factory DHCP.
3. Run `devices` at a panel. Find the machine's local IP and use `inspect <local-IP> <side>` to read the slots or other capabilities on the selected world face.
4. If the machine appears but has no visible item slots, check its side configuration against world directions. If it is absent, check the cable, work area and address.

## Local channels, addresses and uplink slots

Each factory has its own `192.168.0.0/24`. The controller uses `.1`, the drive `.2`, memory `.3`, DHCP `.4`, input power `.5` and output power `.6`. Peripheral leases start at `.7` by default. Two factories can each have a machine at the same local address. A local script sees its own machine. To reach the other factory, use [its WAN interface](../loom/network.md).

The controller supplies **1024 local channels**. L3/L6/L9/MAX factory routers provide **8/16/32/128** forwarding slots. Local scripts can bind healthy LAN endpoints. Parent-network access also needs an uplink.

Switches in a [network room](workshops.md) expand routing capacity. Once the default pool fills up, the factory adds private /24 segments starting at `172.16.0.0/24` as routing capacity grows. Custom pools retain their configured limits. Add-on cables connect through open faces. A network provider can anchor a suspended run. Allow up to 20 ticks for topology updates.

Give a Neo ECO computing subsystem its own [pool connector](../network/pool.md). Bind the connector to the main network's pool controller and run `compute` in the factory to check its contribution.

Addressed members take forwarding slots. The controller itself is the gateway and uses no slot. When a machine has a LAN address but reports a missing uplink, check the router’s WAN connection and occupied forwarding slots. Enlarging the DHCP pool only makes more addresses available.

## Factory cable recipes

The white cable is shown below. Use ME Covered Cable of the matching color for the other variants.

<RecipesFor id="ifn:factory_cable" />
