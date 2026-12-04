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

在 LoomShell 中输入 `run /os/lib/hello.ls`，再用 `ps 作业号` 查看输出。这个系统示例用类、方法和虚拟内存计算出 12。普通作业在关闭终端后继续运行。脚本可以使用 `.ls` 或原来的 `.loom` 文件名。

| 语法 | 示例 |
| --- | --- |
| 局部变量和常量 | `let n = 0; const max = 8;` |
| 条件和循环 | `if (n < max) { n++; }`、`while (n < max) { n++; }`、`for (let i = 0; i < 8; i++) { print i; }`、`for (const v of [2,3]) { print v; }`。支持 break、continue。 |
| 函数、类和方法 | `function twice(n) { return n * 2; }`、`class Meter { constructor(n) { this.n = n; } read() { return this.n; } }`、`new Meter(4).read()` |
| 对象和错误 | `const body = {amount: 4};`、`try { … } catch (err) { print err; } finally { … }` |
| 虚拟地址 | `const p = vm.alloc(8); vm.writeU8(p + 2, 42); print vm.readU8(p + 2); vm.free(p);`。字节值 0–255，每个作业有独立地址空间。 |
| 选择设备 | `bind("ip:192.168.0.7").one()`、`bindAll("type:minecraft:barrel")`。设备提供 ip、name、type 和 online 方法。 |
| 物品和端口 | `me.count("minecraft:glass")`、`m.output.side("down").slot(0).count("minecraft:glass")`。输入输出口还可查询 capacity 和 free。 |
| 移动物品 | `supply m.input with "minecraft:sand" x 4 timeout 200;`、`io m.output to me with "minecraft:glass" x 4 timeout 200;`。设备间转移可以直接将另一台设备的输入口作为目标。 |
| 等待与合成 | `wait(m.output.count("minecraft:glass") >= 4, 400);`、`craft "minecraft:glass" x 4 timeout 600;`。超时按游戏刻；已经交给 ME 的合成可能继续。 |

脚本能通过样板供应库登记 ME 订单回调，或通过网络库接受另一座工厂的请求。独立作业的跨厂例子见[双厂通信](network.md)。

## 在 nano 中补全工厂脚本

在 LoomShell 输入 `nano /data/test.ls`。键入 `i` 后，右上列出 `import`、`if`、`io` 等候选，右下解释选中的那一项。按 ↑ 或 ↓ 换选，Tab 接受，Alt + 数字直接插入对应行。Ctrl + 空格可以主动展开候选。在 `math.`、库别名或对象后输入点号时，可以查看成员及其用途。

输入 `let m = bind("ip:`，选中设备地址后可拖动预览模型旋转、滚轮缩放。补齐为 `let m = bind("ip:实际地址").one();` 后，在下一行输入 `m.input.side("north").slot(`。方向使用世界坐标。下方会切换为槽位预览；点击亮起的槽格，即可填入这一面实际使用的编号（从 0 开始）。有些方向没有物品槽，未适配原生面板的设备会显示端口槽位网格。预览只用于编写脚本。

## 读第一份完整脚本

下面这份脚本已放在启动盘 `/os/lib/sequence.loom`。在厂内接一台基本级序列装配器，配置 α、β。主网准备一份铜锭和一份红石粉，工厂准备运行内存与算力。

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

`import` 引入库，`as` 起别名。`fn` 声明函数，括号里的 `order` 是本次订单，`-> Int` 表明结果是整数。`let` 把局部名字与设备绑定，`.one()` 要求只找到一台。若摆了两台同类机器，改用 `bind("ip:192.168.0.7").one()` 并填真实 IP。

`sq.put` 从订单缓冲取一件材料，送往指定逻辑面。`sq.take` 等待并收回成品。`return 1` 表示本次函数成功，ME 收到匹配的实物才算交货。`step publish` 里的两条 `requires` 让规划器能算出材料，`provide` 注册可下单的避雷针。

## 普通机器的 IO 语法

| 表达式 | 在订单中的作用 |
| --- | --- |
| `io order.input to m.input.side("up") with "minecraft:sand" x 1 timeout 100` | 从这笔订单向机器上面送入一份沙子。 |
| `wait(m.output.count("minecraft:glass") >= 1, 400)` | 等机器输出中出现玻璃，默认从下方访问。 |
| `io m.output to order.output with "minecraft:glass" x 1 timeout 100` | 将玻璃收入这笔订单的交货缓冲。 |
| `print order.id`、`print order.target`、`print "已投料"` | 在执行状态中记录订单或工序信息。 |
| `return 1` | 结束线性工序并尝试交货。 |

当前可发布的函数逐条执行绑定、投料、等待、回收、打印和返回。复杂制作可以拆成多个函数，各自声明目标与所需原料，让 ME 规划器展开整条链。下一步在 [LoomOS](os.md) 中发布，或跟做[内存卡实习](card.md)。
