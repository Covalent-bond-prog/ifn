# 在 LoomOS K0 编译和运行脚本

在 1.0.1 分支根目录启动 [Java 实验终端](guest.md)。以下例子使用默认的 2 CU/t、2 KiB RAM 和一张 1K 卡。[游戏终端](production.md)将任务接入已形成的工厂，使用存档中的磁盘、真实设备和 AE2 订单服务。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q
~~~

~~~text
LoomOS L100 OK
loom:/$ ls /home
demo.js
hello.ls
move.sfm
loom:/$ check /home/move.sfm
OK
loom:/$ lsc /home/hello.ls -o /bin/hello.exl
OK
loom:/$ run /bin/hello.exl
PID 1
Hello, LoomOS!
exit 1 = 42
loom:/$ js /home/demo.js
PID 2
Average 3.5
exit 2 = 0
loom:/$ stock
label iron_ingot coal
a 64 16
b 0 0
c 0 0
loom:/$ sfm /home/move.sfm
PID 3
loom:/$ stock
label iron_ingot coal
a 63 16
b 1 0
c 0 0
loom:/$ kill 3
killed
loom:/$ write /home/calc.js const n = Number(readLine());
OK
loom:/$ append /home/calc.js console.log("Result", n * 7);
OK
loom:/$ run /home/calc.js
PID 4
stdin 4
loom:/$ send 4 6
Result 42
exit 4 = 0
loom:/$ exit
~~~

## 试自己的文件

把 UTF-8 源码保存为 `factory.sfm`。在项目目录启动时显式传入这个文件，随后在提示符输入 `check /data/factory.sfm` 和 `sfm /data/factory.sfm`。也可指定 `.js` 或 `.ls`，用 `run /data/文件名` 自动选择执行方式。已有独立的 `.exl` 或 `.lvm` 文件时也可挂载，直接用 `run` 启动。文件名区分大小写，请用小写后缀和无空格的文件名。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q -PloomSource=factory.sfm
~~~

只复制指定普通文件的启动快照，最多 16,384 B。修改原文件后需重启终端。`/data` 中无法浏览宿主的其他文件。`write` 在 `/home` 中新建或覆盖一份临时源码，`append` 向已创建的源码追加换行和一行内容。每条命令含前缀共 120 个 UTF-8 字节。`lsc` 只向 `/bin` 写入 `.exl` 或旧后缀 `.lvm`。这些临时文件共用 16 个名额和 64 KiB 容量，重启清空。无法覆盖挂载的文件。编译失败会保留旧镜像，已启动的任务继续用原程序。

`check` 解析完整文件，LS 还会试编译。编译器只为用到的函数生成代码，未调用的函数体经过语法分析，未必能发现其中所有名称和类型问题。成功后不会写文件、分配 PID 或执行搬运。语法诊断带语言和行号。运行时配额、除零和动态类型问题仍可能让进程出错。`ps` 查看任务，`kill PID` 回收分区，`step` 让内核再调度最多八个时间片。独立终端在等待键盘输入时暂停时钟。长周期程序可多次 `step`。提高 `-PloomCu` 后，同一条命令可能在更少的模拟刻内完成，观察库存时要等触发时刻到达。

## 三种执行方式

| 文件 | 入口 | 实现 |
| --- | --- | --- |
| [hello.ls](../../experiments/loomvm/guest/hello.ls) | `lsc /home/hello.ls -o /bin/hello.exl` 或 `run /home/hello.ls` | [编译器](../../experiments/loomvm/java/LoomCompiler.java) 生成 L100 用户指令，前者保存标准 LVM1 镜像，后者直接运行 |
| [demo.js](../../experiments/loomvm/guest/demo.js) | `js /home/demo.js` 或 `run /home/demo.js` | [JS 解释器](../../experiments/loomvm/java/GuestJs.java) 按内部指令逐步执行，可在函数内暂停和恢复 |
| [move.sfm](../../experiments/loomvm/guest/move.sfm) | `sfm /home/move.sfm` 或 `run /home/move.sfm` | [SFM 解释器](../../experiments/loomvm/java/GuestSfm.java) 常驻，等待在线刻并操作本机实验库存 |

### LS 原生编译范围

`run /home/hello.ls` 适合边改边试。启动时先解析源码和导入模块，检查类型并确定地址。[源码任务](../../experiments/loomvm/java/LoomSource.java) 在第一次执行到一条语句时才把对应的汇编指令编码成机器码。标签处和长语句会再分段，每次最多生成 32 条指令。同一进程循环执行时复用机器码，进程结束即丢弃缓存。每条用户指令收 2 CU。

反复运行的程序建议先用 `lsc /home/hello.ls -o /bin/greet.exl` 编译一次。此后输入 `greet`、`run greet`、`run /bin/greet` 或 `run /bin/greet.exl` 即可启动，每条用户指令只收 1 CU。详见[命令查找顺序](guest.md#命令查找)。

两条路径使用同一个 [Java 种子编译器](../../experiments/loomvm/java/LoomCompiler.java)，都由虚拟 CPU 执行 L100 机器码。镜像不包含 LS 源码或语法树。游戏中的 `legacy` 命令保留 [LoomScript 兼容解释器](../../src/main/java/com/covalent/ifn/loom/LoomScript.java)。有关 LS 版编译器的验证结果，见[编译器自举](bootstrap.md)。

#### 运行游戏 ROM 的示例

[游戏自带的 hello.ls](../../src/main/resources/data/ifn/loomos/rom/os/lib/hello.ls) 用一个计数器累加数组中的正数，将结果写入分配的内存，读出后在 `finally` 中释放内存。它和上面实验盘里的同名文件内容不同。用下面的命令直接挂载原文件。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q -PloomSource=src/main/resources/data/ifn/loomos/rom/os/lib/hello.ls
~~~

~~~text
LoomOS L100 OK
loom:/$ check /data/hello.ls
OK
loom:/$ lsc /data/hello.ls -o /bin/rom.exl
OK
loom:/$ run /bin/rom.exl
PID 1
loom:/$ step
12
exit 1 = 0
loom:/$ run /data/hello.ls
PID 2
loom:/$ step
loom:/$ step
12
exit 2 = 0
loom:/$ exit
~~~

#### 当前可用语法

| 范围 | 支持的用法与限制 |
| --- | --- |
| 基础表达式 | 有符号 64 位整数、布尔值、字符串、算术、比较、取反、短路逻辑、按位 `&`、`\|`、`^`、`~` 和移位 `<<`、`>>`、`>>>`。`7 / 2` 返回 `3`。变量须初始化，类型固定。支持赋值、复合赋值、后置 `++` 和 `--`。`a[i++] += 5` 只求一次索引 |
| 控制流 | `let`、`const`、块作用域、`if/else`、`while`、三段式 `for`、`for (const x of values)`、`break` 和 `continue` |
| 函数 | 顶层 `function`、`fn add(x: int, y: int) -> int`、`const f = (x,y) => x+y` 和块体箭头函数。先声明再调用，参数类型由第一次编译到的调用确定，注解不做转换。支持递归，尚未推断出类型的递归结果按整数处理 |
| 集合与对象 | 同类型定长数组支持读写、`.length` 和遍历。对象字面量有固定字段。`class` 支持 `new`、`constructor`、`this` 和实例方法，字段由构造器正文中的直接赋值确定，支持整数、布尔值、字符串和动态集合句柄 |
| 文本和终端 | 字符串可用作变量、参数和返回值，`.length` 按 UTF-16 代码单元计数。`print` 可输出标量和拼接表达式。`print readLine();` 等待一行并回显。`yield();` 让出时间片。顶层 `return n;` 或 `exit(n);` 指定退出值，默认 0 |
| 内存与错误 | `vm.alloc(n)`、`vm.alloc(name,n)`、`vm.address(name)`、`vm.readU32(p)`、`vm.writeU32(p,v)`、`vm.readU8(p)`、`vm.writeU8(p,v)`、`vm.free(p)`。`try/catch/finally` 可处理 `E_OOB`、`E_RANGE`、`E_ADDRESS`、`E_NO_MEMORY`、`E_DIV_ZERO` 和 `E_ALLOC`。未捕获时输出错误名，分别以 −1 至 −6 退出。跨函数出错或用 `return`、`break`、`continue` 离开保护区时仍执行清理 |

#### 宽整数

~~~ls
const high: u128 = 340282366920938463463374607431768211455;
const next = io.ubigint(high) + 1;
const debit: i128 = -17;
print next;
print io.bigint(debit) * 3;
try { print high + 1; } catch (e) { print e; }
~~~

依次输出 2 的 128 次方、`-51` 和 `E_RANGE`。可以使用 `: bigint`、`: ubigint`、`: i128`、`: u128` 声明变量，也可以用 `io.类型(值)` 显式转换十进制文本或整数。`i128` 覆盖 −2¹²⁷ 至 2¹²⁷−1，`u128` 覆盖 0 至 2¹²⁸−1。`bigint` 带符号，`ubigint` 非负。每个输入与结果最多 1024 位十进制数字，正负号另计。实际还受任务内存限制。

宽整数支持 `+ - * / %`、比较、打印和 `text.decimal`。整数除法向零取整。普通整数参与运算时先检查其是否落入宽类型允许的范围。两种宽类型混用前须先显式转换。超范围或无符号负数抛出 `E_RANGE`，除零抛出 `E_DIV_ZERO`。普通整数仍为 64 位。宽整数通过 LoomOS 的十进制调用传递，按参数长度收费。

#### 模块和标准库

`import "counter.ls" as c;` 按当前源文件所在的客体目录查找模块，省略 `.ls` 时自动补全。可用 `c.add(2)` 调用函数、用 `c.count` 读取全局变量。重用同一路径只初始化一次，循环导入会报错。旧命令行可以先用 `write` 在 `/home` 创建两个文件再运行。单文件挂载仍只暴露用户指定的一个文件。

~~~ls
const items = vec.new(0);
const index = map.new(0);
items.push(42);
index.set("铁锭", 0);
print "库存 " + items.get(index.get("铁锭"));
items.free();
index.free();
~~~

| 入口 | 约定 |
| --- | --- |
| `vec.new(capacity)` | 整数向量支持 `push`、`pop`、`get`、`set`、`.length`、`free`。索引从 0 开始，push 返回新长度 |
| `map.new(capacity)` | 字符串键和整数值，支持 `set`、`get`、`has`、`delete`、`.length`、`free`。缺失键读取报 `E_OOB`，删除返回布尔值。两种集合均可从 0 容量开始，释放会使所有旧别名失效 |
| `text` | `size(s)`、`byteAt(s,i)` 按 UTF-8 字节访问，`s.length`、`code(s,i)` 按 UTF-16 单元计数。越界的 byteAt 和 code 返回 −1。`s[i]` 和 `char(s,i)` 取在该位置开始的完整字符，`slice(s,start,end)` 允许负下标并排除被截断的代理对 |
| 字符串转换 | `text.concat`、`text.compare`、`text.decimal`、`text.number`、`text.fromCodePoint`。字符串比较按内容，拼接可保存到变量。`text.encode(s,p)` 将 UTF-8 写入已分配的块并返回字节数，`text.decode(p,n)` 校验后复制。无效编码、数值越界报 `E_RANGE` |
| `vm` | 命名块按名称内容查找，重名报 `E_ALLOC`。U32 读写使用小端、4 字节对齐，写入低 32 位。字节写入限 0…255。越过已分配范围报 `E_OOB` |
| `fs` | `read(path,offset,p,n)`、`write(path,offset,p,n)` 每次最多传 120 B。`commit(path)` 原子发布，`abort(path)` 取消写入。程序必须检查返回值，错误码见[文件调用](guest.md#用户态系统调用) |

### 调用 MPM

`run`、`lsc` 和自举编译器支持相同的只读 `.mpm` 模块。`import "@2" as h;` 按编译时的目录解析，生成的包装函数使用稳定包名。保存脚本时建议直接使用完整路径。下例可在[独立终端](guest.md#mpm-工具和库)运行。

~~~ls
import "/os/lib/mpm/html.mpm" as html;
print html.heading("A & B");
return 42;
~~~

`html.heading("A & B")` 等价于 `mpm.call("html.heading", "A & B")`。K0 的原生调用支持 0 至 4 个字符串参数，结果也是字符串。传入整数用 `text.decimal(n)`，读取十进制整数用 `text.number(s)`。可用 `try/catch` 处理 `E_MPM` 和 `E_NO_MEMORY`。Shell 保留更具体的设备错误信息。编译后的镜像仍需在执行时找到目标包并通过权限检查。

正式游戏的[脚本服务](../../src/main/java/com/covalent/ifn/loom/ScriptJobs.java) 提供[十一个标准模块](production.md#标准库)和 [MPM v1](../mpm-api.md) 附属库。闭包式 RPC 和动态对象字段仍由兼容解释器处理。正式终端的 MPM 描述文件也不能作为 L100 镜像启动。

#### L100 运行时

[解析器](../../experiments/loomvm/java/LoomParser.java) 构建语法树，编译器把表达式、函数和异常路径转换成 L100 指令。[链接阶段](../../experiments/loomvm/java/LoomCode.java) 计算地址并按需加入输出、字符串和[字节内存例程](../../experiments/loomvm/java/LoomMemory.java)。r1…r9 暂存表达式和实参，方法接收者占一个位置。r10 的低 32 位指向字节块链表，高 32 位记录集合分配代号，r11 传递错误码，r12 指向堆的下一空位，r13 用作临时寄存器，r14 保存返回地址，r15 为栈顶。

用户数据区从地址 640 起。种子编译器按程序需要预留至多 120 B 的收发缓冲，全局变量和临时值每项 8 B。长文本按 UTF-8 边界拆分输出，读取最多 119 B，预留一个换行。堆向高地址增长，调用栈向低地址增长。分配和调用前均检查边界。定长数组、对象和长期保留的字符串在任务结束时统一回收。循环中宜复用对象，动态集合与字节块可主动释放。

[分配器](../../experiments/loomvm/stdlib/memory.asm)使用 16 B 块头，记录前块地址、容量、有效长度和名字或分配代号。单次请求为 1…524,288 B，实际可用量受任务分区和头部开销约束。空闲块按需拆分和合并，重新分配后清零。合并不会跨过对象或字符串。曾用作 16 B 托管槽的块保留头部，供相同尺寸的托管分配复用，避免旧引用在地址重用后重新生效。普通板的程序代码上限为 12,272 B。

### JS 子集

JS 与 LS 共用词法扫描器。[JS 解析器](../../experiments/loomvm/java/ScriptProgram.java) 单独生成解释器指令，数字使用双精度，`7 / 2` 得到 `3.5`。支持字符串拼接和 `.length`、布尔值、`null`、`undefined`、`NaN`、`Infinity`、严格比较、分支、循环、顶层具名函数及递归。函数要先声明再调用，实参与形参数量须相同。提供 `Number`、`String`、`Math.floor/ceil/abs/sqrt/min/max/pow`、`console.log`、`readLine`、`yield` 和 `exit`。每次输出含换行最多 120 B。`sleep(ticks)` 可等待 1 到 72000 刻。条件表达式 `test ? yes : no` 只执行选中的分支。字符串支持 `trim`、`slice`、`includes`、`startsWith`、`endsWith`、`indexOf` 和大小写转换。通过 `mpm.call` 可以调用已挂载的包和游戏内服务。

当前未实现完整 ECMAScript。没有数组、对象、闭包、模块、异步 API、`eval`、Java 互操作、宿主文件或宿主网络访问。字符串转义、作用域和数值转换只覆盖常用形式。解释栈采用分区内的数据配额，最高 4 KiB。每个值计 8 B，字符串另计每个 UTF-16 代码单元 2 B，调用帧另计 16 B。这是客体计费，实际 Java 堆占用需要另测。

### SFM 兼容范围

语法参考 TeamDman 的 [Super Factory Manager 示例](https://github.com/TeamDman/SuperFactoryManager/tree/7e4fde4ac1e05cab25f7235f6556c89faa9616b9/examples)和 [SFML 文法](https://github.com/TeamDman/SuperFactoryManager/blob/7e4fde4ac1e05cab25f7235f6556c89faa9616b9/platform/minecraft/core-liquid-template/src/main/antlr/sfml/SFML.g4)。这里独立实现定时物品搬运的子集，关键词忽略大小写，可选 `NAME`，用 `--` 写行注释。

~~~text
NAME "Keep coal nearby"
EVERY 1 SECOND DO
    IF a HAS GE 6 minecraft:coal THEN
        INPUT 2 RETAIN 4 coal FROM a
        OUTPUT RETAIN 8 coal TO b
        OUTPUT TO c
        FORGET
    END
END
~~~

- `a`、`b`、`c` 各代表一个虚拟库存。每个库存可存铁锭和煤各 64 件。初始 `a` 有 64 枚铁锭和 16 块煤。物品可省略 `minecraft:`，不指定物品时依次尝试铁锭和煤。`stock` 查看当前数量。
- `INPUT` 记录来源、总量上限和来源保留量。`OUTPUT` 按来源顺序尝试接收，`RETAIN` 限定目标库存上限。只扣实际接收量，多个输出共享本轮剩余输入额度。`FORGET` 和触发块结束均清空来源。`EACH` 对单库存标签与裸标签效果相同。
- `EVERY` 支持正整数刻或秒，1 秒按 20 刻算。到期前任务进入 `TIMER`，落后时跳过错过的周期。每份程序最多 8 个触发块、每块最多 8 条输入，合计最多 256 条内部指令。条件支持 `IF 标签 HAS 比较 数量 [物品] THEN … [ELSE …] END`。
- 正式工厂可操作游戏内物品容器和 ME。`TO EACH a, b` 依次处理多个目标。支持单面和单槽，如 `TOP SIDE SLOTS 0`。未知物品和非法语法在启动前报错，实际端口在操作时解析。流体、能量和化学品可用 LS 的 `std/transfer`。SFM 定时器持续运行到被终止或关机。

## 成本与验证

[扫描器](../../experiments/loomvm/java/GuestSyntax.java) 在普通板上限制每份源码最多 2,048 个词法单元，解析嵌套最多 32 层。运行时三种语言共享 K0 的进程名额、内存准入、32 CU 时间片和控制台设备。

| 模式 | 启动时每 127 B | 用户执行 |
| --- | ---: | --- |
| `run /home/hello.ls` | 12 CU | 每条 L100 指令收 2 CU，包含 1 CU 的内存编译费用 |
| `.exl` 和旧 `.lvm` 镜像 | 4 CU | 每条 L100 指令收 1 CU |
| JS、SFM | 12 CU | 每个解释步骤收 1 CU。SFM 每对来源与目标累计 4 CU 后才尝试搬运，同时扣除本机 I/O |

`lsc` 和 `check` 仍按源码每 127 B 收 12 CU。内核、文件与控制台按原[设备规则](devices.md)结算。[对照测试](../../experiments/loomvm/java/GuestSourceChecks.java) 中，带循环和模块导入的程序直接运行需 462 个用户 CU，编译后需 231 个用户 CU。整机费用还取决于文件大小和系统调用次数，运行刻数也会受到调度影响。

开头实验盘示例的 `lsc` 和随后 `run` 合计用 702 CPU CU 和 48 设备 CU，含命令处理和提示符。2 CU/t 下分别需要 159 和 217 个模拟刻，256 CU/t 下为 5 和 6 刻。`.\gradlew.bat checkLoomKernel` 运行[回归测试](../../experiments/loomvm/java/GuestLanguageChecks.java)。其中 64 台机器各运行一个 JS 长循环和一个 SFM 定时任务，分别核对 1 至 64 件目标库存。测试按顺序驱动各机器，未测游戏服 TPS。

`.\gradlew.bat checkLoomParity` 用游戏解释器和 L100 镜像分别执行[同一批 LS 程序](../../src/loomParity/java/LoomParityChecks.java)，将两者的输出与预期值逐一对照。L100 测试给每个程序 256 B 数据区和每片 7 CU。另在 1、2 和 256 CU/t 下通过 K0 终端编译和运行游戏 ROM 示例，核对独立镜像在移除源码后仍能输出 `12`、返回 0 并回收 RAM。本版该程序的 L100 代码为 1,708 B，封装后为 2,300 B。

`.\gradlew.bat checkLoomBootstrapParity` 还会比较 Java 种子和第三代 LS 编译器的输出、退出值、运行时错误及负例诊断。自举编译器生成的游戏 ROM 示例同样在 2 KiB K0 上脱离源码运行。详见[自举验收](bootstrap.md)。
