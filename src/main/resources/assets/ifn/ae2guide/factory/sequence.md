---
navigation:
  title: Sequence Assemblers
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:sequence_basic
  - ifn:sequence_certus
  - ifn:sequence_fluix
  - ifn:strange_assembly
---

# Sequence Assemblers

Sequence assemblers are processing machines that make many of the materials and devices used in an integrated factory. If you plan to build more of the factory’s equipment, this chapter explains how to make an assembler and work with its faces.

## Making the assemblers

Make the first **Basic Sequence Assembler** at a crafting table. Put a piston between two iron ingots in the top row, a crafting table between two Certus Quartz Crystals in the middle row, and redstone dust in the bottom center.

<Recipe id="ifn:sequence_basic" />

Use the Basic assembler to make a **Certus Sequence Assembler**, then use the Certus machine to make a **Fluix Sequence Assembler**. Each recipe produces a new machine. Keep the earlier assembler for recipes that call for its tier.

<RecipesFor id="ifn:sequence_certus" />

<RecipesFor id="ifn:sequence_fluix" />

## Assigning faces

A recipe specifies the **face, item, quantity and order** of each step. Right-click a single-block assembler to assign logical faces to world directions. Clicking an unassigned direction takes a free label. Selecting a label already in use swaps the two assignments. To keep track of your setup, write down the label assigned to each direction before you start work.

| Tier | Required faces | Step / final assembly at base speed |
| --- | --- | --- |
| Basic | 2 | 1 s / 3 s |
| Certus | 4 | 1 s / 3 s |
| Fluix | 6 | 1 s / 5 s |

## Feeding and collecting

The [sequence recipe tables](production.md) group products by the machine that makes them. Assign the faces used by the recipe, supply power, then feed the first ingredient through its specified face. Wait for the step to finish before feeding the next. Acceleration Cards in the right upgrade slots shorten both the steps and final assembly.

To make a 1K Factory Memory Card, insert two Printed Silicon at α. They can arrive separately. Next insert a Logic Processor at β, then a glass pane at α. After final assembly, collect the card at β. An incorrect item, face or step drains the stored energy. Remove the Inexplicable Assembly Product from any face and restore power before starting another batch.

## Run one recipe in parallel

Standalone batch limits are **2** for Basic, **4** for Certus and **8** for Fluix. Each step and final assembly cost energy per copy. A batch takes as long as one copy.

<ifn:WithMod id="ae2lt">

The [Overload Matrix](overload_matrix.md) has 36 logical faces and draws lightning for each step and final assembly. A collapse module increases its base capacity from 16 to 320. The Pigmee assembler has one logical face and runs up to 64 copies.

</ifn:WithMod>

<ifn:WithMod id="mekanism">

Each unit of a [Universal Sequence Assembler](universal_assembler.md) adds one logical face and one copy to its batch limit, up to 32 copies.

</ifn:WithMod>

A [Sequence Assembly Workshop](workshops.md) adds up to four copies to these batch limits and can double the speed of each step. Standard assemblers cap at 64. The collapse multiplier applies after the workshop bonus. Lightning stations require their own workshop.

In automatic mode, the first input sets the number of complete recipes, up to the machine's limit. A partial first input starts one copy and can be topped up. Extra items beyond a complete multiple or the batch limit stay with the sender. For hoppers, unstackable first inputs or an exact batch size, click the parallelism button while idle. Shift-click cycles backward. You can supply a step in installments. A batch keeps its starting multiplier.

## Modpack authors · KubeJS recipes

With KubeJS installed, save the following example as `kubejs/server_scripts/sequence.js`. It replaces the built-in memory card recipe under the same ID. To add a second recipe, omit the removal and use a new ID.

<ifn:CodeBlock label="KubeJS">

```
ServerEvents.recipes(event => {
  event.remove({ id: 'ifn:sequence/memory_card' })
  event.recipes.ifn.sequence('basic', [
    { face: 'alpha', item: 'ae2:printed_silicon', count: 2 },
    { face: 'beta', item: 'ae2:logic_processor' },
    { face: 'alpha', item: 'minecraft:glass_pane' }
  ], { face: 'beta', item: 'ifn:memory_card_1k' }).id('ifn:sequence/memory_card')
})
```

</ifn:CodeBlock>

Steps run from top to bottom. The default count is one. Every input and output face must exist on the chosen machine. Run `/reload`. If you replaced the memory card recipe above, reopen [Factory Data Storage Cells and Working Memory](storage.md) and check the card’s input steps and extraction face.

To document a product added by a modpack, put `<RecipesFor id="modid:item" />` on its own line in a guide page and substitute the product’s registered ID. The guide lists the loaded crafting and sequence recipes for that item.
