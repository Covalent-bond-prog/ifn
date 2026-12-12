---
navigation:
  title: 路由器与交换机
  icon: ifn:network_router_l3
  parent: ifn:index.md
  position: 3
item_ids:
  - ifn:network_router_l3
  - ifn:network_router_l6
  - ifn:network_router_l9
  - ifn:network_router_max
  - ifn:network_switch
---

# 路由器与交换机

网络路由器按配置的网段管理独立的租约表，默认前缀为 /16。将它接入供电的 ME 网，打开界面，查看网段、已分配数量与容量。点路由器配置界面的“领取网段”，可从 `10.1.0.0/16` 起选未使用的网段；手动设置后，按配置的掩码确认地址是否属于该网段。

| 路由器 | 可登记的设备 |
| --- | --- |
| L3 | 8 |
| L6 | 16 |
| L9 | 32 |
| MAX | 128 |

要在路由器的网段登记地址，用[网络调配工具](tool.md)准备该网段内的空闲主机地址，选择这台路由器作为分配者，再写给目标设备。打开租约表，核对地址和 MAC。删除一行将释放该租约。设备若仍符合 DHCP 规则，可以在下一轮重新领址。

交换机可以作为分配目标，保存最多 32 条租约。工厂机壳内的**工厂路由器**属于另一组设备，它占据[控制器](../factory/controller.md)的固定位置，承担厂区通往父网的转发。

## 自定义子网掩码

在“网段”填网络地址，在“子网掩码”填对应的点分十进制掩码。也可以把带斜线前缀的网络地址粘贴到网段栏，一次填好两项。网络地址、网关和广播地址由该前缀决定，计算方法见 [IPv4](root-ipv4.md#网络前缀和主机位)。先释放现有租约，再保存新网段。路由器支持 /1 至 /30 的广播子网；自动领取仍为 /16。主网默认为 `10.0.0.0/16`，因此 `10.0.1.0` 和 `10.0.1.255` 都可分给设备。厂内 `192.168.0.0/24` 的最后一个地址是广播地址。

## 配方

<RecipesFor id="ifn:network_switch" />

<RecipesFor id="ifn:network_router_l3" />

<RecipesFor id="ifn:network_router_l6" />

<RecipesFor id="ifn:network_router_l9" />

<RecipesFor id="ifn:network_router_max" />
