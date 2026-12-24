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
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# Workshops

Mark out a rectangle on a formed [factory floor](floor.md). Replace the entire footprint with Workshop Floor, **including the tiles beneath the walls**. Start the walls one block above the floor. Complete every corner, build at least two blocks high and leave no gaps between wall layers. The factory checks the structure every 20 ticks. Right-click the controller for status. Publishing patterns requires factory power, a running LoomOS and an active ME uplink.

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

Use shielded walls outside and soundproof walls inside. Place one controller against the inner wall. Insert up to nine crafting patterns. All Molecular Assemblers inside share those patterns. Each adds one craft per tick to the pool. Two assemblers can handle an order of 32 crafts in batches of two.

Place each [Sequence Assembler](sequence.md) entirely inside the powered room. Each Molecular Assembler increases the batch limit of every Sequence Assembler by one, up to four extra copies and 64 copies total. Each Acceleration Card in a Molecular Assembler adds 25% speed to every step and final assembly. The room can double speed, multiplying the effect of each machine’s own cards. Material and energy costs still scale with the number of copies.

For example, give two Molecular Assemblers two cards each. A Basic Sequence Assembler can now make four lightning rods in one batch, taking 10 ticks for each input and 30 ticks for final assembly. Check the controller for device counts and bonuses. Upgrades refresh on the next factory scan. Speed changes apply to the next step. If the factory loses power or removing an assembler lowers capacity below the current batch size, that batch pauses until capacity returns.

## Simulated crafting and processing

Both rooms need a working network room in the same factory. Place one controller against the inner wall of each room.

- For crafting, build reinforced outer walls and shielded inner walls. Insert up to nine crafting patterns. Disable fluid substitution for recipes with fluid alternatives. Simulated workshops accept item inputs only.
- For processing, build reinforced, soundproof and shielded walls from outside to inside. Put a machine item in the first slot and up to eight processing patterns in the others. The machine stays in its slot. Supported machines include furnaces, blast furnaces, smokers, stonecutters, AE2 Inscribers, single-block IFN sequence machines and single-block machines with an adapter. List reusable presses in the outputs too. Unknown machines, fluid processing patterns and mismatched recipes will not publish.

### Run a batch and compare solvers

1. Right-click the controller. Use the upper arrows to select an installed pattern. Only patterns in this controller can run here. The lower arrows page through the tensor. Hover over a row to see its full text. Before your first order, the table previews ingredients, products and returned containers for one run.
2. Leave the solver set to `/os/lib/greedy.ls` and place an order at an ME terminal. Once the crafting CPU selects the actual ingredients and batch size, the workshop issues one ticket for that batch. The table now shows the targets to fit. Rows marked `!` require an exact match. Examples include items with data components, ingredients that leave containers and reusable presses.
3. Hover over the status or **Log & gain** to see the ticket ID, batch size and results. Compare the baseline cost `base` with your solution's `cost`. The total absolute error is `L1`. Production takes `ticks` game ticks against a baseline of 40. Waiting for compute and solving take additional time.
4. Enter `/os/lib/descent.ls` in the solver field. Click **Apply** or press Enter. Repeat the order and compare times for equal batch sizes. Each slot stores its own path. Press Esc to discard edits. Clear the field and apply to restore the default.

The default script fills each row with as many 7-unit operations as it can, then uses 4s and 1s for the remainder. The second script also tries other combinations and shared operations across neighboring rows. Run `cat /os/lib/std/solver.ls` in [LoomShell](../loom/os.md) to read both algorithms.

### How a solution earns a speedup

For each ingredient, the workshop selects the first pattern published by any workshop in the same factory that lists this ingredient as its primary output. It expands one level, rounding up the number of runs needed for the whole batch. It skips that branch if the current recipe returns the ingredient or the upstream recipe consumes the ingredient or any output of the current recipe. Identical materials share a row. The workshop also skips a branch if it would take the ticket past 81 rows or any quantity past the unsigned 128-bit limit. Upstream quantities affect the score only. The workshop never charges for those ingredients twice.

Divide each quantity by the shared `scale` and round up to get a target between 1 and 1,000,000. **The solution changes production time only.** The workshop still consumes all ingredients and delivers the recipe's products and returned containers. Overshooting a target gives no extra items.

The solver script produces four integer weights per row in order. Each weight is the number of times to use that operation, from 0 to 1,000,000. Join all weights with commas and no spaces. The last row's fourth weight must be zero.

| Position | Effect per use | Cost |
| --- | --- | --- |
| 1 | Add 1 to this row | 8 |
| 2 | Add 4 to this row | 15 |
| 3 | Add 7 to this row | 23 |
| 4 | Add 3 each to this row and the next | 16 |

For a single target of 32, `32,0,0,0` costs 256. With `0,1,4,0`, one 4 and four 7s give exactly 32 at a cost of 107. Production takes 17 ticks instead of 40. For two targets of 3, the default solver works row by row and production takes 40 ticks. Switch to `/os/lib/descent.ls` to get `0,0,0,1,0,0,0,0`. One shared operation covers both rows, reducing production to 14 ticks.

The baseline cost is eight times the sum of all targets. Add up the absolute errors for each row to get `L1`. Errors on different rows cannot cancel out. The solution costs the sum of operation costs plus `12 × L1`. Round `40 × solution cost ÷ baseline cost` up to get the production time in ticks.

- A mismatch on any `!` row or a total error above 20% of the target sum rejects the solution.
- Above 5% and up to 20% error, production takes at least 30 ticks. At 5% or less, the regular formula applies.

### Solve tickets with LoomScript

Use `nano /home/mine.ls` in LoomShell to save this script. Set the slot's solver path to `/home/mine.ls`. The workshop starts an isolated LS job for each batch. Replace `solver.greedy(t)` with your own algorithm as you experiment.

~~~ls
import "std/solver" as solver;
let t = solver.next();
if (t == "") { return 0; }
let answer = solver.greedy(t);
solver.commit(t, answer);
return 0;
~~~

Custom paths must start with `/home/`, end in `.ls` and fit within 120 characters. An automatic job loads only the selected script and `std/solver`. It can read its ticket but cannot interact with the world. A ticket with `k` rows prepays `32 + 4 × k` CU at 4,096 steps per CU. This payment can span several ticks. The job has 64 KiB of memory. Submit once. A return value of `QUEUED` means the workshop will check the solution. A failed job or rejected solution uses baseline speed.

To handle tickets from a regular LS job, set the slot to `@ls`. Save the example below as `/home/manual.ls`, place an order and enter `run /home/manual.ls` as root in this factory. Regular jobs use the factory’s compute and memory. If tickets expire, check `compute` and `meminfo`, then try a compute pool or a shorter program. This example takes one ticket. An empty string from `next()` means no ticket is available.

~~~ls
import "std/solver" as solver;
let t = solver.next();
if (t == "") { return 0; }
let answer = solver.coordinateDescent(t);
print solver.commit(t, answer);
print solver.read(t, "status");
print solver.read(t, "detail");
return 0;
~~~

`solver.size(t)` returns the row count. `solver.target(t,i)` returns the numeric target at zero-based index `i`. `solver.read(t,key)` returns text. Read `item0`, `qty0`, `target0` and `hard0` for the first row's item, raw quantity, scaled target and exact-match flag. Read `batch`, `scale`, `baselineSteps` and `deadline` for the actual operation count, scale, baseline cost and expiration tick. Read `detail` for the ticket ID, diagnostics and, once graded, cost and production time.

Manual submission returns `OK` or an `ERR_*` code. For `ERR_FIT`, check the total error. For `ERR_CONSERVATION_VIOLATION`, check the exact-match rows. For `ERR_TOPOLOGY`, remove the last row's link to the next row. The same job can correct a rejected solution before the deadline. A different process receives `ERR_OWNER` on submission. A changed order invalidates the ticket and returns `ERR_STALE`. A ticket is bound to the actual ingredients, pattern, processing machine, order and batch size. It accepts one successful submission. If an active order goes 1,200 ticks from ticket issue without an accepted solution, the controller reports `ERR_EXPIRED` and runs the batch at baseline speed.

### Batch size and delivery

Production also consumes compute. The first CU covers up to 32 operations per batch. Each additional CU doubles the limit. Furnaces, blast furnaces, smokers and stonecutters count one operation per input item. A furnace pattern with 64 sand takes 64 operations. Other machines default to one operation per pattern execution.

Each simulated workshop can run up to 18,446,744,073,709,551,615 operations per tick across all crafting CPUs. Individual jobs still depend on AE2's quantity limits, ingredients, power, CPU capacity and storage space. The factory router holds products and returned containers until the original network accepts them. Breaking the router puts undelivered items in order recovery cells.

## Displays and holograms

Stack compute columns in the four corners. Their end caps join automatically. Tile up to 1,024 panels into a rectangle. Attach one hub along the outside edge facing the same way. Connect a factory cable to the back of the hub. It takes one channel and no IP address. Each panel adds two channels, so a 14×7 wall needs 197 channels. Loss of power or channels blanks the screen. Right-click the hub with an empty hand to switch inputs. Sneak and right-click to check status.

HDMI 1 follows the simulation controller in the same room. It previews the first valid pattern until a ticket supplies batch size, verified cost and production time. The speed multiplier divides the 40-tick baseline by the verified duration. Surround a projector with eight projection frames at the same level. Keep five blocks clear over the entire 3×3 base. The hologram represents the output item type.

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

Sneak and right-click with an empty hand to cycle through blueprints. The base set includes the network room (8×8×6), sequence assembly (8 wide, 16 deep, 8 high), simulated crafting and simulated processing (both 32×32×32). Installing the relevant mods adds lightning, soundproof lightning, petrochemical and Pandora blueprints. Right-click to start, pause or resume. Allow space for the unit outside the footprint. A simulation hall also needs an operating network room. Feed FE to the energy acceptor behind the display to power its local AE grid.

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
