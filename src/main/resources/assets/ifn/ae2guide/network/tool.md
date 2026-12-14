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

The configurator remembers the address you intend to assign and the authority that will record it. The device can use the address once that authority has registered a lease.

## Registering a device

1. Hold the **Network Configurator** and sneak-use it on the root server. Enter the IPv4 address for the device. Choose an unused host in the intended subnet, leaving its network, gateway and broadcast addresses reserved.
2. To register a lease with a router or switch, enter an address from its subnet at the root server, then sneak-use the tool on that router or switch to select it.
3. With the same tool, **sneak-use the target device**. The chat message reports the IP, MAC and allocation authority. A normal right-click opens the machine.
4. Open the authority's lease table, verify the entry and inspect the device with goggles. Exclude a pooled address in DHCP before assigning it manually. Giving two devices the same static IP puts both in conflict until one changes address. To return to automatic allocation, select “Request IP via DHCP” and sneak-use the device.

Inside a factory, sneak-use the tool on its **DHCP Unit**, then on a device attached to factory cable. The tool checks the local pools and reservations.

The **Factory Address Configurator** is a separate item. Use the Network Configurator for manual leases. For devices that move frequently, reserve an address by MAC in [DHCP](dhcp.md).

## Recipes

<RecipesFor id="ifn:ip_configurator" />

<RecipesFor id="ifn:network_tool" />
