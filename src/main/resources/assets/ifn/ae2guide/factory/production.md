---
navigation:
  title: Sequence Assembly Recipes
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 9
item_ids:
  - ifn:rubber_duck
  - ifn:computer_networks
---

# Sequence Assembly Recipes

## Making the first assembler

Craft the Basic assembler at a crafting table. Give it power, open its panel to [assign α and β](sequence.md), and feed the faces in recipe order with hoppers. It can work on a powered standalone ME grid, so it can manufacture the controller parts for your first factory. For Printed Silicon and processors, see the [AE2 Inscriber](ae2:items-blocks-machines/inscriber.md).

<Recipe id="ifn:sequence_basic" />

## Choosing a production route

Floors, casings, low-tier disks and many early network devices have crafting-table recipes. When making a batch, check the sequence alternative. Four factory casings cost four iron ingots, four Smooth Sky Stone blocks and one Quartz Glass at a table. In a Basic assembler the same four casings take two ingots, three Smooth Sky Stone and one Quartz Glass.

The Basic assembler makes the Certus assembler. Certus makes pool equipment, wireless terminals and mid-tier disks, as well as the Fluix assembler. Fluix unlocks the highest storage, memory, router and power tiers. Keep the earlier machines, since every sequence recipe names its machine tier. The first three tiers use Minecraft, AE2 and IFN alone. Supported integrations can add more machines.

## Reading the tables

Follow each row from left to right. The final column gives the extraction face. Multiply every input and the output count by the batch size. The white cable recipe represents all sixteen colors, each using matching AE2 Covered Cable. These tables describe the recipes shipped with IFN. Recipe cards on equipment pages use the recipes loaded in the current world.

## Made in the Basic Sequence Assembler

| Product | Input sequence | Output face |
| --- | --- | --- |
| Lightning Rod | α Copper Ingot → β Redstone Dust | α |
| Inexplicable Assembly Product | β Iron Nugget → α Flint | β |
| Factory Energy Input Hatch L2 | α Energy Acceptor → β Factory Casing → α Annihilation Core | α |
| Factory Energy Output Hatch L2 | β Energy Acceptor → α Factory Casing → β Formation Core | α |
| White Factory Cable ×4 | β White ME Covered Cable ×2 → α Iron Ingot | α |
| Factory Casing ×4 | α Smooth Sky Stone Block ×3 → β Iron Ingot ×2 → α Quartz Glass | α |
| Factory Controller Panel | β Illuminated Panel → α Factory Casing → β Engineering Processor → α Factory Program Data | α |
| Factory DHCP Unit | α ME DHCP Server → β Factory Casing → α Quartz Fiber | α |
| 1k ME Factory Data Storage Cell | β 1k ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 4k ME Factory Data Storage Cell | β 4k ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 1k ME Factory Data Storage Component | β Engineering Processor → α Certus Quartz Crystal ×2 → β Redstone Dust ×2 | α |
| 4k ME Factory Data Storage Component | α 1k ME Factory Data Storage Component ×3 → β Calculation Processor → α Redstone Dust ×2 | α |
| ME Factory Data Cell Housing | β Quartz Glass → α Iron Ingot ×2 → β Fluix Crystal → α Redstone Dust | α |
| Factory Drive | α ME Drive → β Factory Casing → α Quartz Fiber | α |
| Factory Floor ×8 | α Smooth Stone ×3 → β Quartz Fiber → α Iron Ingot | α |
| Factory Router L3 | α ME Router L3 → β Formation Core → α Factory Casing | α |
| Factory Address Configurator | β Printed Silicon → α Logic Processor → β Copper Ingot | α |
| Factory Memory Block | α 1k ME Storage Component → β Factory Casing → α Printed Silicon ×2 | α |
| Factory Memory Card (4K) | α Factory Memory Card (1K) ×3 → β Calculation Processor → α Redstone Dust ×2 | α |
| Factory Memory Slot | α Factory Memory Block → β Quartz Fiber → α Factory Casing | α |
| ME DNS Server | β Factory Address Configurator → α Factory Casing → β Calculation Processor | α |
| ME DHCP Server | β Factory Address Configurator → α Factory Casing → β Logic Processor | α |
| Network Engineer Goggles | β Leather → α Quartz Glass ×2 → β Logic Processor | α |
| ME Router L3 | α Logic Processor → β Factory Casing → α Fluix ME Glass Cable | α |
| ME Switch | α Copper Ingot → β Factory Casing → α Fluix ME Glass Cable | α |
| Network Configurator | α Factory Address Configurator → β Certus Quartz Crystal → α Iron Ingot | α |
| Factory Program Data | β Blank Pattern → α Certus Quartz Crystal → β Redstone Dust | α |
| Root Server Controller Unit | α ME Controller → β Charged Certus Quartz Crystal ×2 → α Logic Processor | α |
| Basic Sequence Assembler | β Crafting Table → α Piston → β Certus Quartz Crystal → α Iron Ingot | α |
| Certus Sequence Assembler | α Certus Quartz Crystal ×4 → β Factory Casing → α Calculation Processor → β Piston | α |
| Factory Memory Card (1K) | α Printed Silicon ×2 → β Logic Processor → α Glass Pane | β |

## Made in the Certus Sequence Assembler

| Product | Input sequence | Output face |
| --- | --- | --- |
| Redstone Comparator | γ Redstone Dust → δ Nether Quartz → α Stone | β |
| Factory Energy Input Hatch L4 | α Factory Energy Input Hatch L2 → β Energy Cell → γ Annihilation Core → δ Engineering Processor | α |
| Factory Energy Input Hatch L6 | α Factory Energy Input Hatch L4 → β Energy Cell ×4 → γ Annihilation Core → δ Engineering Processor | α |
| Factory Energy Output Hatch L4 | α Factory Energy Output Hatch L2 → β Energy Cell → γ Formation Core → δ Engineering Processor | α |
| Factory Energy Output Hatch L6 | α Factory Energy Output Hatch L4 → β Energy Cell ×4 → γ Formation Core → δ Engineering Processor | α |
| 16k ME Factory Data Storage Cell | β 16k ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 64k ME Factory Data Storage Cell | β 64k ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 16k ME Factory Data Storage Component | α 4k ME Factory Data Storage Component ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×4 | α |
| 64k ME Factory Data Storage Component | α 16k ME Factory Data Storage Component ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×4 | α |
| Factory Router L6 | α Factory Router L3 → β Logic Processor ×2 → γ Fluix ME Smart Cable → δ Factory Program Data | α |
| Factory Router L9 | α Factory Router L6 → β Calculation Processor ×2 → γ Fluix ME Smart Cable → δ Factory Program Data | α |
| Factory Memory Card (16K) | α Factory Memory Card (4K) ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×2 | α |
| Factory Memory Card (64K) | α Factory Memory Card (16K) ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×2 | α |
| ME Router L6 | α ME Router L3 → β Logic Processor ×2 → γ Fluix ME Smart Cable → δ Factory Program Data | α |
| ME Router L9 | α ME Router L6 → β Calculation Processor ×2 → γ Fluix ME Smart Cable → δ Factory Program Data | α |
| ME Virtual Pool Connector | α ME Switch → β ME Interface → γ Factory Address Configurator → δ Factory Casing | α |
| ME Pool Controller | α Factory Pool Storage → β Factory Pool Parallel Unit → γ ME Router L3 → δ Engineering Processor | α |
| Factory Pool Parallel Unit | α Crafting Co-Processing Unit → β Factory Casing → γ Calculation Processor → δ Factory Program Data | α |
| Factory Pool Storage | α ME Storage Bus → β Factory Casing → γ Capacity Card → δ Quartz Fiber | α |
| Fluix Sequence Assembler | α Molecular Assembler → β Fluix Crystal ×4 → γ Factory Casing ×2 → δ Engineering Processor | α |
| ME Wireless Factory Access Terminal | α Wireless Terminal → β Factory Address Configurator → γ 1k ME Factory Data Storage Component → δ Wireless Receiver | α |

## Made in the Fluix Sequence Assembler

| Product | Input sequence | Output face |
| --- | --- | --- |
| Observer | α Redstone Dust → β Nether Quartz → Ω Redstone Dust → β Redstone Dust | α |
| Factory Energy Input Hatch L10 | α Factory Energy Input Hatch L8 → β Dense Energy Cell ×4 → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Input Hatch L8 | α Factory Energy Input Hatch L6 → β Dense Energy Cell → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Input Hatch MAX | α Factory Energy Input Hatch L10 → β Dense Energy Cell ×8 → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch L10 | α Factory Energy Output Hatch L8 → β Dense Energy Cell ×4 → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch L8 | α Factory Energy Output Hatch L6 → β Dense Energy Cell → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch MAX | α Factory Energy Output Hatch L10 → β Dense Energy Cell ×8 → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| 1M ME Factory Data Storage Cell | β 1M ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 256k ME Factory Data Storage Cell | β 256k ME Factory Data Storage Component → α ME Factory Data Cell Housing | α |
| 1M ME Factory Data Storage Component | α 256k ME Factory Data Storage Component ×3 → β Calculation Processor → γ Quartz Glass → δ Fluix Dust ×4 | α |
| 256k ME Factory Data Storage Component | α 64k ME Factory Data Storage Component ×3 → β Calculation Processor → γ Quartz Glass → δ Sky Dust ×4 | α |
| Factory Router MAX | α Factory Router L9 → β Engineering Processor ×4 → γ Fluix ME Smart Cable → δ Factory Program Data → ε Factory Pool Parallel Unit → Ω Fluix Pearl | α |
| Factory Memory Card (256K) | α Factory Memory Card (64K) ×3 → β Calculation Processor → γ Quartz Glass → δ Sky Dust ×2 | α |
| ME Router (max) | α ME Router L9 → β Engineering Processor ×4 → γ Fluix ME Smart Cable → δ Factory Program Data → ε Factory Pool Parallel Unit → Ω Fluix Pearl | α |
| ME Overload Pool Connector | α ME Virtual Pool Connector → β Factory Pool Parallel Unit ×2 → γ Factory Pool Storage → δ Fluix Pearl → ε Capacity Card ×2 → Ω Engineering Processor | α |

## Senior Technical Consultant · six-face debugging

Assign all six faces on a Fluix assembler and set parallelism to 1. Feed one item per step and wait until the machine is ready for the next.

| α | β | γ | δ | ε | Ω |
| --- | --- | --- | --- | --- | --- |
| Yellow Wool | String | Feather | Slimeball | Yellow Dye | Redstone Dust |

Run the six steps from left to right **21 times**. Bring 21 of each ingredient. At step **127**, feed a carrot through α for the beak. At step **128**, feed a note block through β. Wait five seconds, then extract the consultant from **Ω**. Place it on the ground and right-click to explain your problem.

## Computer Networks

Insert a book and quill through α on a Fluix Sequence Assembler. Feed one ink sac per face in the order **β → γ → δ → ε → Ω → α**. Repeat that circuit 21 times for 126 ink sacs. Insert a network switch through β and collect the bound book from Ω.

Right-click to read. Holding the book slows you by 20%. The Weight of Knowledge treasure enchantment shifts that penalty to your target for three seconds.

Link Storm slows enemies and forces archers into melee. Each enchantment level adds half a second to the storm and increases the target’s head size by 6%, up to 60%. The book comes with Link Storm X, so your victim spends five seconds with a head 60% larger than usual.

The first hit applies a level I storm. When it expires, it deals 2 points of magic damage. Land another hit before then, even with your bare hand, and the storm deals those 2 points immediately. It then rises to level II and the timer starts over. The next burst deals 4 points. Each level adds 2 points of damage, up to level 255.

The Broadcast Domain treasure enchantment spreads the hit to the three nearest enemies within 32 blocks of the target. Each takes 20% of the attack damage per enchantment level, up to level III, and catches Link Storm too.

Strike as you fall and the book hits as hard as a mace on the way down. An anvil lets you combine Density, Breach and Wind Burst with Sharpness, Smite and Bane of Arthropods. Mending is out of the question. Knowledge is priceless.

Finished reading? Place the book directly above a breeze rod in a crafting grid. It weighs enough to take the place of a heavy core and make a mace.

<ifn:WithMod id="ae2lt">

## Lightning Tech assemblers

Make the Overload Matrix parts and the Pigmee assembler in a Fluix assembler. The last recipe, Magma Cream, runs in the Pigmee assembler.

| Product | Input sequence | Output face |
| --- | --- | --- |
| Overload Assembly Block | α Factory Casing → β Overload Crystal Dust → γ Fluix Crystal | α |
| Overload Assembly Core | α Fluix Sequence Assembler → β Overload Circuit Board → γ Factory Pool Parallel Unit → δ Engineering Processor → ε Factory Casing → Ω Fluix Pearl | α |
| Pigmee Sequence Assembler | α Pigmee → β Fluix Sequence Assembler → γ Overload Circuit Board → δ Acceleration Card → ε Fluix Pearl | α |
| Overload Supply Unit | α ME Interface → β Factory Casing → γ Overload Crystal Dust → δ Formation Core | α |
| Magma Cream | α Slimeball → α Blaze Powder | α |

</ifn:WithMod>

<ifn:WithMod id="mekanism">

## Universal Assembly Unit

Make the unit in a Fluix assembler.

| Product | Input sequence | Output face |
| --- | --- | --- |
| Universal Assembly Unit | α Steel Casing → β Formation Core → γ Annihilation Core → δ Factory Casing → ε Engineering Processor | α |

</ifn:WithMod>
