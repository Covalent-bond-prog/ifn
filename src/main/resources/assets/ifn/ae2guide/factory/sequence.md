---
navigation:
  title: Configure a Sequence Assembler
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:sequence_basic
  - ifn:sequence_certus
  - ifn:sequence_fluix
  - ifn:sequence_pigmee
  - ifn:strange_assembly
---

# Configure a Sequence Assembler

A recipe specifies the **face, item, quantity and order** of each step. Right-click a single-block assembler to assign logical faces to world directions. Clicking an unassigned direction takes a free label. Selecting a label already in use swaps the two assignments. Note where α and β point before loading ingredients.

| Tier | Required faces | Step / final assembly at base speed |
| --- | --- | --- |
| Basic | 2 | 1 s / 3 s |
| Certus | 4 | 1 s / 3 s |
| Fluix | 6 | 1 s / 5 s |
| Pigmee (Lightning Tech) | 1 | Instant / instant |

## Run one recipe in parallel

Maximum batch sizes are **2** for Basic, **4** for Certus, **8** for Fluix, **16** for Overload, **1 per unit** for Universal (up to **32**) and **64** for Pigmee. Each step and final assembly cost energy per copy. A batch takes as long as one copy.

For two 1K memory cards, insert four Printed Silicon through α. After the first step, insert two Logic Processors through β, then two glass panes through α. Extract twice from β. Memory cards stack to one, so the second card waits in the output.

In automatic mode, the first input sets the number of complete recipes, up to the machine's limit. A partial first input starts one copy and can be topped up. Extra items beyond a complete multiple or the batch limit stay with the sender. For hoppers, unstackable first inputs or an exact batch size, click the parallelism button while idle. Shift-click cycles backward. You can supply a step in installments. A batch keeps its starting multiplier.

See [Survival Progression](production.md) for recipes by tier.

Open the Sequence Assembly category in JEI and read the steps and extraction face. Supply power, assign the faces, then wait for each step to finish before feeding the next. Acceleration Cards in the right upgrade slots shorten both steps and final assembly.

For a **1K Factory Memory Card**, insert **two Printed Silicon at α → one Logic Processor at β → one glass pane at α → collect at β**. The silicon can arrive one piece at a time. A wrong face, item or step drains the machine and produces a Strange Assembly Product. Extract it from any face, restore power and start again.

The [Overload Matrix](overload_matrix.md) supplies 36 fixed logical faces. The [Universal assembler](universal_assembler.md) supplies one per unit. Both use the [sequence library](../loom/libraries.md).

## Modpack authors · KubeJS recipes

With KubeJS installed, save the following example as `kubejs/server_scripts/sequence.js`. It replaces the built-in memory card recipe under the same ID. To add a second recipe, omit the removal and use a new ID.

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

Steps run from top to bottom. The default count is one. Every input and output face must exist on the chosen machine. Run `/reload`, then check the result, steps and extraction face in JEI.
