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

## 把第一台外设接上线

1. 在作业范围内，把一段工厂线缆贴到地板或控制器。线段可沿六个方向延伸，并在相邻面分叉。机器可以贴在线段末端或侧面。
2. 接头的几何形状说明相邻方块可连接。整条线至少要有一处锚定，再检查设备的有效接入面、供电与厂内 DHCP。
3. 打开面板输入 `devices`。找到设备及厂内 IP，再试 `inspect 192.168.0.7 east`，把示例地址换成设备表里的实际值。
4. 如果查询不到物品槽，逐一核对机器自己的面配置和世界方向。若 `devices` 查不到机器，先从线缆、范围和寻址入手。

控制器提供 **1024 个厂内频道**。过载矩阵的 27 块各占频道，脚本只绑定核心的一个地址。工厂路由器的转发槽按 L3/L6/L9/MAX 分别为 **8/16/32/128**。厂内脚本能绑定健康的本地端点；能否转发到父网还取决于上行。

需要借用 Neo ECO 算力时，给 ECO 子系统单独使用[池化连接器](../network/pool.md)。将连接器绑定主网的池头，在本厂执行 `compute` 核对来源和供给。
