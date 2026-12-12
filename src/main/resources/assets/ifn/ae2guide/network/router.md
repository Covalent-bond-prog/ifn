---
navigation:
  title: Routers and Switches
  icon: ifn:network_router_l3
  parent: ifn:index.md
  position: 3
item_ids:
  - ifn:network_router_l3
  - ifn:network_router_l6
  - ifn:network_router_l9
  - ifn:network_router_max
  - ifn:network_switch
---

# Routers and Switches

A network router keeps a separate lease table for its configured subnet, initially /16. Connect it to a powered ME network and open its interface to see the subnet, leases and capacity. Use the **Claim subnet** button in the router configuration screen to select a free network starting at `10.1.0.0/16`. When assigning manually, use the configured mask to determine which host addresses belong to the subnet.

| Router | Registered devices |
| --- | --- |
| L3 | 8 |
| L6 | 16 |
| L9 | 32 |
| MAX | 128 |

Choose a free host address in the router’s subnet. Prepare it with the [Network Configurator](tool.md), select the router, then assign the address to a downstream device. Check its IP and MAC in the lease table. Deleting a row releases the lease. An eligible DHCP device can acquire another on the next round.

A switch can act as the allocation target and store up to 32 leases. The **Factory Router** fits into the [controller](../factory/controller.md) and forwards traffic between the factory and its parent network.

## Custom subnet masks

Enter `203.0.113.16` in Subnet and `255.255.255.240` in Subnet mask. You can also paste `203.0.113.16/28` into Subnet to fill both fields. The network address is `.16`, broadcast is `.31`, and the gateway uses `.17`. Assign `.18` through `.30` to devices. Release existing leases before changing the subnet. Routers accept broadcast LAN prefixes /1 to /30; automatic allocation still uses /16. On the main `10.0.0.0/16` grid, both `10.0.1.0` and `10.0.1.255` are valid host addresses. On the internal `192.168.0.0/24` LAN the last address is reserved for broadcast.

## Recipes

<RecipesFor id="ifn:network_switch" />

<RecipesFor id="ifn:network_router_l3" />

<RecipesFor id="ifn:network_router_l6" />

<RecipesFor id="ifn:network_router_l9" />

<RecipesFor id="ifn:network_router_max" />
