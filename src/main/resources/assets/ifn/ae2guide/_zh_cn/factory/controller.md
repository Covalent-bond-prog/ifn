---
navigation:
  title: 集成工厂控制器
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 10
item_ids:
  - ifn:factory_controller_panel
  - ifn:factory_casing
  - ifn:factory_drive
  - ifn:memory_slot
  - ifn:factory_dhcp
  - ifn:factory_router_l3
  - ifn:factory_router_l6
  - ifn:factory_router_l9
  - ifn:factory_router_max
---

# 集成工厂控制器

打开工厂面板时，你操作的是整座控制器上的同一台计算机。驱动器里的盘保存系统和文件，内存插槽里的卡提供运行空间，能源仓维持整机供电。路由器把工厂接到上游 ME 网，DHCP 单元给厂内机器发地址。面板和机壳将这些部件组成一台机器。

控制器占地 **4×2**，高 **2** 格。先铺好[工厂地板](floor.md)。示例在 4×4 地板的一端安装控制器，另外两排留给设备和操作通道。

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_floor.snbt" pos="0 0 0" />
  <ImportStructure src="../assets/assemblies/factory_lower.snbt" pos="0 1 0" />
  <ImportStructure src="../assets/assemblies/factory_upper.snbt" pos="0 2 0" />
  <IsometricCamera yaw="215" pitch="32" />
</GameScene>

左键拖动可旋转模型，右键拖动可平移。用旁边的加减按钮缩放，也可以把鼠标停在下面的橙色框上查看说明。

## 第一层 · 网络、能源和存储

从上方看，下表每行对应连续四格。示例的面板一侧朝北，存储一侧朝南。整台沿水平面旋转后，两排的相对位置保持一致。

| 方位 | 西端 | 西中 | 东中 | 东端 |
|---|---|---|---|---|
| 北排 | 工厂路由器 | 能源输入仓 | 能源输出仓 | 工厂 DHCP |
| 南排 | 机壳 | 驱动器 | 内存插槽 | 机壳 |

<GameScene zoom="3.5" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_lower.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="52" />
  <BoxAnnotation color="#ff833e" min="1 0 1" max="3 1 2" thickness="0.035">
    驱动器和内存插槽的工作面朝南。各自正前方留一格空气。
  </BoxAnnotation>
  <BoxAnnotation color="#ff833e" min="0 0 0" max="1 1 1" thickness="0.035">
    工厂路由器向父网上联；对应位置在另一端时也能成型。
  </BoxAnnotation>
</GameScene>

两端恰好放一台工厂路由器和一台工厂 DHCP，可左右互换。两个能源位接受任意等级的输入仓或输出仓；示例各用一个。驱动器和内存插槽也可以交换位置，正面朝外且无遮挡。

## 第二层 · 面板与机壳

| 方位 | 西端 | 西中 | 东中 | 东端 |
|---|---|---|---|---|
| 北排 | 机壳 | 面板 | 面板 | 机壳 |
| 南排 | 机壳 | 机壳 | 机壳 | 机壳 |

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="../assets/assemblies/factory_upper.snbt" pos="0 0 0" />
  <IsometricCamera yaw="215" pitch="48" />
  <BoxAnnotation color="#ff833e" min="1 0 0" max="3 1 1" thickness="0.035">
    两块控制器面板安装在能源仓正上方。
  </BoxAnnotation>
</GameScene>

两层合计需要 **8 个机壳、2 个面板、2 个能源仓**，以及路由器、工厂 DHCP、驱动器和内存插槽各 1 个。控制器底下的 8 格都要落在同一块合法地板上。

## 启动与拆装

放下最后一块后约一秒，八块顶盖会拼成完整图案。右键任一面板打开 LoomShell。若未成型，右键面板会在聊天栏列出有问题的坐标、该放的部件或需要调整的朝向。

控制器的机器编号保存在主面板里。需要迁移工厂时，保留带编号的主面板，重建时先放它，再放另一块面板。

顶盖拼合后，在驱动器 A 槽装启动盘，在内存插槽装内存卡。接上输入仓的电源，再由所有者到面板设置密码。要保存自己的脚本，在 B 槽装数据盘。盘的区别见[存储与内存](storage.md)，登录步骤见 [LoomOS](../loom/os.md)。

两块面板共用本厂的 Loom L100。每块面板的装配需要一个 AE2 1K 合成存储器，内存插槽的装配需要一张 1K 工厂内存卡。装配用卡提供板载内存，启动时还要另插一张扩展卡。已有控制器直接获得板载硬件，无需重新合成。

## 配方

<RecipesFor id="ifn:factory_casing" />

<RecipesFor id="ifn:factory_controller_panel" />

<RecipesFor id="ifn:factory_drive" />

<RecipesFor id="ifn:memory_block" />

<RecipesFor id="ifn:memory_slot" />

<RecipesFor id="ifn:factory_dhcp" />

<RecipesFor id="ifn:factory_router_l3" />
