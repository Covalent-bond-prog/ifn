---
navigation:
  title: Publishing a Factory Recipe to ME
  icon: ifn:memory_card_1k
  parent: ifn:index.md
  position: 23
item_ids:
  - minecraft:glass_pane
---

# Publishing a Factory Recipe to ME

When you request an item at an ME terminal, the crafting planner needs a provider and an ingredient list. A factory registers both through the pattern provider library. The callback runs when ME dispatches an order. To publish a different product, change its ingredient declarations, processing steps and delivered item together.

## Following an order

1. In `step publish`, use `pp.requires` once per ingredient for the same callback. Use `pp.provide` to declare the product ID, component matching mode and callback. ME can draw inputs from storage or use other patterns to craft them.
2. On dispatch, ingredients go into this order’s input buffer. Use `io` for ordinary machine ports or `sq.put` for a sequence assembler’s logical faces. Check the binding with `devices`. Select by local IP if more than one machine matches the type.
3. Collect the product into this order’s output buffer. For sequence assembly, `sq.take` waits for the product on the specified face. Returning 1 reports a successful callback. ME needs the matching physical item to complete delivery.

## Reading the memory card declaration

The [Basic assembler](../factory/sequence.md) uses two Printed Silicon for one 1K memory card, so both the declaration and the first delivery specify two. The last ingredient enters at α and the product leaves at β. Before publishing, run `devices` and replace `192.168.0.7` below with the LAN address of the Basic assembler that should receive the order.

<ifn:CodeBlock label="LoomScript">

```
import "std/pattern_provider" as pp
import "std/sequence" as sq

fn memoryCard(o: pp.Order) -> Int {
    let m = bind("ip:192.168.0.7").one()
    sq.put(m, "alpha", "ae2:printed_silicon", 2)
    sq.put(m, "beta", "ae2:logic_processor")
    sq.put(m, "alpha", "minecraft:glass_pane")
    sq.take(m, "beta", "ifn:memory_card_1k")
    return 1
}

step publish {
    pp.requires(memoryCard, "ae2:printed_silicon", 2)
    pp.requires(memoryCard, "ae2:logic_processor", 1)
    pp.requires(memoryCard, "minecraft:glass_pane", 1)
    pp.provide("ifn:memory_card_1k", false, memoryCard)
}
```

</ifn:CodeBlock>

## Publishing and revising

Save the file on the data disk with nano, for example as `/data/memory.loom`, then run `run /data/memory.loom publish`. Preview missing ingredients with `plan ifn:memory_card_1k 1` before confirming a craft at the ME terminal. Use `orders` to inspect dispatch and buffered items. If the machine produced a failed assembly, remove it and check its face assignments and input sequence.

Publish again after editing the file. Use `unpublish /data/memory.loom` to withdraw it from new orders. Materials already in a machine and materials still held in the order buffer require separate checks. See [LoomOS](os.md) for recovery commands.
