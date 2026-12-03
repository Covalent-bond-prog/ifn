---
navigation:
  title: Survival Progression
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 9
item_ids:
  - ifn:rubber_duck
---

# Survival Progression

**Getting started.** Use an AE2 Inscriber to make Printed Silicon and Logic, Calculation and Engineering Processors. Craft the Basic Sequence Assembler with iron ingot, piston, iron ingot across the top, Certus Quartz Crystal, crafting table, Certus Quartz Crystal in the middle, and redstone dust in the bottom center. Power it, [assign α and β](sequence.md) and feed ingredients in order using hoppers. Higher tiers can assign faces five and six to the top and bottom. An upward-facing AE2 Export Bus can feed the bottom face. A powered standalone ME network can run the assembler before your first factory has LoomOS.

**Building the network.** The crafting table can make the root server, starter router, switch, DHCP server, network tool, goggles, floor, casing, all sixteen cable colors and low-tier disks. Basic assembly offers cheaper bulk recipes and produces controller parts, starter memory and a boot disk. Four casings cost four iron ingots, four Smooth Sky Stone blocks and one Quartz Glass at a table, or two ingots, three Sky Stone blocks and the glass in the assembler.

**Upgrading.** Make the Certus assembler in the Basic machine, then use it for pool equipment, the wireless terminal, mid-tier disks and hatches. The Certus machine also produces the Fluix assembler for the highest storage, memory, router and power tiers. Keep all three assemblers. Recipes require a specific tier. The main progression uses only Minecraft, AE2 and IFN.

## Reading the tables

Follow each row from left to right. The final column gives the extraction face. Multiply every input and the output count by the batch size. The white cable recipe represents all sixteen colors, each using matching AE2 Covered Cable. Check JEI for modpack changes.

## Basic

| Product | Input sequence | Output face |
| --- | --- | --- |
| Lightning Rod | α Copper Ingot → β Redstone Dust | α |
| Inexplicable Assembly Product | β Iron Nugget → α Flint | β |
| Factory Energy Input Hatch L2 | α Energy Acceptor → β Factory Casing → α Annihilation Core | α |
| Factory Energy Output Hatch L2 | β Energy Acceptor → α Factory Casing → β Formation Core | α |
| White Factory Cable ×4 | β White ME Covered Cable ×2 → α Iron Ingot | α |
| Factory Casing ×4 | α Sky Stone Block ×3 → β Iron Ingot ×2 → α Quartz Glass | α |
| Factory Controller Panel | β Illuminated Panel → α Factory Casing → β Engineering Processor → α Factory Program Data | α |
| Factory DHCP Unit | α ME DHCP Server → β Factory Casing → α Quartz Fiber | α |
| Factory Data Disk (1K) | β Factory Data Disk Component (1K) → α Factory Data Disk Housing | α |
| Factory Data Disk (4K) | β Factory Data Disk Component (4K) → α Factory Data Disk Housing | α |
| Factory Data Disk Component (1K) | β Engineering Processor → α Certus Quartz Crystal ×2 → β Redstone Dust ×2 | α |
| Factory Data Disk Component (4K) | α Factory Data Disk Component (1K) ×3 → β Calculation Processor → α Redstone Dust ×2 | α |
| Factory Data Disk Housing | β Quartz Glass → α Iron Ingot ×2 → β Fluix Crystal → α Redstone Dust | α |
| Factory Drive | α ME Drive → β Factory Casing → α Quartz Fiber | α |
| Factory Floor ×8 | α Smooth Stone ×3 → β Quartz Fiber → α Iron Ingot | α |
| Factory Router L3 | α ME Router L3 → β Formation Core → α Factory Casing | α |
| Factory Address Configurator | β Printed Silicon → α Logic Processor → β Copper Ingot | α |
| Factory Memory Block | α 1k ME Storage Component → β Factory Casing → α Printed Silicon ×2 | α |
| Factory Memory Card (4K) | α Factory Memory Card (1K) ×3 → β Calculation Processor → α Redstone Dust ×2 | α |
| Factory Memory Slot | α Factory Memory Block → β Quartz Fiber → α Factory Casing | α |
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

## Certus

| Product | Input sequence | Output face |
| --- | --- | --- |
| Redstone Comparator | γ Redstone Dust → δ Nether Quartz → α Stone | β |
| Factory Energy Input Hatch L4 | α Factory Energy Input Hatch L2 → β Energy Cell → γ Annihilation Core → δ Engineering Processor | α |
| Factory Energy Input Hatch L6 | α Factory Energy Input Hatch L4 → β Energy Cell ×4 → γ Annihilation Core → δ Engineering Processor | α |
| Factory Energy Output Hatch L4 | α Factory Energy Output Hatch L2 → β Energy Cell → γ Formation Core → δ Engineering Processor | α |
| Factory Energy Output Hatch L6 | α Factory Energy Output Hatch L4 → β Energy Cell ×4 → γ Formation Core → δ Engineering Processor | α |
| Factory Data Disk (16K) | β Factory Data Disk Component (16K) → α Factory Data Disk Housing | α |
| Factory Data Disk (64K) | β Factory Data Disk Component (64K) → α Factory Data Disk Housing | α |
| Factory Data Disk Component (16K) | α Factory Data Disk Component (4K) ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×4 | α |
| Factory Data Disk Component (64K) | α Factory Data Disk Component (16K) ×3 → β Calculation Processor → γ Quartz Glass → δ Glowstone Dust ×4 | α |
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
| ME Wireless Factory Access Terminal | α Wireless Terminal → β Factory Address Configurator → γ Factory Data Disk Component (1K) → δ Wireless Receiver | α |

## Fluix

| Product | Input sequence | Output face |
| --- | --- | --- |
| Observer | α Redstone Dust → β Nether Quartz → Ω Redstone Dust → β Redstone Dust | α |
| Factory Energy Input Hatch L10 | α Factory Energy Input Hatch L8 → β Dense Energy Cell ×4 → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Input Hatch L8 | α Factory Energy Input Hatch L6 → β Dense Energy Cell → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Input Hatch MAX | α Factory Energy Input Hatch L10 → β Dense Energy Cell ×8 → γ Annihilation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch L10 | α Factory Energy Output Hatch L8 → β Dense Energy Cell ×4 → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch L8 | α Factory Energy Output Hatch L6 → β Dense Energy Cell → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Energy Output Hatch MAX | α Factory Energy Output Hatch L10 → β Dense Energy Cell ×8 → γ Formation Core → δ Engineering Processor → ε Fluix Crystal ×4 → Ω Factory Casing | α |
| Factory Data Disk (1M) | β Factory Data Disk Component (1M) → α Factory Data Disk Housing | α |
| Factory Data Disk (256K) | β Factory Data Disk Component (256K) → α Factory Data Disk Housing | α |
| Factory Data Disk Component (1M) | α Factory Data Disk Component (256K) ×3 → β Calculation Processor → γ Quartz Glass → δ Fluix Dust ×4 | α |
| Factory Data Disk Component (256K) | α Factory Data Disk Component (64K) ×3 → β Calculation Processor → γ Quartz Glass → δ Sky Dust ×4 | α |
| Factory Router MAX | α Factory Router L9 → β Engineering Processor ×4 → γ Fluix ME Smart Cable → δ Factory Program Data → ε Factory Pool Parallel Unit → Ω Fluix Pearl | α |
| Factory Memory Card (256K) | α Factory Memory Card (64K) ×3 → β Calculation Processor → γ Quartz Glass → δ Sky Dust ×2 | α |
| ME Router (max) | α ME Router L9 → β Engineering Processor ×4 → γ Fluix ME Smart Cable → δ Factory Program Data → ε Factory Pool Parallel Unit → Ω Fluix Pearl | α |
| ME Overload Pool Connector | α ME Virtual Pool Connector → β Factory Pool Parallel Unit ×2 → γ Factory Pool Storage → δ Fluix Pearl → ε Capacity Card ×2 → Ω Engineering Processor | α |

## Senior Technical Consultant · six-face debugging

Assign all six faces on a Fluix assembler and set parallelism to 1. Feed one item per step and wait until the machine is ready for the next.

| α | β | γ | δ | ε | Ω |
| --- | --- | --- | --- | --- | --- |
| Yellow Wool | String | Feather | Slimeball | Yellow Dye | Redstone Dust |

Run the six steps from left to right **21 times**. Bring 21 of each ingredient. At step **127**, feed a carrot through α for the beak. At step **128**, feed a note block through β. Wait five seconds, then extract the consultant from **Ω**. Place it on the ground and right-click to explain your problem. A Strange Assembly Product is also worth a second opinion.

## Optional integrations

The Fluix assembler makes the integration machines. The Overload Matrix and Pigmee assembler require Lightning Tech. Universal Assembly Units require Mekanism. Modpacks supply processing recipes for Overload and Universal machines. The Magma Cream example runs in the Pigmee assembler.

| Product | Input sequence | Output face |
| --- | --- | --- |
| Overload Assembly Block | α Factory Casing → β Overload Crystal Dust → γ Fluix Crystal | α |
| Overload Assembly Core | α Fluix Sequence Assembler → β Overload Circuit Board → γ Factory Pool Parallel Unit → δ Engineering Processor → ε Factory Casing → Ω Fluix Pearl | α |
| Pigmee Sequence Assembler | α Pigmee → β Fluix Sequence Assembler → γ Overload Circuit Board → δ Acceleration Card → ε Fluix Pearl | α |
| Overload Supply Unit | α ME Interface → β Factory Casing → γ Overload Crystal Dust → δ Formation Core | α |
| Universal Assembly Unit | α Steel Casing → β Formation Core → γ Annihilation Core → δ Factory Casing → ε Engineering Processor | α |
| Magma Cream | α Slimeball → α Blaze Powder | α |
