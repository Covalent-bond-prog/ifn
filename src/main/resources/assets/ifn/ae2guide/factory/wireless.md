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

On a formed factory's local panel, have the owner run `passwd` to set the root password. Look at the factory router with goggles and note its IP on the parent network. The fixed address `192.168.0.1` belongs to the local LAN. Remote login uses the **router address** reachable from the terminal's bound network.

1. Set up an [AE2 Wireless Access Point](ae2:items-blocks-machines/wireless_access_point.md) on the main network with DHCP. Insert a charged factory terminal into the linking slot, or sneak-use it on the access point.
2. Open the terminal in range and check its mobile IP. It has 1 KiB each of memory and storage and uses SSH for remote access.
3. Run `ping 10.0.0.105` with the actual router WAN address. Once it replies, enter `ssh root@10.0.0.105` and type the password at the prompt. After login, `ls /data` lists the remote data disk.
4. Close and reopen the terminal to resume. Type `exit` to disconnect. Leaving the game ends the login. If it fails, check charge, coverage, DHCP lease, router network and the local root password setup.

For long-distance access, hold the terminal in your main hand and a Quantum Bridge Card in your off hand. Sneak-use an ordinary block to insert it, then repeat with one of a matched pair of singularities. Place its partner in a formed, powered Quantum Bridge on the bound main network. Repeat with an empty off hand to retrieve the singularity and card in turn.
