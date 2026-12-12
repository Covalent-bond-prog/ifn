---
navigation:
  title: 将工厂工序发布给 ME
  icon: ifn:memory_card_1k
  parent: ifn:index.md
  position: 23
item_ids:
  - minecraft:glass_pane
---

# 将工厂工序发布给 ME

在 ME 终端请求一种物品时，合成规划器要先知道哪台设备能做、每次需要什么材料。工厂通过样板供应库登记这两件事。玩家确认订单后，工厂才执行对应的函数。要换成自己的产品，需要同时修改材料声明、加工步骤和交付的物品。

## 一笔订单的去向

1. 在 `step publish` 中，`pp.requires` 为同一个函数逐项登记原料，`pp.provide` 登记产物的物品 ID、组件匹配方式和回调函数名。规划器可以从库存取料，也可以借助其他样板先合成这些原料。
2. ME 派单后，原料进入这笔订单的输入缓冲。在回调里，普通机器用 `io` 投料，序列装配器用 `sq.put` 按逻辑面送料。用 `devices` 核对绑定的机器；同类型设备有多台时，按厂内 IP 指定其中一台。
3. 从机器取出的成品要进入本单的输出缓冲。序列库的 `sq.take` 会等到配方规定的面有成品再收取。`return 1` 表示工序成功，ME 收到匹配的实物才能交货。

## 对照内存卡配方读一份声明

这份脚本对应[基本级装配器](../factory/sequence.md)的一份 1K 内存卡配方。第一步需要两块印刷硅板，因此声明和投料都写 2。最后一次投料在 α 面，取成品却要回到 β 面。发布前在本厂输入 `devices`，找到要接单的基本级装配器，把下面的 `192.168.0.7` 换成它的厂内 IP。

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

## 发布、修改与撤下

在数据盘用 nano 保存文件，例如保存为 `/data/memory.loom`，然后输入 `run /data/memory.loom publish`。用 `plan ifn:memory_card_1k 1` 检查是否缺料，再在 ME 终端确认合成。`orders` 可以查看本厂接到的单和缓冲里的实物。若机器做出了错误产物，先取走它，再查逻辑面和投料顺序。

修改源文件后需要重新发布。输入 `unpublish /data/memory.loom` 可以撤下该文件提供的新订单入口。已经交给机器的材料和工厂缓冲里的材料要分别检查，订单恢复命令见 [LoomOS](os.md)。
