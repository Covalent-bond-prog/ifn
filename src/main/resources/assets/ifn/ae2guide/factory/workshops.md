---
navigation:
  title: Workshops
  icon: ifn:network_room_controller
  parent: ifn:index.md
  position: 19
item_ids:
  - ifn:compute_column
  - ifn:projector
  - ifn:projector_frame
  - ifn:display_panel
  - ifn:display_hub
  - ifn:workshop_builder
  - ifn:workshop_floor
  - ifn:soundproof_wall
  - ifn:reinforced_wall
  - ifn:cleanroom_wall
  - ifn:pressure_wall
  - ifn:sealed_pressure_wall
  - ifn:heatproof_wall
  - ifn:shielded_wall
  - ifn:rack
  - ifn:workshop_light
  - ifn:workshop_strip_light
  - ifn:workshop_grid_light
  - ifn:workshop_ring_light
  - ifn:workshop_ray_light
  - ifn:radiator
  - ifn:shielded_door
  - ifn:glass_door
  - ifn:sealed_door
  - ifn:rack_switch_p1200
  - ifn:rack_switch_p1500
  - ifn:rack_switch_p1900
  - ifn:rack_switch_h600
  - ifn:rack_switch_h900p
  - ifn:network_room_controller
  - ifn:equipment_controller
  - ifn:data_collector
  - ifn:service_lift
  - ifn:parallel_module
  - ifn:igk_1000
  - ifn:igk_2000
  - ifn:igk_3000
  - ifn:igk_4000
  - ifn:igk_5000
  - ifn:igk_6000
  - ifn:igk_h100
  - ifn:igk_h100plus
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# Workshops

Mark out a rectangle on a formed [factory floor](floor.md). Replace the entire footprint with Workshop Floor, **including the tiles beneath the walls**. Start the walls one block above the floor. Complete every corner, build at least two blocks high and leave no gaps between wall layers. The factory checks the structure every 20 ticks. Right-click the controller for status. Check factory power, LoomOS and the ME uplink before using workshop services.

A Sequence Assembly Workshop with a **16×8** or **8×16** footprint must be **8** blocks tall. Either simulated workshop with a **32×32** footprint must be **32** blocks tall. These dimensions include the floor, all wall layers and the roof. Continue each wall ring through the top layer. Fill the center with the innermost wall material, workshop lights or radiators. These base workshops can stay open at other sizes. The lightning, petrochemical and Pandora workshops each require a full roof as shown in their blueprints. Displays may sit just below a tall roof. Controllers and ordinary machines remain subject to the factory’s range card height limit.

## Network room

<BlockImage id="ifn:network_room_controller" scale="3" />

Build a ring of shielded walls. Place at least one Network Room Controller against the floor or an inside wall. A 5×5 example uses 25 floor tiles and 32 wall blocks, leaving a 3×3 interior.

Right-click the controller and use the arrows to browse device names, LAN addresses and connection states. Insert up to three Wireless Range Cards in the top-left slots. The highest count in any one controller applies to the whole factory. Install cards before expanding. Removing a required card deactivates an oversized factory until you restore the card or shrink the floor.

| Cards | Maximum floor | Height above floor |
| --- | --- | --- |
| 0 | 32×32 | 8 |
| 1 | 48×48 | 9 |
| 2 | 80×80 | 10 |
| 3 | 96×96 | 16 |

Each switch inside a valid network room doubles the factory router's base forwarding slots. The total is capped at 4,200,000,000. Actual devices still need [cabling, channels and addresses](lan.md).

## Racks and workshop doors

Each rack has 8U, numbered from the bottom. Use a switch on the front to fill two consecutive units. If there is no space above, the rack tries the unit below. Right-click either half with an empty hand to remove the switch. Sneak and right-click with an empty hand to inspect it. Stack two racks to hold eight switches. Other equipment blocks occupy 1U and remain off. Existing ME switches work either on their own or as 2U modules.

A powered factory runs rack switches in valid network rooms. Each doubles the base slots. Then each copper port adds one slot, subject to the same factory cap. Optical ports and switching speeds are reserved for Star Sky Craft.

| Model | Copper | Optical | Switching speed |
| --- | --- | --- | --- |
| IFN P1200 | 8 | 2 | 24 Gbps |
| IFN P1500 | 16 | 4 | 48 Gbps |
| IFN P1900 | 24 | 4 | 128 Gbps |
| IFN H600 | 6 | 6 | 240 Gbps |
| IFN H900P | 12 | 8 | 480 Gbps |

Glass doors fit all wall types. Shielded doors fit shielded walls. Sealed doors fit pressure, sealed pressure and cleanroom walls. Face across the wall when placing. Pair matching doors with opposite outer hinges for manual and redstone control. After a player passes through, the door closes once the opening has been clear for about 0.6 seconds. A double door waits for both leaves to clear. Continuous redstone power holds it open. Opening a door without passing through leaves it open. Open doors still complete the wall. Adjacent walls of the same material share a continuous trim.

## Ceiling lights and radiators

<Row>
  <ItemImage id="ifn:workshop_light" scale="2" />
  <ItemImage id="ifn:workshop_strip_light" scale="2" />
  <ItemImage id="ifn:workshop_grid_light" scale="2" />
  <ItemImage id="ifn:workshop_ring_light" scale="2" />
  <ItemImage id="ifn:workshop_ray_light" scale="2" />
  <ItemImage id="ifn:radiator" scale="2" />
</Row>

Fit ceiling lights flush or hang them in rows for light level 15. Craft a diffuse panel and use a stonecutter to choose a twin tube, grid or ring light. Each style converts back to one diffuse panel in the stonecutter.

Craft a violet beam light from one diffuse panel, two amethyst shards and one block of Quartz Glass. The beam shines up to 16 blocks straight down and casts a violet spot on the first solid surface it hits. Nearby blocks still use vanilla lighting without a color tint.

All five lights and the radiator are registered ceiling fixtures. For a workshop that requires a roof, fill the ceiling with the specified wall material. You can swap any interior ceiling tile for a light or radiator and back again. The walls around the perimeter still need their required materials. Radiator fans spin on the client without changing power use or production speed.

## Sequence assembly workshop

<BlockImage id="ifn:crafting_workshop_controller" scale="3" />

Build shielded walls outside and soundproof walls inside. Place one controller against the inner wall. Right-click it to see the address, parallel capacity, step, batch size and output port. Use LoomScript's `std/sequence` to supply ingredients in order and extract finished items through the 128 logical ports. This controller has no pattern slots. Only this workshop can assemble IGK computing platforms.

The initial parallel limit is 2. Place parallel modules in the northwest and southeast mounting columns, one block in from both edges of the interior, at heights 3, 4 and 5 above the floor. Each multiplies the limit by 64, up to 2,147,483,647. The first input sets the batch size. Supply the same number of runs at each step and collect from the specified output port. A power outage pauses assembly.

For each run, supply the first item to the listed port, then Calculation Processors to port 92 and Engineering Processors to port 127. Collect one platform from port 128.

| Platform | First item | Initial port | Calculation | Engineering | Operations per tick |
| --- | --- | --- | --- | --- | --- |
| IGK 1000 | `ifn:factory_casing` | 64 | 2 | 2 | 1 |
| IGK 2000 | IGK 1000 | 65 | 3 | 3 | 2 |
| IGK 3000 | IGK 2000 | 66 | 4 | 4 | 4 |
| IGK 4000 | IGK 3000 | 67 | 5 | 5 | 8 |
| IGK 5000 | IGK 4000 | 68 | 6 | 6 | 16 |
| IGK 6000 | IGK 5000 | 69 | 7 | 7 | 32 |
| IGK H100 | IGK 6000 | 70 | 8 | 8 | 64 |
| IGK H100 Plus | IGK H100 | 71 | 9 | 9 | 128 |

## Equipment workshop and data collection

<BlockImage id="ifn:equipment_controller" scale="3" />

Form a network room and expand the factory. Select the `equipment` blueprint to build a 36×36×24 workshop with reinforced outer walls and shielded inner walls. The controller and data collector are on the ground floor. Right-click the lift with an empty hand to go up, or sneak and right-click to go down. Install 2U IGK platforms in racks on the upper floors. Training and inference share computing capacity and draw factory power.

Check the controller, collector and production device addresses in the network room. Connect the machines to factory cables and check that they have channels and addresses. Sign in to LoomShell as root. Substitute the equipment controller address in the first command and the production device address in the third. The first command prompts for a password.

```
ifn -u root -p 192.168.0.33 -tr true
col data /samples
col -p 192.168.0.21
collector
```

Press `q` to exit the monitor. Run `col sources` to list subscriptions and `col clear` to remove them. For a remote machine, use `col -p ROUTER_IP/DEVICE_IP`. The remote factory must grant your factory read access to port 1 of the `collector` service. Use `false` in the first command to stop collection.

Complete an operation on a subscribed machine. Each SNBT record includes the timestamp, operation, inputs and returns by slot, net consumption, output, item components and run count. Allow disk space for these files. Training uses up to 256 recent samples held in the equipment controller. Sequence assembly records are excluded from training.

| Source | Supported operations |
| --- | --- |
| Molecular Assembler | Crafting, including retained ingredients and returned containers |
| Furnace, Blast Furnace, Smoker | Smelting, blasting and smoking respectively |
| AE2 Inscriber and Charger | Inscribing, processor assembly and recipe-based charging |
| With Mekanism installed | Deterministic item recipes in the Crusher, Enrichment Chamber, Energized Smelter and their factory variants |

Processes involving fluids, chemicals or randomized byproducts require dedicated adapters.

## Simulated crafting and processing

Both workshops require a formed network room and equipment workshop in the same factory. Simulated crafting uses reinforced outer walls and shielded inner walls. It accepts crafting recipes. Simulated processing adds a soundproof layer between those walls and supports both crafting and adapted processing operations.

Run `col train 32`, monitor epochs with `collector`, then run `col deploy` for an API key. After collecting a sample of sand smelted into glass, replace KEY and the example addresses below. The processing workshop here is 192.168.0.34.

```
industrial 192.168.0.34 connect 192.168.0.33 KEY
industrial 192.168.0.34 submit {"target":"minecraft:glass","count":16}
industrial 192.168.0.34 status
```

In LoomScript use `import "std/industrial" as ind;` for `ind.train`, `ind.deploy`, `ind.connect`, `ind.submit`, `ind.status` and `ind.cancel`. Refresh your key after retraining or redeployment. Request a whole multiple of the output per run.

The model predicts materials from samples. Only after reserving them does the controller verify the current recipe. Printing 64 logic circuits borrows one logic press and consumes 64 gold ingots. The press returns to ME after delivery. Assembling processors consumes the printed circuits, printed silicon and redstone. Baking eight cakes returns 24 empty buckets. If a tool changes durability or components, supply a separate starting tool per run. Each used tool returns in the state specified by the recipe.

`WAIT_MATERIAL` means some items are missing. Use `industrial 192.168.0.34 cancel` to release reserved items. An invalid prediction costs the batch's consumables and returns borrowed tools, one strange product and one failure report. When ME is full, the controller holds pending deliveries.

## Displays and holograms

Stack compute columns in the four corners. Their end caps join automatically. Tile up to 1,024 panels into a rectangle. Attach one hub along the outside edge facing the same way. Connect a factory cable to the back of the hub. It takes one channel and no IP address. Each panel adds two channels, so a 14×7 wall needs 197 channels. Loss of power or channels blanks the screen. Right-click the hub with an empty hand to switch inputs. Sneak and right-click to check status.

HDMI 1 follows the simulation controller in the same room. It shows the target, quantity and inference progress for an order. Surround a projector with eight projection frames at the same level. Keep five blocks clear over the entire 3×3 base. The hologram represents the output item type.

HDMI 2 accepts LoomShell text. Run `display list` to identify local hubs and `display info` to check the terminal’s 36 KiB of VRAM. As root, run `display write 1 Line ready` or `display load 1 /home/log.txt` to send UTF-8 text to the first screen. The viewport shows the first lines and clips long rows. Run `display clear 1` to clear it or `display select 1 1` to restore workshop telemetry. Only the input selection persists. Resend text after disconnecting or reloading.

<ifn:WithMod id="ae2lt">

[Lightning processing workshop](lightning_processing.md)

</ifn:WithMod>

<ifn:WithMod id="immersiveengineering">

[Ultra-high-pressure petrochemical workshop](petrochemical.md)

</ifn:WithMod>

<ifn:WithMod id="oritech">

[Pandora-class core simulation workshop](pandora.md)

</ifn:WithMod>

## Workshop builder

<BlockImage id="ifn:workshop_builder" scale="3" />

Place the unit on the factory floor. Its back faces the center of the entrance wall one block away. Attach a powered factory cable to the side. The unit needs a unique factory IP address and one channel. Look up the address on the network room panel.

Sneak and right-click with an empty hand to cycle through blueprints. The base set includes the network room (8×8×6), sequence assembly (8 wide, 16 deep, 8 high), equipment (36×36×24), simulated crafting and simulated processing (both 32×32×32). Installing the relevant mods adds lightning, soundproof lightning, petrochemical and Pandora blueprints. Right-click to start, pause or resume. Allow space for the unit outside the footprint. Build the network room before the equipment workshop. Both must be operational to use a simulation workshop. Feed FE to the energy acceptor behind the display to power its local AE grid.

**The only material port is logical face α.** Hoppers, pipes and adjacent inventories have no access. Use `io/materials 192.168.0.21` to see α stock and the full blueprint bill. Replace the sample IP throughout. This standalone LS example transfers the floor tiles for one assembly hall from the main ME grid.

```
import "std/sequence" as sq;
let m = bind("ip:192.168.0.21").one();
sq.put(m, "alpha", "ifn:workshop_floor", 128);
```

Repeat `sq.put` for the other materials. After construction, use `sq.take(m, "alpha", "ifn:factory_floor", 128)` in a script with the same import and binding to recover displaced tiles into ME. Each floor type has a limit of 4,096, other materials 8,192 each, with 16,384 items total. Only plain blueprint items and factory floor tiles are accepted. Automatic sourcing leaves α stock untouched and refuses new `put` calls. You can still withdraw items.

Run `passwd` to set the factory password first. With write access, use `io/auto -u root -p 192.168.0.21 true` in LoomShell, replacing the example IP with the unit’s address. Enter the factory password at the hidden prompt. Press Ctrl+C to cancel. You may supply the password immediately after `-p` on the same line. Use `false` or `f` to return to scripted supply. The username may be root or your own player name if you have factory write access.

Automatic mode draws from the main ME grid, then from factory bus storage. Changing modes does not start an idle job. The unit surveys the site, builds layer by layer and checks the completed workshop. It advances up to two blueprint steps per tick on floors of 128 blocks or less and four on larger floors. At 20 TPS with supplies ready, a network room takes about 6 seconds and a sequence assembly workshop about 19 seconds. Matching blocks cost nothing. Only factory flooring can be replaced. Make room for returned tiles and cancelled placements. Restock or restore the connection to continue. If the inspection detects damage, check the site and right-click to resume.

## Recipes

<RecipesFor id="ifn:workshop_floor" />

<RecipesFor id="ifn:soundproof_wall" />

<RecipesFor id="ifn:reinforced_wall" />

<RecipesFor id="ifn:cleanroom_wall" />

<RecipesFor id="ifn:pressure_wall" />

<RecipesFor id="ifn:sealed_pressure_wall" />

<RecipesFor id="ifn:heatproof_wall" />

<RecipesFor id="ifn:shielded_wall" />

<RecipesFor id="ifn:network_room_controller" />

<RecipesFor id="ifn:crafting_workshop_controller" />

<RecipesFor id="ifn:equipment_controller" />

<RecipesFor id="ifn:data_collector" />

<RecipesFor id="ifn:service_lift" />

<RecipesFor id="ifn:parallel_module" />

<RecipesFor id="ifn:simulated_crafting_controller" />

<RecipesFor id="ifn:simulated_processing_controller" />

<RecipesFor id="ifn:rack" />

<RecipesFor id="ifn:workshop_light" />

<RecipesFor id="ifn:workshop_ray_light" />

<RecipesFor id="ifn:radiator" />

<RecipesFor id="ifn:shielded_door" />

<RecipesFor id="ifn:glass_door" />

<RecipesFor id="ifn:sealed_door" />

<RecipesFor id="ifn:rack_switch_p1200" />

<RecipesFor id="ifn:rack_switch_p1500" />

<RecipesFor id="ifn:rack_switch_p1900" />

<RecipesFor id="ifn:rack_switch_h600" />

<RecipesFor id="ifn:rack_switch_h900p" />

<RecipesFor id="ifn:compute_column" />

<RecipesFor id="ifn:projector" />

<RecipesFor id="ifn:projector_frame" />

<RecipesFor id="ifn:display_panel" />

<RecipesFor id="ifn:display_hub" />

<RecipesFor id="ifn:workshop_builder" />
