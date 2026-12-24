---
navigation:
  title: 序列装配器
  icon: ifn:sequence_basic
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:sequence_basic
  - ifn:sequence_certus
  - ifn:sequence_fluix
  - ifn:strange_assembly
---

# 序列装配器

序列装配器是一类独特的工艺设备。在集成工厂网络中，相当一部分原料和设备都需要用它制造。如果你打算深入使用集成工厂的更多设备，这一章或许会对你有一些帮助。

## 制作装配器

第一台**基本级序列装配器**在工作台制作。上排两侧各放一个铁锭，中间放活塞；中排两侧各放一颗赛特斯石英水晶，中间放工作台；下排中央放一份红石粉。

<Recipe id="ifn:sequence_basic" />

有了基本级装配器，就可以用它制造**赛特斯级序列装配器**。再用赛特斯级制造**福鲁伊克斯级序列装配器**。这两道工序各做出一台新机器，原来的装配器可以留下继续做本级配方。

<RecipesFor id="ifn:sequence_certus" />

<RecipesFor id="ifn:sequence_fluix" />

## 分配工作面

配方按**面、物品、数量与先后顺序**执行。右键单方块装配器，在六个世界方向上分配逻辑面。点击未分配的方向会取一个空闲编号；切换到已用编号时，两面的编号互换。如果你不希望自己的工作一团糟，最好在开始工作之前记下每个方向分配的是哪个逻辑面。

| 等级 | 需要的面 | 单步 / 组装（基础速度） |
| --- | --- | --- |
| 基本 | 2 | 1 秒 / 3 秒 |
| 赛特斯 | 4 | 1 秒 / 3 秒 |
| 福鲁伊克斯 | 6 | 1 秒 / 5 秒 |

## 投料与取件

[序列装配配方表](production.md)按加工用的装配器分组。找到要做的物品后，在机器上给配方用到的面分配编号，接通电力，再从第一步指定的面送料。等这一步结束再送下一步。右侧升级栏里的加速卡可以缩短每一步和最终组装的时间。

做一张 1K 工厂内存卡时，先从 α 面送入两块印刷硅板，两块可以分开送。接着从 β 面送入逻辑处理器，再从 α 面送入玻璃板。组装完毕，从 β 面取卡。如果机器收到错误的材料，或正确的材料从错误的面、在错误的步骤进入，机器会耗尽存电。生成的“莫名其妙的装配产物”可以从任意面取出。取走它，恢复供电，再开始下一批。

## 同配方并行

单机运行时，基本级最多同时做 **2** 份，赛特斯级 **4** 份，福鲁伊克斯级 **8** 份。每步及最终组装按份数扣电；加工时间与单份相同。

<ifn:WithMod id="ae2lt">

[过载序列装配矩阵](overload_matrix.md)有 36 个逻辑面，投料和终组装由闪电驱动。基础并行 16 份，插入闪电坍缩矩阵后为 320 份。猪咪级装配器只有一个逻辑面，最多并行 64 份。

</ifn:WithMod>

<ifn:WithMod id="mekanism">

[通用级序列装配器](universal_assembler.md)每增加一个作用块，就多一个逻辑面，并可以多做一份，最多并行 32 份。

</ifn:WithMod>

把装配器放入[序列装配车间](workshops.md)，可在上述基础上最多增加 4 份并行，并获得最高双倍的车间速度加成。常规装配器每批上限 64 份。闪电矩阵先加并行再乘坍缩倍率，闪电工位只能在专属车间工作。

出厂默认自动并行。首笔投料中的完整配方份数决定倍率，受机器上限约束；不足一份时按一份接收，继续补齐。不足一整倍或超出上限的尾数退回输入方。使用漏斗、首料无法堆叠，或想精确控制批量时，先在空闲机器上点击并行按钮选择份数，Shift 点击反向切换。此后同一面的正确原料可以分多次补足。已经开始的批次保持原倍率。

## 整合包作者 · 用 KubeJS 改配方

在装有 KubeJS 的实例中，将下例保存为 `kubejs/server_scripts/sequence.js`。它用相同 ID 替换内置的内存卡配方；要保留原配方并另加一道工序，省去 remove 那一行，并使用新的 ID。

<ifn:CodeBlock label="KubeJS">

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

</ifn:CodeBlock>

步骤数组从上往下读取，count 省略时为一件。输入和输出的逻辑面必须在所选机器能使用的范围内。保存后执行 `/reload`。如果替换了上面这张内存卡的配方，重新打开[工厂数据存储元件与运行内存](storage.md)，核对内存卡配方中的投料与取出面。

整合包新增的产物也可以在指南里显示。把 `<RecipesFor id="模组ID:物品名" />` 单独写在指南页面的一行，填入产物的注册名。指南会把这个物品已加载的工作台配方和序列配方列在这里。
