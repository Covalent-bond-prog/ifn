---
navigation:
  title: Factory Wireless Access Terminal
  icon: ifn:wireless_terminal
  parent: ifn:index.md
  position: 17
item_ids:
  - ifn:wireless_terminal
---

# Factory Wireless Access Terminal

<ItemImage id="ifn:wireless_terminal" scale="4" />

The terminal travels with the player. The files and running programs stay at the factory. The handheld has its own address, 1 KiB of memory and 1 KiB of storage. After SSH login the prompt identifies the factory that executes your commands.

## Linking and logging in

At a local panel of the formed factory, the owner runs `passwd` and enters the root password at the separate prompt. Read the factory router’s **WAN address** on the upstream network with [engineer goggles](../network/status.md). Every factory uses `192.168.0.1` internally. From outside, use the WAN address that identifies this particular factory or a [DNS name](../network/dns.md) pointing to it.

Place the charged terminal in the linking slot of a [Wireless Access Point](ae2:items-blocks-machines/wireless_access_point.md) on the main grid, or sneak-use it on the access point. Open the terminal in range and check its mobile DHCP address. Run `ping <router-WAN-or-name>`, then `ssh root@<router-WAN-or-name>`, substituting the address or name you just checked. Enter the password when prompted. After login, `pwd` shows the remote working directory.

Closing the terminal preserves the login. Use `exit` to disconnect, or leave the game to end the session. If ping fails, check charge, coverage and the upstream lease. If ping works but login fails, check root password setup at the local panel.

## Quantum Bridge Card

With the terminal in your main hand and a Quantum Bridge Card in your off hand, sneak-use an ordinary block to install the card. Repeat with one of a matched pair of entangled singularities. Put its partner in a formed, powered Quantum Bridge on the bound main network. The terminal can then reach that network from outside wireless coverage. Repeat with an empty off hand to retrieve the singularity and card in turn.

## Recipes

<RecipesFor id="ifn:wireless_terminal" />
