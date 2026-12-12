---
navigation:
  title: DNS servers, domains and names
  icon: ifn:network_dns
  parent: ifn:index.md
  position: 7
item_ids:
  - ifn:network_dns
---

# DNS servers, domains and names

<BlockImage id="ifn:network_dns" scale="4" />

DNS resolves names to addresses. A domain is a branch of the naming tree. Within it, an A record points a name at an IPv4 address. The DNS server needs its own working address to join the network. The address you enter beside a record belongs to the device that name should find.

## Managing a domain

Attach the ME DNS Server to a powered ME grid with a [root server](root-ipv4.md), a channel and a valid lease. Right-click it, enter the domain it should manage, add records and choose Save. You can save an empty domain and create records later.

Each server manages one domain. Enter a host name relative to that domain, use `@` for the domain itself, or enter a full name ending in a dot within that domain. Labels use letters, digits and internal hyphens, separated by dots. Names ignore case. A full name has one A record in a domain. Remove a row with its cross and save. Clearing both the domain and all records withdraws the domain.

## Subdomains and lookups

If several zones cover a name, the server managing the most specific domain answers. A missing record there yields a name lookup failure. When two active servers claim exactly the same domain, change one of the zones. This can happen when two grids merge.

Use `resolve <name>` to read the host record from DNS. An online DNS server can return the record even when the target is disconnected or powered down. With `ping <name>`, LoomShell first resolves the name through DNS, then checks whether the resulting address answers. If resolution works but ping fails, check the target interface, power, channels, lease and route. A saved record keeps the address you entered until you edit it. A [DHCP reservation](dhcp.md) helps keep the mapping stable.

For [wireless SSH](../factory/wireless.md) or a [cross-factory service](../loom/network.md), point the name at the factory router’s reachable WAN address. From that factory’s own script, `bind("dns:press.factory.test").one()` can select a local machine if the named record points at its LAN address.

## Recipes

<RecipesFor id="ifn:network_dns" />
