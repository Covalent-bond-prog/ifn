---
navigation:
  title: Overloaded Wireless Networks
  icon: ifn:wireless_router_overload
  parent: ifn:index.md
  position: 15
item_ids:
  - ifn:wireless_router_overload
  - ifn:lightning_channel_card
  - ifn:overload_root
  - ifn:overload_terminal
---

# Overloaded Wireless Networks

Insert a Lightning Frequency Card in a wireless router, enter the frequency and press **Tune**. Only Lightning Tech devices bound to that frequency can join. They can connect without network cards. Remove the upgrade to resume normal card access.

An overloaded wireless router covers its dimension and provides 128 wireless channels and built-in DHCP. Connect its WAN port by cable.

## Overloaded wireless root

Craft the unit in an [overload assembly matrix](../factory/overload_matrix.md). **The entire matrix explodes on completion.** Collect the product at the former core. Remove any upgrades you want to keep before the final step.

Place the unit against a powered wireless overloaded controller or its advanced variant. Use the unit to open DHCP or sneak and use an empty hand for DNS. The root connects wireless cards across dimensions, supplies ME power to connected devices and aggregates compute from reachable pool controllers. Every half second, it draws ME power to charge online devices with a valid address and an unsided FE input, using the configured AE-to-FE conversion rate.

## Domain administration

Place an overloaded factory control terminal on the main network. A normal click opens the AE-style ME storage terminal. After logging in as the root server owner, use the left toolbar button to enter LoomShell and enter `ls /net` to list online factories. Each share uses its router IP. Enter `cd /net/<IP>` and check the destination in the prompt. The factory system disk is mounted at `/` and its data disk at `/data`. Use `ls`, `cat`, `nano` and `run` to manage files and scripts. Return with `cd /net`. Sneak-use the terminal to open LoomShell directly.

## Recipes

<Recipe id="ifn:sequence/make_wireless_router_overload" fallbackText="" />

<Recipe id="ifn:sequence/make_lightning_channel_card" fallbackText="" />

<Recipe id="ifn:sequence/make_overload_root" fallbackText="" />

<Recipe id="ifn:sequence/make_overload_terminal" fallbackText="" />
