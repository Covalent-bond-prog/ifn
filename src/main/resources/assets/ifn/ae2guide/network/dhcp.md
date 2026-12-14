---
navigation:
  title: DHCP Pools, Reservations and Exclusions
  icon: ifn:network_dhcp
  parent: ifn:index.md
  position: 1
item_ids:
  - ifn:network_dhcp
---

# DHCP Pools, Reservations and Exclusions

<BlockImage id="ifn:network_dhcp" scale="4" />

DHCP chooses an available IPv4 address and records which MAC received it. The main ME DHCP Server works in the subnet managed by the [root server](root-ipv4.md). The Factory DHCP Unit manages leases on its own [local LAN](../factory/lan.md). Check the subnet at the top of the interface before editing a pool.

## Configuring a pool

Add a row, enter its first and last IPv4 addresses, then save. Both endpoints are included and must belong to the subnet managed here. Keep the network, gateway and broadcast addresses out of the main pool. The range tells the server where it may allocate. A device occupies an address when it receives a lease.

A newly placed main server starts with no pool and cannot issue itself an address. Give your first server a static address outside the intended pool with the [Network Configurator](tool.md), then add and save the pool. The factory defaults to `192.168.0.7` through `192.168.0.254`, leaving the first six host addresses for fixed units.

## Reservations and exclusions

A reservation sets aside an address for a particular MAC. Read the MAC with [engineer goggles](status.md), enter it alongside the desired address, then save. The server attempts to issue that address when the device requests a lease. An exclusion removes an address from automatic allocation. Before manually assigning an address inside a pool, add it to Exclusions and save. If DHCP has already leased it, saving the exclusion revokes that lease immediately. The device can obtain another free address or wait for one when the pool is full.

Open Leases and hover over a device to see its location, IP, MAC and lease status. To move a reserved device, dismantle it with a wrench and reconnect it to the same network. To destroy it and revoke the reservation, hold Ctrl + Shift while breaking it.

If an endpoint has a channel but no address, check which network serves it, that network’s allocator, and its available addresses. Main-network DHCP assigns in rounds, so a newly connected group may take several rounds. Pure cable, admitted pool members and multiblock shells can share an endpoint or have none of their own.

## Recipes

<RecipesFor id="ifn:network_dhcp" />
