---
navigation:
  title: 局域网、LAN 与 WAN
  icon: ifn:factory_router_l3
  parent: ifn:index.md
  position: 2
---

# 局域网、LAN 与 WAN

局域网（Local Area Network，LAN）是设备在本地互相通信的网络。在 IFN 里，一座集成工厂就有自己的局域网。接在工厂线缆上的机器向工厂 DHCP 单元领地址。本厂脚本用这个地址指定设备，路由器的 LAN 一侧面向这些厂内设备。

广域网（Wide Area Network，WAN）连接不同的本地网络。在工厂路由器上，标成 WAN 的一侧连接上游 ME 网。上游网给路由器分配自己的地址，主网的无线终端或另一座工厂通过这个地址联系它。

两座工厂都可以在自己的 LAN 内使用同一段地址。本地脚本要操作压印器，就在本厂终端输入 `devices`，查压印器的 LAN 地址。要从外面登录这座工厂，就用眼镜查看工厂路由器的 WAN 地址，再从[无线终端](../factory/wireless.md)登录。要自己划分地址范围，接着看[路由器与交换机](router.md)。
