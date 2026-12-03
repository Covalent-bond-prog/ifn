---
navigation:
  title: 通用级序列装配器
  icon: ifn:sequence_universal
  parent: index.md
  position: 14
item_ids:
  - ifn:sequence_universal
---

# 通用级序列装配器

安装通用机械（Mekanism）后，用 **1 至 32 块**通用级序列装配作用块拼成一台设备。每块提供一个逻辑面，占用一个频道。图中用 5 块搭成折角，因此有 5 个频道、5 个逻辑面，共用 1 个 IP。

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../assets/assemblies/universal_1.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/universal_2.snbt" pos="0 1 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

## 搭一个五面示例

1. 在同一高度横放 3 块。
2. 在末端朝侧面再放 1 块，形成弯角。此时底层共有 4 块。
3. 在弯角新加的方块上方放第 5 块。

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/universal_1.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="55" />
  <BoxAnnotation color="#ff833e" min="2 0 1" max="3 1 2" thickness="0.035">
    第 5 块就放在这一格上面。
  </BoxAnnotation>
</GameScene>

作用块可向上、向下或水平延伸，各块之间要能沿着相贴的面走通。只在角或棱上接触的两组各自成型。第 33 块一旦接到同组，会使结构超出上限；要保留两组独立设备，请在两组之间留出间隔。

## 连接工厂

把整组置于[工厂地板](floor.md)的作业空间内，用已连接的工厂线缆接触其中一块。右键任一作用块可打开共用的操作界面。分配到的 IP 代表整组；每多接入一个作用块，工厂还要有一个可用频道。

与[过载序列装配矩阵](overload_matrix.md)一样，通用级通过 LoomScript 的 `std/sequence` 库访问逻辑面。更改结构后用 `sq.faces(设备)`（库别名为 `sq`）核对面数，再用配方指定的面投料或取件。

安装通用机械（Mekanism）后，用福鲁伊克斯级制造作用块。通用级的加工配方由整合包通过数据包或 KubeJS 提供。

每块作用块提供一份同配方并行能力。运行中缩小到当前倍率以下时，先补回足够的作用块，再继续这批加工。
