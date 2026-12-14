---
navigation:
  title: 无线路由器与无线网卡
  icon: ifn:wireless_router_l3
  parent: ifn:index.md
  position: 4
item_ids:
  - ifn:wireless_router_l3
  - ifn:wireless_router_l6
  - ifn:wireless_router_l9
  - ifn:wireless_router_max
  - ifn:wireless_network_card
  - ifn:wireless_range_card
  - ifn:wireless_instant_card
---

# 无线路由器与无线网卡

无线路由器通过正面的 WAN 口接入上游。接好线缆，确认它取得一个 IP 和一个频道，再选择[路由或桥接](router.md)。五个 LAN 面共用两个额外的有线接入名额。L3、L6、L9 和 MAX 分别提供 8、16、32 和 128 个无线频道。

## 接入设备

手持无线网卡右键设备即可安装。设备已有线缆时优先使用有线连接。移开线缆后，设备会寻找最近的可用接入点，接入点的覆盖范围重叠时也按距离选择。空手蹲下右键设备可取回网卡。

无线路由器的初始覆盖半径为 32 格。接入时，设备与路由器之间的直线距离向上取整，每格需要等待 2 个游戏刻。连接建立后，地址由当前模式对应的 DHCP 服务器发放。打开 DHCP 的租约页可以核对设备的 MAC 和 IP。

## 升级

右侧升级栏可以容纳两张范围升级卡，每张增加 5 格半径和 20% 的基础耗电。插入极速升级卡可免去距离产生的接入延迟。

## 配方

<Recipe id="ifn:sequence/make_wireless_router_l3" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_l6" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_l9" fallbackText="" />

<Recipe id="ifn:sequence/make_wireless_router_max" fallbackText="" />

<RecipesFor id="ifn:wireless_network_card" />

<RecipesFor id="ifn:wireless_range_card" />

<Recipe id="ifn:sequence/make_wireless_instant_card" fallbackText="" />
