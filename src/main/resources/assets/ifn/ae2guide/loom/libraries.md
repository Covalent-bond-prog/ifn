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

In `math.max`, `math` is the namespace and `max` is one of its functions. The shell can evaluate `print math.max(3, 8)` directly. A script names an extension library with `import` and gives it a local name with `as`. After `import "std/sequence" as sq`, for instance, `sq.faces(m)` asks assembler `m` how many logical faces it has.

Load your own library with `import "/data/tools.ls" as tools;` and call its top-level functions as `tools.functionName(...)`. A job initializes each file once. For requests between factories, import `"std/net" as net` and see the [cross-factory communication reference](network.md). In a standalone job, `std/sequence` takes ingredients from the main ME network and sends results back there. Order callbacks use the buffers for their own order.

The ordinary `io`, `supply`, and `craft` statements and order declarations using `pp.requires` also accept positive signed 64-bit quantities. Moving an item restarts the transfer timeout. The `craft` timeout covers planning and delivery together. On recovery or router removal, buffered items exceeding 36 stacks of one kind per buffer are packed in an extract-only ME Order Recovery Cell. Put it in an ME Drive to retrieve them.

## K0 standard libraries

Use `ls /os/lib/std` to list the eleven read-only LS standard libraries. Import a module by name, for example `import "std/ae2" as ae;`. In JS, use `mpm.call("std/time.tick")` to read the same service as text. JS supports `sleep(200)` and string filtering with `trim()`, `includes()` and `slice()`. A native LS file can also use `bindAll` with a `for … of` loop.

| Module | Calls |
| --- | --- |
| `std/ae2` | `count`, `has`, `orders`. Call `poll()` after `craft(id, n)` to submit the plan and follow delivery. The LS statement `craft "minecraft:glass" x 1 timeout 1200` handles both steps. |
| `std/device` | `bind` returns a single IP. `bindAll` returns one IP per line. Use `at`, `size`, `online`, `cap`, `count`, `free` and `capacity` to inspect a selection. |
| `std/lines` | `endOfLine` and `nextLine` scan UTF-8 text. `put`, `prefix` and `row` buffer output. `flush` sends the remaining bytes. |
| `std/fs` | `read`, `exists`, `list` and `isDir` inspect paths. `entries` lists one name per line with a trailing slash for directories. `size` counts UTF-8 bytes in a file. `mkdir`, `write`, `copy`, `move` and `remove` require root. |
| `std/time`, `std/env` | `tick` and `day` for world time, `get` for variables. |
| `std/process`, `std/net` | `argc`, `argv` and `cwd` read launch arguments and the starting directory. `stdin()` reads pipe text, `write(text)` writes it unchanged and `resolve(path)` resolves relative paths. Send local text with `send(pid, text)`. Use `listen(name)` and `send(host, name, text)` for named mailboxes. `receive()` pops one message and `sender()` identifies its author. |
| `std/solver` | Claim a [simulated workshop](../factory/workshops.md) ticket with `next()`. Read its row count and targets with `size(t)` and `target(t,i)`. Try `greedy(t)` or `coordinateDescent(t)`, then `commit(t,solution)`. Regular jobs require root and can check the result with `read(t,"detail")`. |
| `std/sequence`, `std/transfer` | Supply an assembler or collect its output. Transfer items, fluids, chemicals and FE with the functions below. |

Use absolute paths with `std/fs`. `read` preserves the BOM and original line endings. `write` writes the complete supplied text. Use `>>` in LoomShell to append. Invalid encoding raises `E_ENCODING`. `mkdir` creates missing parents. `copy(src,dst)` and `move(src,dst)` require a file and a complete, unused destination filename. `remove` deletes a file or an empty directory. Changes require root. The `/os` tree and `.exl` and `.lvm` files are protected. This program prints `2` each time it runs.

~~~ls
import "std/fs" as files;
files.mkdir("/home/reports/shift");
files.write("/home/reports/shift/status.txt", "OK");
print files.size("/home/reports/shift/status.txt");
~~~

SFM programs use real containers. Replace the two example IPs with addresses from `devices` and save the file as `/home/line.sfm`.

~~~text
EVERY 20 TICKS DO
    INPUT RETAIN 3 minecraft:copper_ingot FROM "192.168.0.7" BOTTOM SIDE SLOTS 0
    OUTPUT 1 TO "192.168.0.8" TOP SIDE
END
~~~

### Work with UTF-8 line offsets

Save this program as `/home/number.ls` and run `cat /os/lib/hello.ls | run /home/number.ls`. Each line starts with its number, beginning at 1, followed by a tab.

~~~ls
import "std/process" as proc;
import "std/lines" as lines;

let data = proc.stdin();
let pos = 0;
let n = 1;
while (pos < text.size(data)) {
    let end = lines.endOfLine(data, pos);
    lines.prefix(n, 9);
    lines.row(data, pos, end);
    pos = lines.nextLine(data, end);
    n += 1;
}
return lines.flush();
~~~

Both `pos` and `end` are zero-based UTF-8 byte offsets. `endOfLine(data,pos)` finds the next CR, LF or end of the text. `nextLine(data,end)` skips both bytes of a CRLF pair. The loop checks `pos < text.size(data)` so it can process a final line without a newline.

`prefix(n,9)` writes a decimal number and a tab. `row(data,pos,end)` copies bytes from `pos` up to but excluding `end` and adds LF. Use `put(b)` to write a single byte. All three share a 256-byte buffer allocated on first use. It flushes automatically at UTF-8 character boundaries. Call `flush()` before returning to send any remaining bytes. To copy the original text unchanged, use `proc.write(proc.stdin())`.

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

Add `import "std/sequence" as sq` below the pattern provider import. Find the assembler’s LAN address with `devices` and substitute it in `let m = bind("ip:192.168.0.7").one()`, then call the following functions in the callback.

| Expression | Purpose |
| --- | --- |
| `let n = sq.faces(m)` | Get the number of available logical faces. |
| `let f = sq.physical(m, "east")` | Convert world east into its assigned logical face number. |
| `sq.put(m, "alpha", "ae2:printed_silicon")` | Feed one item from the order to a logical face. An integer face number also works. |
| `sq.take(m, "beta", "ifn:memory_card_1k")` | Wait for the physical item at this face and collect it in the order output. |

Use `inspect` to query the fluid, FE and chemical capabilities that a device exposes. ME inventory uses native resource keys. The item operations above move stacks, including packages as intact items.

Both sequence calls accept an optional fourth argument from 1 to 9223372036854775807, defaulting to one. A put must fit the current assembly step. The assembler selects its automatic parallel multiplier from the full first-step request, even if the memory cards deliver it over several ticks. For example, `sq.put(m, "alpha", "ae2:printed_silicon", 4)` feeds four silicon and `sq.take(m, "beta", "ifn:memory_card_1k", 2)` collects two unstackable cards in succession. Each ME pattern order still requests one target. Leave intermediate products for later orders or use `recover` to reclaim surplus buffered items.

## Factory port transfers

Import `std/transfer` in a standalone job. For example, once an Electrolytic Separator and a Purifying Factory have local addresses, transfer oxygen from the separator's output to the factory's chemical input. Read both addresses from `devices` and replace the two IPs below. Read the actual output and input faces from the machines and replace `east` and `up`.

<ifn:CodeBlock label="LoomScript">

```js
import "std/transfer" as tx;
let separator = bind("ip:192.168.0.20").one();
let purifier = bind("ip:192.168.0.21").one();
let moved = tx.chemical(separator.output.side("east"), purifier.input.side("up"), "mekanism:oxygen", 1000);
```

</ifn:CodeBlock>

| Function | Unit |
| --- | --- |
| `tx.item(from, to, id, amount)` | Items |
| `tx.fluid(from, to, id, amount)` | mB |
| `tx.chemical(from, to, id, amount)` | mB, using the Applied Mekanistics storage adapter |
| `tx.energy(from, to, amount)` | FE. Both endpoints must be device faces. |

All four accept **1 to 9223372036854775807**. Pass the maximum to move as much as possible in this call. Standalone IO, sequence calls, pattern orders and transfer jobs in one factory share its memory-card bandwidth for items, fluids and chemicals each tick. Each 1K of installed memory provides one item or 1000 mB per tick. Four 256K cards give 1024 items or 1024000 mB per tick. Mixed transfers consume only the amount delivered. Idle calls and rejected quantities use no bandwidth.

Energy transfers negotiate the FE available at both faces, including the remaining throughput of any energy hatch. Draconic Evolution OP ports support native 64-bit amounts. A standard NeoForge FE port accepts the quantity its integer interface can represent in one call.

The return value is the actual amount moved. An empty source or full destination returns zero, so the script can move on. Use `me` for the main item, fluid or chemical inventory.

## MPM package management

[MPM](mpm.md) registers device tools and script libraries supplied by extensions. Available packages depend on the modpack.
