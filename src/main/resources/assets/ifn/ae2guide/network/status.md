---
navigation:
  title: Jade and Network Engineer Goggles
  icon: ifn:network_goggles
  parent: ifn:index.md
  position: 4
item_ids:
  - ifn:network_goggles
---

# Jade and Network Engineer Goggles

Right-click to equip the goggles and aim at a block. Jade shows its status. The goggles provide network details. Check whether you are targeting a machine, a controller or a structural block before interpreting the readout.

| Device status | What to check |
| --- | --- |
| Offline | Check power, channel path and multiblock formation. Allow the network to recalculate after rebuilding. |
| Protocol stack conflict | Routers, switches, main-network DHCP servers and pool controllers need a root server on their main network. |
| Online, missing uplink | Trace the path upstream. For a factory, check the router and main network. For a pool, check the controller, connection face and binding. |
| Online, not addressable | Check the subnet, available DHCP addresses and the lease for this IP and MAC. |
| Online, address in use | Find the other claimant in the relevant lease table, resolve the conflict and assign the target again. |
| Online | The device meets its network requirements. Check ingredients, machine faces and order progress if production stalls. |

On an ordinary ME network, power and channels determine status. A powered ME controller can show online immediately. Once a root server joins, endpoints need a valid IP and lease. An Inscriber uses no AE channel but still needs an address to process. The ME controller shares the root unit's address. Cables carry channels.

For an Overload Matrix shell, check the core's location for the machine address. For factory cables, follow the visible arms to a floor or controller. Run `devices` in LoomShell, then `inspect IP east` with the device's actual IP. Valid directions are `north`, `south`, `east`, `west`, `up` and `down`.
