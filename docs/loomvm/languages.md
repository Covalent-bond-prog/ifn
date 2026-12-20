# 在 LoomOS K0 编译和运行脚本

在 1.0.1 分支根目录启动 [Java 实验终端](guest.md)。以下例子使用默认的 2 CU/t、2 KiB RAM 和一张 1K 卡。现有游戏终端、世界存档和 AE2 订单仍走原来的 Java 服务。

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
loom:/$ lsc /home/hello.ls -o /bin/hello.lvm
OK
loom:/$ run /bin/hello.lvm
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

把 UTF-8 源码保存为 `factory.sfm`。在项目目录启动时显式传入这个文件，随后在提示符输入 `check /data/factory.sfm` 和 `sfm /data/factory.sfm`。也可指定 `.js` 或 `.ls`，用 `run /data/文件名` 自动选择执行方式。文件名区分大小写，请用小写后缀和无空格的文件名。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q -PloomSource=factory.sfm
~~~

只复制指定普通文件的启动快照，最多 16,384 B。修改原文件后需重启终端。`/data` 中无法浏览宿主的其他文件。`write` 在 `/home` 中新建或覆盖一份临时源码，`append` 向已创建的源码追加换行和一行内容。每条命令含前缀共 120 个 UTF-8 字节。`lsc` 只向 `/bin` 写入 `.lvm`。这些临时文件共用 16 个名额和 64 KiB 容量，重启清空。无法覆盖挂载的文件。编译失败会保留旧镜像，已启动的任务继续用原程序。

`check` 解析完整文件，LS 还会试编译。成功后不会写文件、分配 PID 或执行搬运。语法诊断带语言和行号。运行时配额、除零和动态类型问题仍可能让进程出错。`ps` 查看任务，`kill PID` 回收分区，`step` 让内核再调度最多八个时间片。独立终端在等待键盘输入时暂停时钟。长周期程序可多次 `step`。提高 `-PloomCu` 后，同一条命令可能在更少的模拟刻内完成，观察库存时要等触发时刻到达。

## 三种执行方式

| 文件 | 入口 | 实现 |
| --- | --- | --- |
| [hello.ls](../../experiments/loomvm/guest/hello.ls) | `lsc /home/hello.ls -o /bin/hello.lvm` 或 `run /home/hello.ls` | [编译器](../../experiments/loomvm/java/LoomCompiler.java) 生成 L100 用户指令，前者保存标准 LVM1 镜像，后者直接运行 |
| [demo.js](../../experiments/loomvm/guest/demo.js) | `js /home/demo.js` 或 `run /home/demo.js` | [JS 解释器](../../experiments/loomvm/java/GuestJs.java) 按内部指令逐步执行，可在函数内暂停和恢复 |
| [move.sfm](../../experiments/loomvm/guest/move.sfm) | `sfm /home/move.sfm` 或 `run /home/move.sfm` | [SFM 解释器](../../experiments/loomvm/java/GuestSfm.java) 常驻，等待在线刻并操作本机实验库存 |

### LS 原生编译范围

支持 `let`、`const`、块作用域、`if/else`、`while`、三段式 `for`、`break`、`continue`、赋值和作为语句的 `+=`、`-=`、`++`、`--`。整数有符号 64 位，`7 / 2` 得到 `3`。可用算术、比较、布尔值、取反和短路逻辑。变量必须初始化且类型固定。`print` 可打印整型、布尔表达式或字符串字面量。`print readLine();` 等待一行并回显。`yield();` 让出时间片，`return n;` 或 `exit(n);` 退出，默认返回 0。

运行库随程序生成，只在用到时加入十进制格式化例程。r1…r12 暂存表达式，r13 为临时寄存器，r14 保存返回地址。私有区 `[640,760)` 用作收发缓冲，长字符串按 UTF-8 边界拆成多次 SVC 1。读取最多 119 B，预留一个换行。`[760,896)` 保存最多 17 个变量。镜像代码上限为 12,272 B。目前不编译动态对象、函数、类、导入、异常或游戏设备调用。原版 [LoomScript](../../src/main/java/com/covalent/ifn/loom/LoomScript.java) 仍负责游戏脚本。

### JS 子集

与 LS 共用[语句和表达式解析](../../experiments/loomvm/java/ScriptProgram.java)，数字使用双精度，`7 / 2` 得到 `3.5`。支持字符串拼接和 `.length`、布尔值、`null`、`undefined`、`NaN`、`Infinity`、严格比较、分支、循环、顶层具名函数及递归。函数要先声明再调用，实参与形参数量须相同。提供 `Number`、`String`、`Math.floor/ceil/abs/sqrt/min/max/pow`、`console.log`、`readLine`、`yield` 和 `exit`。每次输出含换行最多 120 B。

当前未实现完整 ECMAScript。没有数组、对象、闭包、模块、异步 API、`eval`、Java 互操作、文件或网络访问。字符串转义、作用域和数值转换只覆盖常用形式。解释栈采用分区内的数据配额，最高 4 KiB。每个值计 8 B，字符串另计每个 UTF-16 代码单元 2 B，调用帧另计 16 B。这是客体计费，实际 Java 堆占用需要另测。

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
- 尚未接入世界容器、AE2、流体、能量、红石、标签组、面或槽位选择。未知物品、标签和不支持的语句在启动前报错。定时器持续运行，直到 `kill` 或结束会话。

## 成本与验证

[扫描器](../../experiments/loomvm/java/GuestSyntax.java) 限制每份源码最多 2,048 个词法单元，解析嵌套最多 32 层。源码处理按每 127 B 收 12 CU。运行时三种语言共享 K0 的进程名额、内存准入、32 步时间片和控制台设备。每条原生指令或解释步骤收 1 CU，SFM 每对来源与目标累计 4 CU 后才尝试搬运，同时扣除实际使用的本机 I/O。详见[设备接口](devices.md)。

上面示例的 `lsc` 和随后 `run` 合计用 699 CPU CU 和 48 设备 CU，含命令处理和提示符。2 CU/t 下分别需要 159 和 215 个模拟刻，256 CU/t 下为 5 和 6 刻。`.\gradlew.bat checkLoomKernel` 运行[回归测试](../../experiments/loomvm/java/GuestLanguageChecks.java)。其中 64 台机器各运行一个 JS 长循环和一个 SFM 定时任务，分别核对 1 至 64 件目标库存。测试按顺序驱动各机器，未测游戏服 TPS。
