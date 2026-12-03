---
navigation:
  title: 过载序列装配矩阵
  icon: ifn:sequence_overload
  parent: index.md
  position: 13
item_ids:
  - ifn:sequence_overload
  - ifn:sequence_frame
  - ifn:sequence_supply
---

# 过载序列装配矩阵

安装闪电科技（AE2 Lightning Tech，模组 ID 为 `ae2lt`）后，可以搭建 **3×3×3** 的过载矩阵。备齐 **14 个过载装配块、12 个过载供应单元、1 个过载装配控制块**。下面先看整机，再按层搭建。左键拖动各图可旋转。

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_1.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/overload_2.snbt" pos="0 1 0" />
  <ImportStructure src="../assets/assemblies/overload_3.snbt" pos="0 2 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

## 底层与顶层

从上方看，四角和正中放装配块，四条边的中点放供应单元。底层和顶层各用 5 个装配块、4 个供应单元。

| 左列 | 中列 | 右列 |
|---|---|---|
| 装配块 | 供应单元 | 装配块 |
| 供应单元 | 装配块 | 供应单元 |
| 装配块 | 供应单元 | 装配块 |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_1.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="2 1 2" thickness="0.035">
    底层的中心也是装配块。控制块会盖在这格上方。
  </BoxAnnotation>
</GameScene>

## 中层

把唯一的控制块放在中心。在它的四个水平方向各放一个装配块，四角用供应单元补齐。然后照底层再盖一层。

| 左列 | 中列 | 右列 |
|---|---|---|
| 供应单元 | 装配块 | 供应单元 |
| 装配块 | 控制块 | 装配块 |
| 供应单元 | 装配块 | 供应单元 |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/overload_2.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="2 1 2" thickness="0.035">
    控制块位于整座结构的中心；DHCP 分配给矩阵的 IP 对应这里。
  </BoxAnnotation>
</GameScene>

## 接入与操作

整个矩阵放在[工厂地板](floor.md)的作业空间内，让已连接的工厂线缆接触一个外侧部件。矩阵占 **27 个频道，共用 1 个 IP**。右键外壳可以打开控制块界面；如提示结构不完整，查中层四角是否都用了供应单元。

矩阵有 **36 个固定编号的逻辑面**。在 LoomScript 作业脚本开头加入 `import "std/sequence" as sq`，绑定矩阵后用 `sq.faces(设备)` 查询逻辑面数。按 JEI 所列顺序用 `sq.put` 逐件投入，再用 `sq.take` 从配方指定的面取出。物品管道和漏斗无法访问这些逻辑面。

过载矩阵的核心、装配块与供应单元在安装闪电科技后用福鲁伊克斯级生产。矩阵的加工配方由整合包通过数据包或 KubeJS 提供。
