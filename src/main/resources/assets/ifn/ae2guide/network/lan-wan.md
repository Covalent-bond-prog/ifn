---
navigation:
  title: Local Networks, LAN and WAN
  icon: ifn:factory_router_l3
  parent: ifn:index.md
  position: 2
---

# Local Networks, LAN and WAN

A local area network (LAN) connects equipment within a site. Each integrated factory has its own LAN. Machines attached to its factory cables obtain addresses from the factory DHCP unit. A script running there selects a machine by its local address. The LAN side of the factory router faces these machines.

A wide area network (WAN) connects local networks. The WAN side of a factory router connects to the upstream ME network. The router gets an address there so a main-network terminal or another factory can reach it.

Two factories can use the same address range internally. To operate an Inscriber from a local script, use `devices` in that factory to find its LAN address. To log in from outside, read the router’s WAN address with goggles and use it at the [wireless terminal](../factory/wireless.md). See [Routers and Switches](router.md) to choose an address range of your own.
