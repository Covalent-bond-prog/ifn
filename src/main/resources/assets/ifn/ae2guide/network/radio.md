---
navigation:
  title: Wireless Routers and Network Cards
  icon: ifn:wireless_router_l3
  parent: ifn:index.md
  position: 4
item_ids:
  - ifn:wireless_router_l3
  - ifn:wireless_router_l6
  - ifn:wireless_router_l9
  - ifn:wireless_router_max
  - ifn:wireless_network_card
  - ifn:wireless_range_card
  - ifn:wireless_instant_card
---

# Wireless Routers and Network Cards

Cable the front WAN port to the upstream network. Once the router has an IP and one channel, select [routing or bridging](router.md). The five LAN sides share two additional wired connections. L3, L6, L9 and MAX provide 8, 16, 32 and 128 wireless channels respectively.

## Connecting devices

Use a Wireless Network Card on a device to install it. A wired connection takes priority. Once unplugged, the device chooses the nearest compatible access point in range. Sneak and use an empty hand on the device to recover the card.

Coverage starts at 32 blocks. Connecting takes two ticks per block of straight-line distance, rounded up to the next block. Once connected, the device requests an address from the DHCP server for the selected mode. Check its MAC and IP on the leases page.

## Upgrades

The upgrade panel accepts two Wireless Range Cards. Each adds five blocks of coverage and 20% of the base power draw. A Wireless Instant Card removes the distance delay.

## Recipes

<Recipe id="ifn:sequence/make_wireless_router_l3" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_l6" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_l9" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_max" fallbackText="" />

<RecipesFor id="ifn:wireless_network_card" />

<RecipesFor id="ifn:wireless_range_card" />

<Recipe id="ifn:sequence/make_wireless_instant_card" fallbackText="" />
