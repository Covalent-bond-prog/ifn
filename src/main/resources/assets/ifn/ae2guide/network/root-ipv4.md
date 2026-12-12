---
navigation:
  title: Root Servers and IPv4
  icon: ifn:root_controller_unit
  parent: ifn:index.md
  position: 0
item_ids:
  - ifn:root_controller_unit
---

# Root Servers and IPv4

<BlockImage id="ifn:root_controller_unit" scale="4" />

IPv4 gives each network interface an address so that a sender can identify a destination. The protocol itself offers best-effort delivery. In IFN you use an address to select a machine in a terminal or script.

## The root server

The Root Server Controller Unit is itself an ME Controller block. In the diagram, ordinary controllers stand at either end and the orange outline marks the root unit. The three blocks touch face to face. In an existing controller, replace a block with the root unit or attach it to a free face where the structure can still form. The root can occupy any valid controller position.

<GameScene zoom="4.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/root_controller.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="32" />
  <BoxAnnotation color="#ff833e" min="1 0 0" max="2 1 1" thickness="0.035">
    Root Server Controller Unit. The ME Controllers on either side touch its faces directly.
  </BoxAnnotation>
</GameScene>

Supply power to the assembled controller and connect the main ME cable. Leaving a cable between two controller sections puts two separate controllers on the same grid and causes a conflict. Larger builds follow [AE2’s controller formation rules](ae2:items-blocks-machines/controller.md) and the usual [channel rules](ae2:ae2-mechanics/channels.md).

The root uses `10.0.0.1` and records leases for `10.0.0.0/16`. Aim [Network Engineer Goggles](status.md) at the root unit to check the main gateway address.

ME devices need power to run. Devices such as drives also need a channel to use network services. On a grid with a root server, addressable endpoints such as Inscribers and drives need a valid lease. A missing address or lease gives the unaddressable status. On a grid without a root, ordinary ME devices follow AE2 rules. A router that requires IFN addressing reports a protocol stack conflict.

| Equipment | Where to look for its address |
| --- | --- |
| An Inscriber, drive, terminal or bus | Look at the endpoint. A part mounted on cable associates with its block position. Cable alone carries channels. |
| A multiblock machine | Look at its core or network interface. Individual structural blocks may use channels or pool slots. |
| A pool connector and admitted devices | They generally share the [pool controller’s](pool.md) main-network address. |
| Factory machines | Read their [factory LAN](../factory/lan.md) addresses. The router’s WAN belongs to the parent network. |

Use [DHCP](dhcp.md) for automatic leases or the [Network Configurator](tool.md) for manual assignment. Check the device with [engineer goggles](status.md).

## Reading a prefix and mask

An IPv4 address consists of four bytes. Dotted decimal writes each byte as a number from 0 to 255. For instance, the bytes of `192.0.2.235` are `C0 00 02 EB` in hexadecimal, or 3221226219 when read as one unsigned integer.

The CIDR prefix counts the leading network bits. A subnet mask writes those bits as ones and the host bits as zeroes. Clearing the host bits gives the network address. Setting them all to one gives the broadcast address. IFN reserves the first host after the network address for the gateway.

| Network | Mask | Broadcast | How to read it |
| --- | --- | --- | --- |
| `192.168.5.0/24` | `255.255.255.0` | `192.168.5.255` | All eight bits of the last byte belong to the host. |
| `192.168.0.0/16` | `255.255.0.0` | `192.168.255.255` | Both `192.168.1.0` and `192.168.1.255` can identify hosts. |
| `203.0.113.16/28` | `255.255.255.240` | `203.0.113.31` | The last four bits are host bits. Setting them changes the last byte from 16 to 31. |

The whole prefix determines which addresses can be leased. The main grid uses /16 and each factory LAN uses /24. A [network router](router.md) accepts /1 through /30.

## Special addresses

The private ranges include `10.0.0.0/8`, `172.16.0.0/12` and `192.168.0.0/16`. Other ranges have designated uses, such as link-local (`169.254.0.0/16`), documentation (`192.0.2.0/24`, `198.51.100.0/24`, `203.0.113.0/24`) and multicast (`224.0.0.0/4`). The limited broadcast address is `255.255.255.255`.

Loopback uses `127.0.0.0/8`. In LoomShell, `ping localhost` checks the current terminal at `127.0.0.1`. To test another machine, use its reachable interface address or a [DNS name](dns.md) that resolves to it.

## Root Server Controller Unit recipes

<RecipesFor id="ifn:root_controller_unit" />
