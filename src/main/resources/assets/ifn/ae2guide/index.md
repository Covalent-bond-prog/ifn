---
navigation:
  title: Integrated Factory Network
  icon: ifn:root_controller_unit
  position: 70
---

# Integrated Factory Network

Start with [Root Servers and IPv4](network/root-ipv4.md). In your inventory, hover over an item and hold **G** to open its entry.

## ME networks and addressing

1. [Root Servers and IPv4](network/root-ipv4.md) explains gateways, subnets and device identity.
2. Use [DHCP pools](network/dhcp.md) for leases and reservations, or the [Network Configurator](network/tool.md) to assign addresses by hand.
3. [Local networks, LAN and WAN](network/lan-wan.md) explains the two sides of a factory router.
4. Set up [routers and switches](network/router.md), then connect devices with [wireless network cards](network/radio.md).
5. Configure [DNS domains and records](network/dns.md) to look up devices by name.
6. Read the device status with [Network Engineer Goggles](network/status.md).

## Build a workshop

Craft a [Basic Sequence Assembler](factory/sequence.md) at a crafting table. It makes the controller panels, drive and memory slot for your first factory. It can also make a Certus Sequence Assembler, which in turn makes a Fluix Sequence Assembler. The [sequence recipe tables](factory/production.md) list the parts each machine can produce.

1. Lay the [factory floor](factory/floor.md) and build the [controller](factory/controller.md) layer by layer.
2. Connect [factory cables](factory/lan.md), install [factory data storage cells and memory](factory/storage.md) and check [power input and output](factory/power.md).
3. Share equipment through a [virtual pool](network/pool.md) and log in with the [wireless terminal](factory/wireless.md).
4. Assign faces to a [Sequence Assembler](factory/sequence.md).

## LoomOS and LoomScript

- [LoomScript](loom/language.md) covers variables, functions, objects, memory and access to devices.
- [LoomOS and LoomShell](loom/os.md) covers first login, files, editing, jobs and order management.
- [Namespaces and libraries](loom/libraries.md) lists functions by task, including resource transfers and sequence assembly.
- [MPM package management](loom/mpm.md) explains how to find tools and script libraries.
- [Publishing a factory recipe to ME](loom/card.md) follows an order from declared ingredients to physical delivery, with a complete memory card recipe script.
- [Cross-factory communication](loom/network.md) explains services, methods, permissions, sessions and tunnels.
