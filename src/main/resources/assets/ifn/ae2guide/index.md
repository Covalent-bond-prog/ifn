---
navigation:
  title: Integrated Factory Network
  icon: ifn:root_controller_unit
  position: 70
---

# Integrated Factory Network

Start with [Root Servers and IPv4](network/root-ipv4.md). In your inventory, hover over an item and hold **G** to open its entry. If you changed the key binding, follow the item tooltip.

## Connect your first device

1. [Root Servers and IPv4](network/root-ipv4.md) explains gateways, subnets and device identity.
2. Use [DHCP pools](network/dhcp.md) for leases and reservations, or the [Network Configurator](network/tool.md) to assign addresses by hand.
3. Choose a [router or switch](network/router.md) and check its lease table and capacity.
4. Read the device status with [Jade and Network Engineer Goggles](network/status.md).

## Build a workshop

For a survival start, follow the [production route and recipe tables](factory/production.md) from Basic to Certus to Fluix.

1. Lay the [factory floor](factory/floor.md) and build the [controller](factory/controller.md) layer by layer.
2. Connect [factory cables](factory/lan.md), install [disks and memory](factory/storage.md) and check [power input and output](factory/power.md).
3. Share equipment through a [virtual pool](network/pool.md) and log in with the [wireless terminal](factory/wireless.md).
4. Assign faces to a [Sequence Assembler](factory/sequence.md). For larger builds, see the [Overload Matrix](factory/overload_matrix.md) and [Universal assembler](factory/universal_assembler.md).

## Produce your first item with LoomScript

- [Part I · LoomScript](loom/language.md) covers standalone programs, devices and order callbacks.
- [Part II · LoomOS](loom/os.md) covers startup, editing, publishing, planning and recovery.
- [Part III · Namespaces and libraries](loom/libraries.md) covers resource queries, machine binding and transfers.
- [Walkthrough · Order a memory card](loom/card.md) takes a recipe from face assignment to delivery on ME.
- [Walkthrough · Query another factory](loom/network.md) uses ping, authorization and a tunnel to read a remote inventory.
