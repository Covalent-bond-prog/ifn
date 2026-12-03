---
navigation:
  title: Network Configurator
  icon: ifn:network_tool
  parent: ifn:index.md
  position: 3
item_ids:
  - ifn:network_tool
  - ifn:ip_configurator
---

# Network Configurator

1. Hold the **Network Configurator** and sneak-use it on the root server. Enter the IPv4 address for the device. A free address such as `10.0.1.20` lies outside the default DHCP range.
2. To register a lease with a router or switch, enter an address from its subnet at the root server, then sneak-use the tool on that router or switch to select it.
3. With the same tool, **sneak-use the target device**. The chat message reports the IP, MAC and allocation authority. A normal right-click opens the machine.
4. Open the authority's lease table, verify the entry and inspect the device with goggles. Assignment can fail if the address is outside the subnet, already in use or the table is full.

The **Factory Address Configurator** is a separate item. Use the Network Configurator for manual leases. For devices that move frequently, reserve an address by MAC in [DHCP](dhcp.md).
