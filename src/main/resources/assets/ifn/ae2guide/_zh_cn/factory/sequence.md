---
navigation:
  title: 给序列装配器配置工作面
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:sequence_basic
  - ifn:sequence_certus
  - ifn:sequence_fluix
  - ifn:sequence_pigmee
  - ifn:strange_assembly
---

# 给序列装配器配置工作面

配方按**面、物品、数量与先后顺序**执行。右键单方块装配器，在六个世界方向上分配逻辑面。点击未分配的方向会取一个空闲编号；切换到已用编号时，两面的编号互换。备料前先记好 α、β 分别在哪个方向。

| 等级 | 需要的面 | 单步 / 组装（基础速度） |
| --- | --- | --- |
| 基本 | 2 | 1 秒 / 3 秒 |
| 赛特斯 | 4 | 1 秒 / 3 秒 |
| 福鲁伊克斯 | 6 | 1 秒 / 5 秒 |
| 猪咪（闪电科技） | 1 | 即时 / 即时 |

## 同配方并行

基本级最多同时做 **2** 份，赛特斯级 **4** 份，福鲁伊克斯级 **8** 份。过载矩阵为 **16** 份，通用级每个作用块增加一份（最多 **32**），猪咪级 **64** 份。每步及最终组装按份数扣电；加工时间与单份相同。

以两张 1K 内存卡为例，将 4 块印刷硅板一起送入 α，等第一步结束，再送入 β 两枚逻辑处理器、α 两块玻璃板，最后从 β 取两次。内存卡每堆上限为一张，第一张取出后第二张会继续留在输出口。

出厂默认自动并行。首笔投料中的完整配方份数决定倍率，受机器上限约束；不足一份时按一份接收，继续补齐。不足一整倍或超出上限的尾数退回输入方。使用漏斗、首料无法堆叠，或想精确控制批量时，先在空闲机器上点击并行按钮选择份数，Shift 点击反向切换。此后同一面的正确原料可以分多次补足。已经开始的批次保持原倍率。

整条[生产路线与分级配方表](production.md)可直接在本指南查阅。

先从 JEI 打开目标物品的“序列装配”分类，按顺序查看每一步和最后的取出面。机器接通电力且配面完成后，从第一步对应的面送入原料，等这一步结束再送下一步。加速卡装在右侧升级栏，同时缩短步骤与组装耗时。

以 1K 工厂内存卡为例，**α 插入两块印刷硅板 → β 插入一个逻辑处理器 → α 插入一块玻璃板 → 从 β 取出成品**。同一步的两份原料可以逐件送入。投错面、投错物品或打乱顺序会耗尽机器存电，生成可从任意面取出的“莫名其妙的装配产物”。先取走它并恢复供电，再重新开始。

[过载矩阵](overload_matrix.md)提供固定 36 个逻辑面，[通用级](universal_assembler.md)按结构大小提供逻辑面。两者的脚本调用方式见[函数拓展库](../loom/libraries.md)。

## 整合包作者 · 用 KubeJS 改配方

在装有 KubeJS 的实例中，将下例保存为 `kubejs/server_scripts/sequence.js`。它用相同 ID 替换内置的内存卡配方；要保留原配方并另加一道工序，省去 remove 那一行，并使用新的 ID。

```
ServerEvents.recipes(event => {
  event.remove({ id: 'ifn:sequence/memory_card' })
  event.recipes.ifn.sequence('basic', [
    { face: 'alpha', item: 'ae2:printed_silicon', count: 2 },
    { face: 'beta', item: 'ae2:logic_processor' },
    { face: 'alpha', item: 'minecraft:glass_pane' }
  ], { face: 'beta', item: 'ifn:memory_card_1k' }).id('ifn:sequence/memory_card')
})
```

步骤数组从上往下读取，count 省略时为一件。输入和输出的逻辑面必须在所选机器能使用的范围内。保存后执行 `/reload`，再在 JEI 中查看该产物，逐项核对步骤与取出面。
