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

The front socket is the WAN port. Connect it to a powered upstream ME cable and assign the router a WAN address. The remaining five sides are LAN ports for machines and switches. Open the panel to choose how the router handles addresses.

## Routing

A routed LAN manages its own addresses. The router selects a free /16 subnet, reserves the first host address for its gateway and starts leasing at the next address. Open **DHCP** to view leases, edit pools, exclude addresses or reserve an IP for a MAC. Release existing leases before changing the subnet and mask.

Traffic leaves through the router’s WAN address. The router uses one upstream channel regardless of the number of channels in use on the LAN.

| Tier | LAN channels |
| --- | --- |
| L3 | 8 |
| L6 | 16 |
| L9 | 32 |
| MAX | 128 |

## Bridging

A bridge extends the upstream address space. Switching modes releases dynamic leases. Configure an available pool on the [upstream DHCP server](dhcp.md) and check that static addresses fit the new subnet.

Forwarded traffic identifies both the device and the router. A bridge uses one upstream channel while idle and two during a tick in which it forwards traffic. Only one device can forward per tick. A full uplink has to free a channel before forwarding can resume.

## Switches

Connect the front port upstream and attach machines to the other five sides. A switch sends their MAC addresses upstream and uses one channel on its uplink cable. The router counts the actual channel demand of those devices against its budget. A switch can supply up to 128 downstream channels.

[Wireless routers](radio.md) support both modes. The factory router installed in a [factory controller](../factory/controller.md) connects its internal bus to the parent network.

## Why can I see items but no patterns?

An ME router or switch keeps the upstream and downstream AE2 grids separate. Bridging lets them share an address range. Each grid still manages its own crafting jobs. A device with a channel can work on its local grid.

An upstream terminal can list, insert and extract items in downstream ME drives. Downstream devices do not automatically gain access to upstream storage. The ME Pattern Access Terminal lists providers on its own grid, and crafting requests use that grid's patterns and crafting CPUs. An ME Interface restocks from its own grid and requests crafting there when fitted with a Crafting Card.

Choose the wiring based on where you want to request items. Both layouts support standard AE2 autocrafting.

- **Request from the main grid.** Connect the terminal, crafting CPU and ME Pattern Provider to the main grid. Place a Molecular Assembler next to the provider. Connect any ME Interface that needs to restock from the main grid there too. The ME drive holding the ingredients can stay downstream of the switch.
- **Craft locally downstream.** Connect a terminal or an ME Interface with a Crafting Card, a crafting CPU, an ME Pattern Provider and a stocked ME drive to the same downstream grid. Place a Molecular Assembler next to the provider. Return finished products to downstream network storage for upstream access. Items held in the interface buffer stay out of the upstream inventory.

Check the uplink, address and channels with [Network Engineer Goggles](status.md). Then attach a terminal to the provider's cable. If you can craft there but only see the ingredients upstream, check for a switch or router between the requesting terminal and the provider.

## Custom subnet masks

Enter `203.0.113.16` in Subnet and `255.255.255.240` in Subnet mask. You can also paste `203.0.113.16/28` into Subnet to fill both fields. The network address is `.16`, broadcast is `.31`, and the gateway uses `.17`. Assign `.18` through `.30` to devices. Release existing leases before changing the subnet. Routers accept broadcast LAN prefixes /1 to /30; automatic allocation still uses /16. On the main `10.0.0.0/16` grid, both `10.0.1.0` and `10.0.1.255` are valid host addresses. On the internal `192.168.0.0/24` LAN the last address is reserved for broadcast.

## Recipes

<RecipesFor id="ifn:network_switch" />

<RecipesFor id="ifn:network_router_l3" />

<RecipesFor id="ifn:network_router_l6" />

<RecipesFor id="ifn:network_router_l9" />

<RecipesFor id="ifn:network_router_max" />
