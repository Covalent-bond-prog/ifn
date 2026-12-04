---
navigation:
  title: LoomScript (LS)
  icon: ifn:program_data
  parent: ifn:index.md
  position: 20
item_ids:
  - ifn:program_data
  - minecraft:copper_ingot
  - minecraft:redstone
  - minecraft:lightning_rod
  - minecraft:sand
  - minecraft:glass
---

# LoomScript (LS)

Run `run /os/lib/hello.ls` in LoomShell, then `ps JOB_ID`. The example uses a class, a method and virtual memory to calculate 12. Standalone jobs keep running after the terminal closes. Both `.ls` and `.loom` filenames work.

| Syntax | Example |
| --- | --- |
| Variables and constants | `let n = 0; const max = 8;` |
| Conditions and loops | `if (n < max) { n++; }`, `while (n < max) { n++; }`, `for (let i = 0; i < 8; i++) { print i; }`, `for (const v of [2,3]) { print v; }`. Loops support `break` and `continue`. |
| Functions, classes and methods | `function twice(n) { return n * 2; }`, `class Meter { constructor(n) { this.n = n; } read() { return this.n; } }`, `new Meter(4).read()` |
| Objects and errors | `const body = {amount: 4};`, `try { … } catch (err) { print err; } finally { … }` |
| Virtual addresses | `const p = vm.alloc(8); vm.writeU8(p + 2, 42); print vm.readU8(p + 2); vm.free(p);`. Bytes range from 0 to 255. Each job has its own address space. |
| Select devices | `bind("ip:192.168.0.7").one()`, `bindAll("type:minecraft:barrel")`. A device exposes its IP, name, type and online status. |
| Items and ports | `me.count("minecraft:glass")`, `m.output.side("down").slot(0).count("minecraft:glass")`. Ports also report capacity and free space. |
| Move items | `supply m.input with "minecraft:sand" x 4 timeout 200;`, `io m.output to me with "minecraft:glass" x 4 timeout 200;`. For a machine-to-machine transfer, give the receiving machine's input port as the destination. |
| Wait and craft | `wait(m.output.count("minecraft:glass") >= 4, 400);`, `craft "minecraft:glass" x 4 timeout 600;`. Timeouts use game ticks. Crafting already submitted to ME may continue. |

Register ME order callbacks with the pattern provider library, or use the network library to handle another factory's requests. See the [two-factory walkthrough](network.md).

## Complete a factory script in nano

Open `nano /data/test.ls` in LoomShell. Type `i` to see candidates such as `import`, `if` and `io` above the selected entry's description. Use the arrow keys to select, Tab to insert, or Alt and a row number to pick directly. Ctrl + Space opens suggestions on demand. Type a dot after `math`, a library alias or an object to inspect its members.

Start typing `let m = bind("ip:` and select a device address. Drag its model to rotate, or scroll to zoom. Finish the declaration as `let m = bind("ip:actual-address").one();`, then type `m.input.side("north").slot(` on the next line. Directions are world faces. Click an accessible slot in the preview to insert its zero-based index on this face. Some faces expose no item slots. Machines without a native panel adapter show a grid of port slots. The preview only edits the script.

## Read a complete script

The boot disk includes this file at `/os/lib/sequence.loom`. Connect a Basic Sequence Assembler and assign α and β. Put one copper ingot and one redstone dust in the main network and provide memory and compute for the factory.

```
import "std/pattern_provider" as pp
import "std/sequence" as sq

fn rod(order: pp.Order) -> Int {
    let m = bind("type:ifn:sequence_basic").one()
    sq.put(m, "alpha", "minecraft:copper_ingot")
    sq.put(m, "beta", "minecraft:redstone")
    sq.take(m, "alpha", "minecraft:lightning_rod")
    return 1
}

step publish {
    pp.requires(rod, "minecraft:copper_ingot", 1)
    pp.requires(rod, "minecraft:redstone", 1)
    pp.provide("minecraft:lightning_rod", false, rod)
}
```

`import` loads a library and `as` names it. `fn` declares a function. Its `order` parameter is the current order and `-> Int` declares an integer result. `let` binds a local name. `.one()` requires exactly one matching device. With two identical machines, use `bind("ip:192.168.0.7").one()` with the intended IP.

`sq.put` takes one ingredient from the order buffer and feeds a logical face. `sq.take` waits for and collects the result. `return 1` marks the callback successful. ME completes delivery when it receives the matching item. In `step publish`, the two `requires` entries tell the planner what to supply and `provide` makes the lightning rod orderable.

## I/O on ordinary machines

| Expression | Effect in an order |
| --- | --- |
| `io order.input to m.input.side("up") with "minecraft:sand" x 1 timeout 100` | Send one sand from this order to the machine's top face. |
| `wait(m.output.count("minecraft:glass") >= 1, 400)` | Wait for glass in the output, accessed from below by default. |
| `io m.output to order.output with "minecraft:glass" x 1 timeout 100` | Transfer glass to this order's delivery buffer. |
| `print order.id`, `print order.target`, `print "Loaded"` | Record a field or message in the execution log. |
| `return 1` | Finish the sequence and attempt delivery. |

Published callbacks run binding, input, waiting, collection, logging and return steps in order. For complex products, give each stage its own target and ingredient declarations so ME can plan the chain. Continue with [LoomOS](os.md) or the [memory card walkthrough](card.md).
