---
navigation:
  title: LoomScript Namespaces and Libraries
  icon: ifn:program_data
  parent: ifn:index.md
  position: 22
item_ids:
  - minecraft:potion
---

# LoomScript Namespaces and Libraries

Load your own library with `import "/data/tools.ls" as tools;` and call its top-level functions as `tools.functionName(...)`. A job initializes each file once. For requests between factories, import `"std/net" as net` and see the [two-factory walkthrough](network.md). In a standalone job, `std/sequence` takes ingredients from the main ME network and sends results back there. Order callbacks use the buffers for their own order.

## Factory port transfers

Import `std/transfer` in a standalone job. For example, once an Electrolytic Separator and a Purifying Factory have local addresses, transfer oxygen from the separator's output to the factory's chemical input. Side names follow world directions and must match each machine's configuration.

```js
import "std/transfer" as tx;
let separator = bind("ip:192.168.0.20").one();
let purifier = bind("ip:192.168.0.21").one();
let moved = tx.chemical(separator.output.side("east"), purifier.input.side("up"), "mekanism:oxygen", 1000);
```

| Function | Unit |
| --- | --- |
| `tx.item(from, to, id, amount)` | Items |
| `tx.fluid(from, to, id, amount)` | mB |
| `tx.chemical(from, to, id, amount)` | mB, using the Applied Mekanistics storage adapter |
| `tx.energy(from, to, amount)` | FE. Both endpoints must be device faces. |

All four accept **1 to 9223372036854775807**. Pass the maximum to move as much as possible in this call. All jobs in one factory share its memory-card bandwidth for items, fluids and chemicals each tick. One unit moves one item or 1000 mB. Four 256K cards give 1024 items or 1024000 mB per tick. Mixed transfers consume only the amount delivered. Idle calls and rejected quantities use no bandwidth.

Energy transfers negotiate the FE available at both faces, including the remaining throughput of any energy hatch. Draconic Evolution OP ports support native 64-bit amounts. A standard NeoForge FE port accepts the quantity its integer interface can represent in one call.

The return value is the actual amount moved. An empty source or full destination returns zero, so the script can move on. Use `me` for the main item, fluid or chemical inventory. Use a selector such as `bind("pos:-38,-58,157").one()` to find an addressed local machine by world coordinates.

## Queries in the shell

Enter one built-in call per `print`. For example, `print math.max(3, 8)` returns `8`. These calls run interactively. Order callbacks can print fields and text and import the libraries below.

| Function | Arguments and result |
| --- | --- |
| `math.min(a,b)`, `math.max(a,b)`, `math.abs(n)` | Compare signed integers or take the absolute value. |
| `item.classOf("ae2:silicon")`, `item.tags("ae2:silicon")` | Look up the item's implementation class or sorted tags. Tags help identify material groups. |
| `resource.kind("minecraft:water")` | Look up the registered resource type. An item takes priority if a fluid shares its ID. |
| `vm.alloc("buf", 32)`, `vm.address("buf")`, `vm.free("buf")` | Allocate 32 bytes in this VM session, read the byte address and free the allocation. The kernel and services reserve the first 640 bytes. |
| `time.tick()`, `time.day()`, `time.date()` | Return the world tick, in-game day or host's UTC date. |
| `log.tail(8)` | Read the last eight session log entries. The count may be 0–32. |

Each call costs 4 CU plus 1 CU per argument. Arithmetic and address lookups add 2 CU. Allocation, freeing, class lookup and date lookup add 8 CU. Tags and log lookup add 16 CU. For example, `math.max(3,8)` costs 8 CU. The result becomes available when the factory has supplied enough compute.

## Pattern provider library

Add `import "std/pattern_provider" as pp`. Declare a callback such as `fn make(o: pp.Order) -> Int`, then register its ingredients and target in `step publish`.

| Expression | Purpose |
| --- | --- |
| `pp.requires(make, "minecraft:sand", 1)` | Declare the external ingredient per invocation so the ME or Neo ECO planner can resolve it. |
| `pp.provide("minecraft:glass", false, make)` | Register one item with this ID as an orderable output. The boolean controls component matching. |
| `pp.provide(pp.held("minecraft:potion"), true, make)` | At publication, sample the matching main-hand item's components, such as potion type. Sampling leaves the item in hand. |
| `o.input`, `o.output` | Input and delivery buffers for this order. ME receives the product when it reaches the buffer and the callback returns success. |

Loose matching allows collection by item ID. ME still requires the requested stack key. For a component mismatch, check custom names, potion data and other components. Binding costs 4 CU, printing 2 CU and returning 1 CU. An ordinary machine query or transfer costs 8 CU plus the number of slots visited.

## Sequence assembly library

Add `import "std/sequence" as sq` below the pattern provider import. Bind a machine with `let m = bind("type:ifn:sequence_basic").one()`, then call the following functions in the callback.

| Expression | Purpose |
| --- | --- |
| `let n = sq.faces(m)` | Get the number of available logical faces. |
| `let f = sq.physical(m, "east")` | Convert world east into its assigned logical face number. |
| `sq.put(m, "alpha", "ae2:printed_silicon")` | Feed one item from the order to a logical face. An integer face number also works. |
| `sq.take(m, "beta", "ifn:memory_card_1k")` | Wait for the physical item at this face and collect it in the order output. |

Use `inspect` to query the fluid, FE and chemical capabilities that a device exposes. ME inventory uses native resource keys. The item operations above move stacks, including packages as intact items.

Both transfer calls in the sequence library accept an optional fourth integer (1–64), defaulting to one. For example, `sq.put(m, "alpha", "ae2:printed_silicon", 4)` feeds four silicon and `sq.take(m, "beta", "ifn:memory_card_1k", 2)` collects two unstackable cards in succession. Each ME pattern order still requests one target. Leave intermediate products for later orders or use `recover` to reclaim surplus buffered items.
