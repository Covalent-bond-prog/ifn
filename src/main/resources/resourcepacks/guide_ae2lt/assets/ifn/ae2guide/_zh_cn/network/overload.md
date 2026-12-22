---
navigation:
  title: 过载无线网络
  icon: ifn:wireless_router_overload
  parent: ifn:index.md
  position: 15
item_ids:
  - ifn:wireless_router_overload
  - ifn:lightning_channel_card
  - ifn:overload_root
  - ifn:overload_terminal
---

# 过载无线网络

装有闪电科技时，给无线路由器插上闪电频道卡，在面板填写频道编号并点“设频”。路由器只接受范围内绑定到这个频道的闪电设备。这些设备可以省去无线网卡。取下频道卡后，路由器恢复按网卡接入。

过载无线路由器能覆盖所在维度，提供 128 个无线频道，内置 DHCP。它的 WAN 口也需要有线连接。

## 过载无线根服务器

只能在[过载序列装配矩阵](../factory/overload_matrix.md)内制造这个控制单元。**完成组装时整个矩阵都会爆炸**，成品会掉在核心原来的位置。请在最后一步之前取回需要保留的升级卡。

将控制单元紧贴过载无线控制器或高级过载无线控制器，接上电源。右键打开 DHCP，空手蹲下右键打开 DNS。它可以跨维度连接装有无线网卡的设备，为接入的 ME 设备供电，并汇集相连网络内各个池化控制器的算力。对于已分配 IP、在线且开放无方向 FE 输入的设备，根服务器每半秒从主网取电，按 AE 与 FE 的换算比例补充设备存电。

## 域管理

在主网上接入过载集成工厂控制终端，正常右键会打开 AE 风格的 ME 存储终端。使用根服务器所有者账户登录后，点击左侧切换按钮进入 LoomShell。输入 `ls /net` 查看在线工厂，以路由器的 IP 作为共享目录名。输入 `cd /net/<IP>` 进入一座工厂，提示符会显示当前工厂地址。此时 `/` 是该厂系统盘，`/data` 是数据盘。可以用 `ls`、`cat`、`nano` 和 `run` 管理文件和脚本。用 `cd /net` 回到共享列表。蹲下右键终端可以直接进入 LoomShell。

## 配方

<Recipe id="ifn:sequence/make_wireless_router_overload" fallbackText="" />

<Recipe id="ifn:sequence/make_lightning_channel_card" fallbackText="" />

<Recipe id="ifn:sequence/make_overload_root" fallbackText="" />

<Recipe id="ifn:sequence/make_overload_terminal" fallbackText="" />
