---
navigation:
  title: Jade and Network Engineer Goggles
  icon: ifn:network_goggles
  parent: ifn:index.md
  position: 5
item_ids:
  - ifn:network_goggles
---

# Jade and Network Engineer Goggles

Jade reports the status of the block under your crosshair. Right-click to equip the Network Engineer Goggles and aim at the same block to inspect its address, channels or uplink. Identify the part you are looking at: within one factory the router has a parent interface, an Inscriber can have a local address, and a cable may simply connect the two.

| Device status | What to check |
| --- | --- |
| Offline | Check power, channel path and multiblock formation. Allow the network to recalculate after rebuilding. |
| Protocol stack conflict | Routers, switches, main-network DHCP servers, DNS servers and pool controllers need a root server on their main network. |
| Online, missing uplink | Trace the path upstream. For a factory, check the router and main network. For a pool, check the controller, connection face and binding. |
| Online, not addressable | Check the subnet, available DHCP addresses and the lease for this IP and MAC. |
| Online, address in use | Find the other claimant in the relevant lease table, resolve the conflict and assign the target again. |
| Online | The device meets its network requirements. Check ingredients, machine faces and order progress if production stalls. |

A powered ME Controller can appear online on an ordinary ME grid. When a root joins, the controller structure shares the root unit’s address. To inspect a face on a factory machine, find its IP with `devices` in LoomShell and use `inspect <IP> <side>`. Valid sides are `north`, `south`, `east`, `west`, `up` and `down`.

## Wearing a helmet and goggles together

With Curios installed, equip the goggles in an active Head accessory slot to keep your helmet on. Holding the goggles or using a cosmetic slot will leave the panel off. Without Curios, right-click the goggles to equip them in the helmet slot.

## Where to point the goggles

| Question | Aim at | Reading the result |
| --- | --- | --- |
| A powered Inscriber will not process | The Inscriber, then the root on its grid | On an ordinary grid, AE2 rules apply. Once a root enables addressing, check for a lease for the Inscriber’s MAC. It needs an address even though it consumes no channel. |
| A factory device has an IP but lacks an uplink | The machine, then the factory router | Check the local address, then the parent interface and forwarding slots. The interfaces belong to different subnets. |
| Pooled equipment is waiting | The connector, then the pool controller | Goggles report slots used, capacity and waiting demand. The connector gauge shows local compute and the controller gauge shows the entire pool. |
| A cabled machine is missing from the shell | The floor, then the factory cable leading to the machine | Check work height and trace the run to a floor or controller anchor. Use `devices` to see what this factory registered. |

## Recipes

<RecipesFor id="ifn:network_goggles" />
