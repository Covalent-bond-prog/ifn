---
navigation:
  title: Network Configurator
  icon: ifn:network_tool
  parent: ifn:index.md
  position: 4
item_ids:
  - ifn:network_tool
  - ifn:ip_configurator
---

# Network Configurator

<ItemImage id="ifn:network_tool" scale="4" />

Hold the configurator in your main hand and **sneak and scroll** to switch between IP configuration, wrench and MAC storage. Each tool keeps one pending IP and one MAC address across mode changes. Hover over the tool to read both.

## Registering a device

1. Hold the **Network Configurator** and sneak-use it on the root server. Enter the IPv4 address for the device. Choose an unused host in the intended subnet, leaving its network, gateway and broadcast addresses reserved.
2. To register a lease with a router or switch, enter an address from its subnet at the root server, then sneak-use the tool on that router or switch to select it.
3. With the same tool, **sneak-use the target device**. The chat message reports the IP, MAC and allocation authority. A normal right-click opens the machine.
4. Open the authority's lease table, verify the entry and inspect the device with goggles. Exclude a pooled address in DHCP before assigning it manually. Giving two devices the same static IP puts both in conflict until one changes address. To return to automatic allocation, select “Request IP via DHCP” and sneak-use the device.

Inside a factory, sneak-use the tool on its **DHCP Unit**, then on a device attached to factory cable. The tool checks the local pools and reservations.

The **Factory Address Configurator** is a separate item. Use the Network Configurator for manual leases. For devices that move frequently, reserve an address by MAC in [DHCP](dhcp.md).

## Wrench

Right-click to rotate a supported device. Sneak-right-click to dismantle an ME device. Hover over the item in your inventory to check its MAC address. DHCP can recognize it when you place it back on the network.

## MAC storage

Sneak-right-click a device to record the MAC shown by the Network Engineer's Goggles. Open the reservations tab in [DHCP](dhcp.md), click Add, enter the IP you want to reserve and save.

The new row uses the first recorded MAC in inventory slot order. Scroll over its MAC field to cycle through distinct addresses from other configurators, or type an address directly.

## Recipes

<RecipesFor id="ifn:ip_configurator" />

<RecipesFor id="ifn:network_tool" />
