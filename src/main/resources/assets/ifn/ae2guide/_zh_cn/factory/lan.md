---
navigation:
  title: 工厂线缆与厂内寻址
  icon: ifn:factory_cable
  parent: ifn:index.md
  position: 12
item_ids:
  - ifn:factory_cable
  - ifn:factory_cable_orange
  - ifn:factory_cable_magenta
  - ifn:factory_cable_light_blue
  - ifn:factory_cable_yellow
  - ifn:factory_cable_lime
  - ifn:factory_cable_pink
  - ifn:factory_cable_gray
  - ifn:factory_cable_light_gray
  - ifn:factory_cable_cyan
  - ifn:factory_cable_purple
  - ifn:factory_cable_blue
  - ifn:factory_cable_brown
  - ifn:factory_cable_green
  - ifn:factory_cable_red
  - ifn:factory_cable_black
---

# 工厂线缆与厂内寻址

先搭好[地板](floor.md)和[控制器](controller.md)。地板划定厂区，工厂线缆把机器接入厂内总线。工厂路由器的 WAN 口通向父网，厂内外设走 LAN。十六种线色可用来标记工段，异色工厂线缆也会互连。

## 从线缆接头找到设备

1. 在作业范围内，把一段工厂线缆贴到地板或控制器。线段可沿六个方向延伸，并在相邻面分叉。机器可以贴在线段末端或侧面。
2. 接头的几何形状说明相邻方块可连接。整条线至少要有一处锚定，再检查设备的有效接入面、供电与厂内 DHCP。
3. 打开面板输入 `devices`。找到设备及厂内 IP，用 `inspect <厂内IP> <方向>` 读取这台机器在指定面开放的槽位或其他能力。方向按世界坐标填写。
4. 如果查询不到物品槽，逐一核对机器自己的面配置和世界方向。若 `devices` 查不到机器，先从线缆、范围和寻址入手。

## 厂内频道、地址和上行槽

每座工厂都有自己的 `192.168.0.0/24`。控制器用 `.1`，驱动器用 `.2`，内存插槽用 `.3`，工厂 DHCP 用 `.4`，输入仓和输出仓的固定地址分别为 `.5`、`.6`。外设默认从 `.7` 开始领址。即使两家工厂各有一台地址以 `.7` 结尾的机器，在本地脚本中选中的也是本厂的那一台。跨厂通信先找[对方的 WAN 接口](../loom/network.md)。

控制器提供 **1024 个厂内频道**。工厂路由器的转发槽按 L3/L6/L9/MAX 分别为 **8/16/32/128**。厂内脚本能绑定健康的本地端点；能否转发到父网还取决于上行。

[弱电室](workshops.md)的交换机可以扩展路由容量。原有默认地址池用尽后，工厂按路由规模从 `172.16.0.0/24` 起追加私有地址段。已自定义的地址池不会被自动扩大。附属网线可以沿开放的面接入工厂，网络源可以为架空的线路提供接入点。连接变化通常在 20 刻内生效。

需要借用 Neo ECO 算力时，给 ECO 子系统单独使用[池化连接器](../network/pool.md)。将连接器绑定主网的池头，在本厂执行 `compute` 核对来源和供给。

上行槽分给已有地址的成员，作为网关的控制器自身不占槽。当设备已有厂内 IP 却显示“缺少上行”时，先查路由器的 WAN 连接和已用转发槽。扩大 DHCP 地址池只能增加可发地址的范围。

## 工厂线缆的配方

下图是白色线缆。制作其他颜色时，换用对应颜色的 ME包层线缆。

<RecipesFor id="ifn:factory_cable" />
