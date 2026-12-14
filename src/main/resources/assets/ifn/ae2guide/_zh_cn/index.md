---
navigation:
  title: 集成工厂网络
  icon: ifn:root_controller_unit
  position: 70
---

# 集成工厂网络

第一次搭网，从[根服务器与 IPv4](network/root-ipv4.md)开始。在背包里把鼠标移到物品上，长按 **G** 就能打开对应的指南条目。

## ME 网络与寻址

1. [根服务器与 IPv4](network/root-ipv4.md) —— 认清主网网关、网段和设备身份。
2. [DHCP 地址池](network/dhcp.md)与[网络调配工具](network/tool.md) —— 自动发址、保留地址与手动分配。
3. [局域网、LAN 与 WAN](network/lan-wan.md) —— 从设备所在的网络看懂路由器的两侧。
4. [路由器与交换机](network/router.md) —— 划分子网、桥接和分配频道。远处的设备可以通过[无线路由器与无线网卡](network/radio.md)接入。
5. [DNS、域与域名](network/dns.md) —— 管理域、子域与名称记录。
6. [网络工程师眼镜](network/status.md) —— 从设备的状态查到具体故障。

## 集成工厂

[基本级序列装配器](factory/sequence.md)可以在工作台制作。用它可以做出第一座工厂需要的控制器面板、驱动器和内存插槽，也能造一台赛特斯级序列装配器。福鲁伊克斯级序列装配器由赛特斯级制造。每台装配器能做哪些零件，见[序列装配配方表](factory/production.md)。

1. 铺[工厂地板](factory/floor.md)，对照分层图搭[集成工厂控制器](factory/controller.md)。
2. 接[工厂线缆](factory/lan.md)，装[工厂数据存储元件与内存卡](factory/storage.md)，检查[能源输入和输出](factory/power.md)。
3. 通过[虚拟池](network/pool.md)共享专用设备，使用[无线访问终端](factory/wireless.md)远程登录。
4. 给[序列装配器](factory/sequence.md)分配工作面。

## LoomOS 与 LoomScript

- [LoomScript 语言](loom/language.md)讲变量、函数、对象与内存，以及脚本怎样访问设备。
- [LoomOS 与 LoomShell](loom/os.md)讲第一次登录、文件与目录、编辑器、作业和订单管理。
- [命名空间与函数拓展库](loom/libraries.md)可以按用途查函数，包括物品、流体与化学品的搬运、序列装配。
- [MPM 与包管理器](loom/mpm.md)讲怎样查找本机可用的工具和脚本库。
- [将工厂工序发布给 ME](loom/card.md)讲一笔合成订单从声明原料到交付实物的经过，并附内存卡的完整脚本。
- [跨厂通信](loom/network.md)讲服务与方法的区别、哪一端设置授权，以及脚本怎样通过会话和隧道取得回复。
