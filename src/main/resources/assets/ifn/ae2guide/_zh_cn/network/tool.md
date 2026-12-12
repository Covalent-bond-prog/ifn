---
navigation:
  title: 网络调配工具
  icon: ifn:network_tool
  parent: ifn:index.md
  position: 4
item_ids:
  - ifn:network_tool
  - ifn:ip_configurator
---

# 网络调配工具

<ItemImage id="ifn:network_tool" scale="4" />

网络调配工具可记录待分配的地址、选择分配者，并把地址写给目标设备。工具记住的地址只有成功登记成租约后，设备才能使用。

## 手动登记

1. 手持**网络调配工具**，蹲下右键根服务器，填写要分给目标机器的 IPv4 地址。查看分配者的网段，选一个未被占用的主机地址。网关、网络地址和广播地址留给网段本身使用。
2. 要由路由器或交换机登记时，先在根服务器输入属于那台路由器或交换机所管网段的地址，再蹲下右键目标路由器或交换机，将它记入工具。
3. 继续拿着同一把工具，**蹲下右键目标设备**。聊天消息会显示 IP、MAC 与分配者。普通右键可以照常打开机器。
4. 打开对应租约表核对记录，再用眼镜查看设备。地址不在分配者的网段、同一地址已被使用，或表已满都会导致分配失败。

物品栏中的**集成工厂地址配置器**是另一件物品。手动登记租约时要拿图标和名称均为“网络调配工具”的那一件。频繁移动设备时，也可以按 MAC 在[DHCP](dhcp.md)中保留地址。

## 配方

<RecipesFor id="ifn:ip_configurator" />

<RecipesFor id="ifn:network_tool" />
