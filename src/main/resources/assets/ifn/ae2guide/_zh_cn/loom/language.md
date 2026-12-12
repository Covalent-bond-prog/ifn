---
navigation:
  title: LoomScript（LS）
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

# LoomScript（LS）

LoomScript（简称 LS）是一门为集成工厂设计的高级脚本语言。简单的工序可以从第一行顺着写到最后一行；要在几处使用同一道工序，可以把它写成函数。也可以按面向对象的方式，把一台工位要保存的数据和使用这些数据的方法放进同一个类。

在工厂的 LoomShell 输入 `nano /os/lib/hello.ls` 可以打开系统自带的程序。它只做运算，可以在接入生产设备之前运行。按 Ctrl+X 退出编辑器，输入 `run /os/lib/hello.ls`，再用 `ps <作业号>` 查看输出。下面从这份程序用到的语法说起。

## 变量、常量和表达式

用 `let` 给值起一个名字。写下 `let count = 2;` 之后，`count += 3;` 会把原来的值加三并存回去。用 `const` 声明的名字只能绑定一次，适合保存目标数量或设备对象。字符串写在引号里，因此 `"count"` 表示这几个字母，`count` 才会读出变量的值。

`=` 用来赋值，`==` 用来比较两个值是否相等。`>`、`<` 和 `>=` 可以比较数量。`print count;` 把当前值写进作业输出，之后可以在 Shell 用 `ps` 查到。

## 条件分支

`if` 先计算圆括号中的条件，成立时才执行后面花括号里的语句。`else` 指定条件不成立时走哪一支。下面的函数在库存不足时算出差额；数量已经够用时，返回零。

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

## 函数、参数和返回值

`function missing(stock, target)` 声明一个函数，括号里的两个名字是形参。调用 `missing(3, 8)` 时，函数里的 `stock` 取值 3，`target` 取值 8。`return` 把结果交还给调用者，并结束这一次调用。上面的程序先得到 5，再由外面的 `print` 将它写入作业输出。函数本身也可以调用其他函数。

## 数组、循环和对象字段

数组用方括号保存一列有顺序的值。`const values = [5, 7, -1];` 中，`values[0]` 是 5。要依次处理每个值，用 `for (const n of values)`，每次循环里 `n` 代表当前元素。系统示例的 `sum` 就用这种写法把所有正数加起来。

要知道自己正在处理第几个元素，可以用计数循环。下面的三个部分分别决定从哪里开始、什么时候继续、每轮结束后怎样更新下标：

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

`continue` 跳过本轮剩余语句，所以上面的结果是 12；`break` 会直接退出当前循环。只关心某个条件是否仍成立时可以写 `while (n > 0) { n--; }`，每轮都会重新检查条件。等待机器加工时用下文的 `wait`，可以给等待设定时限。

对象适合存放有名字的数据。例如 `const request = {amount: 4};` 创建了一个带有 `amount` 字段的对象，随后用 `request.amount` 就能读到 4。

## 类、实例和方法

`class` 描述一类对象保存哪些数据、允许哪些操作。`new` 创建实例时会调用 `constructor`。`this` 指当前实例，因此两台计数器可以共用同一种写法，各自保存自己的读数。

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

`add` 和 `read` 都是方法。前者把参数加到实例的字段上，后者读出这次修改后的值。这个程序输出 12。

## 虚拟内存与错误处理

`vm.alloc(4)` 申请四个字节并返回首地址。首地址若是 `p`，则 `p + 1` 是第二个字节。`writeU8` 写入 0 到 255 之间的整数，`readU8` 读回一个字节。地址属于申请它的作业，用完这块内存后要释放首地址。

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

`try` 包住要执行的操作。如果读取超出了已分配的范围，`catch` 会接到错误，`err` 保存错误信息。`finally` 在正常结束或出错时都会执行，适合归还这块内存。

## 用 IP 选定设备和端口

先在本厂 Shell 输入 `devices`，找到目标机器的厂内 IP。假如显示的是 `192.168.0.7`，脚本里可以写 `const m = bind("ip:192.168.0.7").one();`。填入自己查到的 IP 后，即使同一车间里有好几台同种机器，`m` 也只指向这个地址。`.one()` 要求恰好匹配一个设备。可以用 `print m.name();` 与 `print m.ip();` 核对绑定结果。

`m.input` 和 `m.output` 选择输入或输出端口。`.side("down")` 指定机器的下表面，`.slot(0)` 指定这一面开放的第一个槽位。在 Shell 用 `inspect <厂内IP> down` 可以检查这一面开放了什么。脚本可用 `m.output.side("down").count("minecraft:glass")` 查其中有多少玻璃，或用 `me.count("minecraft:glass")` 查主网库存。

## 送料、等待与回收

`supply` 从主网给设备送料，`io` 允许指定来源和目的地。下面按 IP 选中一台已备好燃料的熔炉。运行之前，先把示例地址换成它的厂内地址。脚本把沙子送到上面，等到下面能取出玻璃，再把玻璃收回主网。

<ifn:CodeBlock label="LoomScript">

```ls
const furnace = bind("ip:192.168.0.7").one();
const outlet = furnace.output.side("down");
supply furnace.input.side("up") with "minecraft:sand" x 1 timeout 200;
wait(outlet.count("minecraft:glass") >= 1, 400);
io outlet to me with "minecraft:glass" x 1 timeout 200;
```

</ifn:CodeBlock>

`with` 后填物品注册名，`x` 后填数量。`wait(条件, 刻数)` 反复检查条件，到时仍不满足就报告超时。要委托 ME 自动合成，可以写 `craft "minecraft:glass" x 4 timeout 600;`；主网需要有制作这个物品的样板，等待超时后也可以到 ME 合成监控里查已提交的任务。

## 在 nano 中补全工厂脚本

在 LoomShell 输入 `nano /data/test.ls`。键入 `i` 后，右上列出 `import`、`if`、`io` 等候选，右下解释选中的那一项。按 ↑ 或 ↓ 换选，Tab 接受，Alt + 数字直接插入对应行。Ctrl + 空格可以主动展开候选。在 `math.`、库别名或对象后输入点号时，可以查看成员及其用途。

输入 `let m = bind("ip:`，选中设备地址后可拖动预览模型旋转、滚轮缩放。补齐为 `let m = bind("ip:实际地址").one();` 后，在下一行输入 `m.input.side("north").slot(`。方向使用世界坐标。下方会切换为槽位预览；点击亮起的槽格，即可填入这一面实际使用的编号（从 0 开始）。有些方向没有物品槽，未适配原生面板的设备会显示端口槽位网格。预览只用于编写脚本。

## 订单回调里的机器 IO

下面的 `order` 是 ME 派单时传给回调的参数，`m` 是回调绑定的厂内设备。独立运行的程序没有这个订单缓冲；它可以用 `me` 访问主网库存。

| 表达式 | 在订单中的作用 |
| --- | --- |
| `io order.input to m.input.side("up") with "minecraft:sand" x 1 timeout 100` | 从这笔订单向机器上面送入一份沙子。 |
| `wait(m.output.count("minecraft:glass") >= 1, 400)` | 等机器输出中出现玻璃，默认从下方访问。 |
| `io m.output to order.output with "minecraft:glass" x 1 timeout 100` | 将玻璃收入这笔订单的交货缓冲。 |
| `print order.id`、`print order.target`、`print "已投料"` | 在执行状态中记录订单或工序信息。 |
| `return 1` | 结束线性工序并尝试交货。 |

当前可发布的函数逐条执行绑定、投料、等待、回收、打印和返回。复杂制作可以拆成多个函数，各自声明目标与所需原料，让 ME 规划器展开整条链。发布文件、检查规划和交货的完整过程见[将工厂工序发布给 ME](card.md)。

## 工厂程序数据的配方

<RecipesFor id="ifn:program_data" />
