---
navigation:
  title: 路由器与交换机
  icon: ifn:network_router_l3
  parent: ifn:index.md
  position: 2
item_ids:
  - ifn:network_router_l3
  - ifn:network_router_l6
  - ifn:network_router_l9
  - ifn:network_router_max
  - ifn:network_switch
---

# 路由器与交换机

网络路由器管理一张独立的 /16 租约表。将它接入供电的 ME 网，打开界面，查看网段、已分配数量与容量。用“领取网段”可从 `10.1.0.0/16` 起选未使用的网段；手动设置后，在给设备发地址前再次确认前两段。

| 路由器 | 可登记的设备 |
| --- | --- |
| L3 | 8 |
| L6 | 16 |
| L9 | 32 |
| MAX | 128 |

例如路由器显示 `10.1.0.0/16` 时，可用[网络调配工具](tool.md)准备 `10.1.0.20`，选择这台路由器，再把地址写给下游设备。打开租约表，核对地址和 MAC。删除一行将释放该租约。设备若仍符合 DHCP 规则，可以在下一轮重新领址。

交换机可以作为分配目标，保存最多 32 条租约。工厂机壳内的**工厂路由器**属于另一组设备，它占据[控制器](../factory/controller.md)的固定位置，承担厂区通往父网的转发。
