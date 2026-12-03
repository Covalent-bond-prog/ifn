---
navigation:
  title: 实习 · 在 ME 终端下单内存卡
  icon: ifn:memory_card_1k
  parent: ifn:index.md
  position: 23
item_ids:
  - minecraft:glass_pane
---

# 实习 · 在 ME 终端下单内存卡

在本厂接一台**基本级序列装配器**，给两个世界方向分配 α 与 β。先在 `devices` 确认能看到这台机器，再将两块印刷硅板、一枚逻辑处理器和一块玻璃板存入主网。若主网已有这些中间件的制作样板，规划器也能递归制作它们。

打开 `nano /data/memory.loom`，录入下列完整文件。这个例子专门演示最后一道装配；验收车间里已有 `/data/card.loom` 和整条上游工序，在那里直接用现有文件即可。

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

1. Ctrl+S 保存，Ctrl+X 返回。执行 `run /data/memory.loom publish`；在验收车间则检查 `orders` 中已有的导出。
2. 输入 `plan ifn:memory_card_1k 1`。检查缺料和计算后端。在 ME 终端选择 1K 集成工厂内存卡，数量填 1，确认开始。
3. 用 `orders` 查看订单。机器先收两块硅板，再收处理器和玻璃板；组装结束后从 β 回货。确认 ME 库存增加一张完整内存卡。
4. 若规划缺料，补齐上游样板或材料；若停在设备绑定，检查厂内是否有重名或第二台同类机器；若机器产生错误装配产物，拿走产物、恢复供电并核对配面。
