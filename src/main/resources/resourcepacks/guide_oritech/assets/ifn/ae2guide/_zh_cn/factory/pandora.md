---
navigation:
  title: 潘多拉级核心模拟处理车间
  icon: ifn:pandora_controller
  parent: ifn:index.md
  position: 22
item_ids:
  - ifn:pandora_controller
---

# 潘多拉级核心模拟处理车间

<BlockImage id="ifn:pandora_controller" scale="3" />

在配备三张范围卡的工厂内选择 `pandora` 图纸，给构造单元预留 **26×26×16** 的场地。铺满车间地板，内圈屏蔽墙，外圈高强度墙，顶部用屏蔽墙、机灯或冷排封闭。总控紧贴内墙，净空为 22×22×14。

将奥瑞科技的**终极机器核心**（`oritech:machine_core_7`）放进首槽。在其余八槽放入 ME 处理样板。支持组装、原子锻造、铸造、离心和粉碎中确定产出的纯物品配方。需要液体、概率或动态产出的配方无法发布。

按一次操作编码，包含每一种确定的副产物。例如以 4 份烈焰粉组装 1 根烈焰棒。批量由 ME 合成请求决定。移走核心后总控会停止发布样板。

通电并启动 LoomOS，在 ME 终端请求合成。首批可以直接使用内置求解器，随后按[模拟车间](workshops.md)的方法更换算子并比较耗时。

<RecipesFor id="ifn:pandora_controller" />
