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

Complete [Root Servers and IPv4](root-ipv4.md) first. Main-network DHCP reads the subnet from the root server. The factory DHCP unit manages the local `192.168.0.0/24` subnet. Check the subnet at the top of the interface before editing.

1. Add a pool row, enter `10.0.0.100` and `10.0.0.120` on the main network, then save. Reopen to verify the range. With no custom pool, the main network leases `10.0.0.100` through `10.0.0.254`.
2. The factory dynamic range is `192.168.0.7` through `192.168.0.254`. The controller and fixed units use the first six addresses. Use local addresses when configuring the factory unit.
3. To keep a device at one IP, enter its MAC and desired IP under Reservations. Exclude manually assigned addresses from automatic allocation. Leave some free addresses in the pool.
4. Read the save feedback. Correct reversed ranges, addresses outside the subnet and duplicate reservations. The main server allocates in rounds of 40 ticks, so a large network may take several rounds.

If a block has a channel but no IP, check whether it owns an endpoint or shares its multiblock core's address. Inspect the cable's path to the floor, the remaining pool capacity and the MAC's subnet.
