---
navigation:
  title: 工厂地板
  icon: ifn:factory_floor
  parent: ifn:index.md
  position: 11
item_ids:
  - ifn:factory_floor
---

# 工厂地板

工厂从脚下这片地板确定哪些位置可以安装设备。控制器底面占四格宽、两格深，因此能托住它的最小厂区是 **4×4** 的实心正方形，共用 16 块地板。[控制器](controller.md)可以靠边放，只要底下八格都属于同一片地板。图中橙框标出了它的占地。

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_floor.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="48" />
  <BoxAnnotation color="#ff833e" min="0 0 0" max="4 1 2" thickness="0.035">
    前两排的 8 格用于承托控制器。其余格仍属于同一片地板。
  </BoxAnnotation>
</GameScene>

## 面积与高度

地板按同一高度的四边相邻关系计算。一圈空心边框、缺少一角、只往一边加长一排，都会使这片地板无法成型。扩建时把长宽补成相同边长，默认最大可铺 **32×32**。在[弱电室](workshops.md)插入三张范围卡后可扩到 **96×96**。

手持工厂地板，按住 **Shift** 对准成型地板的外侧面，或从上方对准边缘格。橙色框会预览放置侧和离准星较近的相邻侧，两排共用一个角。右键一次即可将 4×4 扩为 5×5，消耗 9 块地板，可从手中和背包的多个物品堆扣除。预览为红色时，右键会说明材料、障碍或边界问题。

默认从地板往上数，第 1 至第 8 格都在作业高度内。4×4 地板可覆盖 4×8×4 格。要将多方块设备接入工厂，设备的所有部件都要在作业区内；让工厂线缆紧贴设备，并接到地板或控制器。

戴上网络工程师眼镜，对准任意一格地板，即可读取边长、起始坐标和作业空间。眼镜显示地板不合法时，先检查有没有多铺在边缘的一格，再检查内部空洞。

## 配方

<RecipesFor id="ifn:factory_floor" />
