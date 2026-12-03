---
navigation:
  title: Routers and Switches
  icon: ifn:network_router_l3
  parent: ifn:index.md
  position: 2
item_ids:
  - ifn:network_router_l3
  - ifn:network_router_l6
  - ifn:network_router_l9
  - ifn:network_router_max
  - ifn:network_switch
---

# Routers and Switches

A network router maintains a separate /16 lease table. Connect it to a powered ME network and open its interface to see the subnet, leases and capacity. Use **Claim subnet** to select a free network starting at `10.1.0.0/16`. When assigning manually, check the first two numbers before leasing addresses.

| Router | Registered devices |
| --- | --- |
| L3 | 8 |
| L6 | 16 |
| L9 | 32 |
| MAX | 128 |

For a router on `10.1.0.0/16`, prepare `10.1.0.20` with the [Network Configurator](tool.md), select the router, then assign the address to a downstream device. Check its IP and MAC in the lease table. Deleting a row releases the lease. An eligible DHCP device can acquire another on the next round.

A switch can act as the allocation target and store up to 32 leases. The **Factory Router** fits into the [controller](../factory/controller.md) and forwards traffic between the factory and its parent network.
