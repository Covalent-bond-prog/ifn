---
navigation:
  title: 过载序列装配矩阵
  icon: ifn:sequence_overload
  parent: ifn:index.md
  position: 13
item_ids:
  - ifn:sequence_overload
  - ifn:sequence_frame
  - ifn:sequence_pigmee
  - ifn:sequence_supply
---

# 过载序列装配矩阵

矩阵把装配器的工作面扩展到 **36 个逻辑面**。这些编号供脚本选择，和外壳上哪一块朝东无关。矩阵可以制造[过载无线根服务器控制单元](../network/overload.md)。只有完成过载根服务器时，矩阵才会爆炸并返还装入的坍缩矩阵。整合包还可以添加其他配方。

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

矩阵有 **36 个固定编号的逻辑面**。在 LoomScript 作业脚本开头加入 `import "std/sequence" as sq`，绑定矩阵后用 `sq.faces(设备)` 查询逻辑面数。根据整合包配方中的步骤用 `sq.put` 逐件投入，再用 `sq.take` 从配方指定的面取出。物品管道和漏斗无法访问这些逻辑面。

## 闪电驱动

将闪电存储元件放入与矩阵同网的 ME 驱动器。厂内线缆自成一张网，驱动器要接在同一张厂内网上。维持 AE 网在线，装配本身只扣闪电。投齐一步就扣 **1 个高压闪电**，最后另扣 **3 个** 完成组装。库存不足时面板显示等待投料放电或等待终组装，补足即继续。电弧动画期间可以接着送料。

每批只付一轮闪电。矩阵基础并行 16 份，空闲时在右侧插入一个闪电坍缩矩阵，并行上限乘以 20，改用等量**极高压闪电**。单机可达 320 份，序列装配车间提供 4 份加成时可达 400 份。首步决定这一批的倍率，取完产物后才能换回高压。自动模式下 Shift 点击并行按钮可直接切到上限。

[闪电处理车间](lightning_processing.md)与矩阵共用四个闪电工艺。制造根服务器仍须使用过载矩阵。

## 结构部件的配方

<Recipe id="ifn:sequence/make_sequence_frame" fallbackText="" />

<Recipe id="ifn:sequence/make_sequence_supply" fallbackText="" />

<Recipe id="ifn:sequence/make_sequence_overload" fallbackText="" />


## 猪咪级序列装配器

猪咪级只有一个逻辑面，每道投料和最终组装都立即完成，同一配方最多可以并行 64 份。

<RecipesFor id="ifn:sequence_pigmee" />
