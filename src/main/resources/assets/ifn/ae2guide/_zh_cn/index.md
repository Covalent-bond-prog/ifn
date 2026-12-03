---
navigation:
  title: 集成工厂网络
  icon: ifn:root_controller_unit
  position: 70
---

# 集成工厂网络

第一次搭网，从[根服务器与 IPv4](network/root-ipv4.md)开始。背包中把鼠标停在相关物品上，长按 **G** 可直接打开它的条目。改过键位时按物品提示显示的按键。

## 给主网投入第一台设备

1. [根服务器与 IPv4](network/root-ipv4.md) —— 认清主网网关、网段和设备身份。
2. [DHCP 地址池](network/dhcp.md)与[网络调配工具](network/tool.md) —— 自动发址、保留地址与手动分配。
3. [路由器与交换机](network/router.md) —— 选择分配目标，查租约和容量。
4. [玉与网络工程师眼镜](network/status.md) —— 从设备的状态查到具体故障。

## 建设车间

第一次在生存模式开工，先看[生产路线与分级配方表](factory/production.md)，按基本、赛特斯、福鲁伊克斯三级升级。

1. 铺[工厂地板](factory/floor.md)，对照分层图搭[集成工厂控制器](factory/controller.md)。
2. 接[工厂线缆](factory/lan.md)，装[数据磁盘与内存卡](factory/storage.md)，检查[能源输入和输出](factory/power.md)。
3. 通过[虚拟池](network/pool.md)共享专用设备，使用[无线访问终端](factory/wireless.md)远程登录。
4. 给[序列装配器](factory/sequence.md)分配工作面。进阶设备见[过载矩阵](factory/overload_matrix.md)与[通用级](factory/universal_assembler.md)。

## 用 LoomScript 生产第一件成品

- [第一部分 · LoomScript（LS）](loom/language.md) —— 独立运行程序、操作设备和发布订单函数。
- [第二部分 · LoomOS](loom/os.md) —— 开机、编辑、发布、查看规划和恢复订单。
- [第三部分 · 命名空间与函数拓展库](loom/libraries.md) —— 查询数值与资源，绑定机器、投料和回收。
- [实习 · 在 ME 终端下单内存卡](loom/card.md) —— 从配面一直做到成品回网。
- [实习 · 两座工厂查询库存](loom/network.md) —— 用 ping 定位设备，设置授权，通过隧道读取另一座工厂的库存。
