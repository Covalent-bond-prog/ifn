---
navigation:
  title: 超高压石化处理设备车间
  icon: ifn:petrochemical_controller
  parent: ifn:index.md
  position: 21
item_ids:
  - ifn:petrochemical_controller
---

# 超高压石化处理设备车间

<BlockImage id="ifn:petrochemical_controller" scale="3" />

在有三张范围卡的弱电室旁留出 **24×32×16** 的空间，尺寸包含地板和顶盖。选择构造单元的 `petrochemical` 图纸。手工搭建时，用车间地板铺满底层，内圈耐高温墙，外圈耐压密封墙，内层顶盖可用耐高温墙、机灯或冷排。净空为 20×28×14，总控紧贴内墙。

把沉浸工程的**流体泵**放在首槽，后八槽放 ME 处理样板。可用工艺包括精炼、发酵、压榨和混合中具有确定流体产出的配方。按原设备一次操作编码，所有流体量使用 mB，额外物品产物也须完整列出。配方要用催化剂时，输入一份并在输出中原样返还。

例如精炼树脂可输入 12 mB 乙醛和 8 mB 杂酚油，输出 8 mB 酚醛树脂。生物柴油则输入 8 mB 植物油、8 mB 乙醇和一份硝石粉，输出 16 mB 生物柴油并返还原催化剂。先备好 ME 流体存储。流体是硬约束，算法只会缩短处理时间。

通电并启动 LoomOS，在 ME 终端请求合成。首批可以直接使用内置求解器，随后按[模拟车间](workshops.md)的方法更换算子并比较耗时。

<RecipesFor id="ifn:petrochemical_controller" />
