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

## Connect your first device

1. Touch a cable to the floor or controller inside the work area. Extend or branch the cable in any of the six directions. A machine may touch its end or side.
2. A visible cable arm indicates a compatible face. Check that the cable run has an anchor, then check the machine face, power and factory DHCP.
3. Run `devices` at a panel. Find the machine's local IP, then try `inspect 192.168.0.7 east`, substituting its address.
4. If the machine appears but has no visible item slots, check its side configuration against world directions. If it is absent, check the cable, work area and address.

The controller supplies **1024 local channels**. An Overload Matrix uses 27 channels and exposes one address at its core. L3/L6/L9/MAX factory routers provide **8/16/32/128** forwarding slots. Local scripts can bind healthy LAN endpoints. Parent-network access also needs an uplink.

Give a Neo ECO computing subsystem its own [pool connector](../network/pool.md). Bind the connector to the main network's pool controller and run `compute` in the factory to check its contribution.
