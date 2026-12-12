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

LoomScript is a high-level scripting language for the integrated factory. A short process can run from top to bottom. Repeated work can be written as a function. For an object-oriented program, a class keeps a workstation’s data together with the methods that operate on it.

At the local LoomShell, open `nano /os/lib/hello.ls` to read the supplied program. It only performs calculations, so it can run before any production machines are connected. Leave the editor with Ctrl+X, enter `run /os/lib/hello.ls`, then use `ps <job-number>` to read the output.

## Variables, constants and expressions

Use `let` to give a value a name. After `let count = 2;`, the statement `count += 3;` adds three and stores the result back in the variable. A name declared with `const` can only be bound once. It works well for a target quantity or device handle. Quotes mark a string: `"count"` is a word, while `count` reads the variable.

Use `=` for assignment and `==` to test equality. Compare quantities with `>`, `<` or `>=`. Use `print count;` to write a value to the job output for inspection with `ps`.

## Conditional branches

An `if` evaluates the condition in parentheses and executes the following block when it holds. An optional `else` handles the other case. This function calculates the shortfall when stock is low and returns zero once the target is met.

<ifn:CodeBlock label="LoomScript">

```ls
function missing(stock, target) {
    if (stock < target) {
        return target - stock;
    } else {
        return 0;
    }
}
print missing(3, 8);
```

</ifn:CodeBlock>

## Functions, parameters and results

`function missing(stock, target)` declares a function with two parameters. Calling `missing(3, 8)` binds them to 3 and 8 for this call. A `return` ends the call and passes a value back to the caller. Here the function returns 5 and the outer `print` writes it to the output. A function can also call other functions.

## Arrays, loops and object fields

An array stores values in order. In `const values = [5, 7, -1];`, the first value is `values[0]`. Use `for (const n of values)` to visit each value directly. In the supplied example, `sum` visits each element and adds the positive ones.

Use a counting loop when you need the index. Its three clauses give the starting value, the condition to continue and the update after each iteration.

<ifn:CodeBlock label="LoomScript">

```ls
const values = [5, 7, -1];
let total = 0;
for (let i = 0; i < 3; i++) {
    if (values[i] < 0) { continue; }
    total += values[i];
}
print total;
```

</ifn:CodeBlock>

`continue` skips the rest of this iteration, giving 12 here. Use `break` to leave the loop. With `while (n > 0) { n--; }`, the condition is checked before each iteration. Use the timed `wait` described below when waiting for a machine.

An object holds named fields. The expression `const request = {amount: 4};` creates an object whose `amount` field can then be read as `request.amount`.

## Classes, instances and methods

A `class` describes the data and operations of its instances. Creating an instance with `new` calls its `constructor`. Inside a method, `this` refers to the instance receiving the call, so each counter can keep its own reading.

<ifn:CodeBlock label="LoomScript">

```ls
class Counter {
    constructor(start) { this.value = start; }
    add(n) { this.value += n; }
    read() { return this.value; }
}
const counter = new Counter(5);
counter.add(7);
print counter.read();
```

</ifn:CodeBlock>

Both `add` and `read` are methods. One changes the stored value and the other returns the current reading. This program prints 12.

## Virtual memory and errors

`vm.alloc(4)` allocates four bytes and returns the starting address. If that address is `p`, the second byte is at `p + 1`. Use `writeU8` to store an integer from 0 to 255 and `readU8` to read one byte. The address belongs to this job. Release the allocation by its starting address.

<ifn:CodeBlock label="LoomScript">

```ls
const p = vm.alloc(4);
try {
    vm.writeU8(p + 1, 12);
    print vm.readU8(p + 1);
} catch (err) {
    print err;
} finally {
    vm.free(p);
}
```

</ifn:CodeBlock>

The `try` block performs the operation. An access outside the allocation raises an error that `catch` receives as `err`. The `finally` block runs on success or failure, allowing the program to release its memory.

## Selecting a device and port by IP

Run `devices` in the local shell to find the machine’s LAN address. If it reports `192.168.0.7`, use `const m = bind("ip:192.168.0.7").one();`. Substitute the address you found. This still selects the intended machine in a workshop full of identical machines. The call to `.one()` requires exactly one match. Check it with `print m.name();` and `print m.ip();`.

Use `m.input` or `m.output` to select a port, `.side("down")` for the bottom face and `.slot(0)` for the first exposed slot on that face. In the shell, `inspect <LAN-IP> down` reports what the face exposes. In a script, `m.output.side("down").count("minecraft:glass")` counts glass at that port, while `me.count("minecraft:glass")` counts glass on the main network.

## Supplying, waiting and collecting

`supply` feeds a machine from main-network inventory. With `io` you specify both endpoints. This script selects a fueled furnace by IP. Replace the sample address with its LAN address before running the script. It supplies sand at the top, waits until glass is available below and returns it to the main network.

<ifn:CodeBlock label="LoomScript">

```ls
const furnace = bind("ip:192.168.0.7").one();
const outlet = furnace.output.side("down");
supply furnace.input.side("up") with "minecraft:sand" x 1 timeout 200;
wait(outlet.count("minecraft:glass") >= 1, 400);
io outlet to me with "minecraft:glass" x 1 timeout 200;
```

</ifn:CodeBlock>

The item ID follows `with` and the quantity follows `x`. The call `wait(condition, ticks)` checks the condition until it holds or times out. To request an ME craft, use a statement such as `craft "minecraft:glass" x 4 timeout 600;`. The network needs a pattern for the product. If waiting times out, check the crafting monitor for work already submitted.

## Complete a factory script in nano

Open `nano /data/test.ls` in LoomShell. Type `i` to see candidates such as `import`, `if` and `io` above the selected entry's description. Use the arrow keys to select, Tab to insert, or Alt and a row number to pick directly. Ctrl + Space opens suggestions on demand. Type a dot after `math`, a library alias or an object to inspect its members.

Start typing `let m = bind("ip:` and select a device address. Drag its model to rotate, or scroll to zoom. Finish the declaration as `let m = bind("ip:actual-address").one();`, then type `m.input.side("north").slot(` on the next line. Directions are world faces. Click an accessible slot in the preview to insert its zero-based index on this face. Some faces expose no item slots. Machines without a native panel adapter show a grid of port slots. The preview only edits the script.

## Machine I/O in an order callback

Here `order` is supplied by ME when it dispatches the callback and `m` is the machine bound by the callback. A standalone program has no order buffer. It can access main-network inventory through `me`.

| Expression | Effect in an order |
| --- | --- |
| `io order.input to m.input.side("up") with "minecraft:sand" x 1 timeout 100` | Send one sand from this order to the machine's top face. |
| `wait(m.output.count("minecraft:glass") >= 1, 400)` | Wait for glass in the output, accessed from below by default. |
| `io m.output to order.output with "minecraft:glass" x 1 timeout 100` | Transfer glass to this order's delivery buffer. |
| `print order.id`, `print order.target`, `print "Loaded"` | Record a field or message in the execution log. |
| `return 1` | Finish the sequence and attempt delivery. |

Published callbacks run binding, input, waiting, collection, logging and return steps in order. For complex products, give each stage its own target and ingredient declarations so ME can plan the chain. See [publishing a factory recipe](card.md) for publication, planning and delivery.

## Factory Program Data recipes

<RecipesFor id="ifn:program_data" />
