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

Place the Root Server Controller Unit in the main network's controller structure and connect powered ME cable. The unit participates in AE2 controller formation and stores the network's leases. Connect an ME DHCP Server and an ME Drive for testing. See [AE2 channels](ae2:ae2-mechanics/channels.md) for cabling and channel limits.

## Read an address

An IPv4 address has four numbers between 0 and 255. The root registers itself at **10.0.0.1** and manages **10.0.0.0/16**. The prefix length 16 means the first two numbers identify the network. For example, `10.0.1.20` belongs to this network and `10.1.0.20` belongs to a different /16. The gateway is the device's entry point on its subnet.

A MAC identifies the interface requesting an address. A lease associates that MAC with an IP. Channels provide communication capacity to the ME controller. When troubleshooting, inspect the machine's address and lease as well as its cable's channels.

## Give the drive its first address

1. Look at the root server through [Network Engineer Goggles](status.md) and note the gateway. Resolve controller conflicts or power issues first.
2. Open the [DHCP server](dhcp.md) on the same network. Add a range from `10.0.0.100` to `10.0.0.120`, save and reopen to verify both ends.
3. After an allocation cycle, check the drive. Record its IP and MAC. A reservation for that MAC keeps scripts pointing at the same address.
4. For a separate downstream subnet, see [Routers and Switches](router.md). The factory uses `192.168.0.0/24` internally. See the [factory LAN](../factory/lan.md).

## Network Master

Occupy 128 distinct IPv4 addresses on one main network. The root server's placer earns the advancement if online. Other builders can right-click the root to inspect the network and earn it. The gateway counts once, as does each shared pool address. Factory LAN addresses belong to another network. The size of a DHCP pool describes available addresses, not active leases.
