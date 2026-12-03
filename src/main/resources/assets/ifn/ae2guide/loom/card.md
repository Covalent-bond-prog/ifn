---
navigation:
  title: Walkthrough · Order a Memory Card from ME
  icon: ifn:memory_card_1k
  parent: ifn:index.md
  position: 23
item_ids:
  - minecraft:glass_pane
---

# Walkthrough · Order a Memory Card from ME

Connect a **Basic Sequence Assembler** to the factory and assign α and β to two world directions. Check `devices`, then put two Printed Silicon, one Logic Processor and one glass pane in main-network storage. With patterns for those ingredients, ME can plan them recursively.

Open `nano /data/memory.loom` and enter this file. It covers final assembly. In the demonstration workshop, `/data/card.loom` already includes the upstream steps.

```
import "std/pattern_provider" as pp
import "std/sequence" as sq

fn memoryCard(o: pp.Order) -> Int {
    let m = bind("type:ifn:sequence_basic").one()
    sq.put(m, "alpha", "ae2:printed_silicon")
    sq.put(m, "alpha", "ae2:printed_silicon")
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

1. Press Ctrl+S to save and Ctrl+X to leave. Run `run /data/memory.loom publish`. In the demonstration workshop, check the existing export with `orders`.
2. Run `plan ifn:memory_card_1k 1` to check missing ingredients and the computing backend. Request one 1K Factory Memory Card at the ME terminal and confirm.
3. Monitor `orders`. The assembler takes the silicon, processor and pane, then returns a card through β. Check that the ME inventory gained one finished card.
4. If the plan lacks ingredients, add the upstream patterns or stock. If binding fails, look for another machine of the same type or name. After a Strange Assembly Product, remove it, restore power and check the face assignments.
