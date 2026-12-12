---
navigation:
  title: 工厂无线访问终端
  icon: ifn:wireless_terminal
  parent: ifn:index.md
  position: 17
item_ids:
  - ifn:wireless_terminal
---

# 工厂无线访问终端

<ItemImage id="ifn:wireless_terminal" scale="4" />

无线终端随玩家移动，脚本和磁盘文件留在工厂里。终端有自己的地址、1 KiB 内存和 1 KiB 存储。通过 SSH 登录后，屏幕上的提示符会显示所连接的工厂。此时输入的命令由那座工厂执行。

## 绑定网络和登录

先在成型工厂的本地面板由所有者输入 `passwd`，在单独的密码提示处设置 root 密码。戴上[工程师眼镜](../network/status.md)查看工厂路由器，记下它在上游 ME 网的 **WAN 地址**。各厂内部的控制器都用 `192.168.0.1`，从外面登录时要用能区分各厂的 WAN 地址。若主网有 [DNS 记录](../network/dns.md)指向它，也可以用域名。

将充过电的终端放入主网[无线访问点](ae2:items-blocks-machines/wireless_access_point.md)的绑定槽，或手持终端蹲下右键访问点。在覆盖范围内打开终端，检查它是否从主网 DHCP 领到了移动地址。输入 `ping <路由器WAN地址或域名>` 检查能否联系工厂，再输入 `ssh root@<路由器WAN地址或域名>`。尖括号内换成自己的地址或名称。等密码提示出现后再输密码。登录后用 `pwd` 查看远端工作目录。

关上终端再打开可以继续当前登录；输入 `exit` 或退出游戏会结束 SSH 会话。收不到应答时先查终端电量、无线覆盖与上游租约；能 ping 通却无法登录时，再去本地面板核对 root 是否已经设置密码。

## 量子桥卡

主手拿终端，副手拿量子桥卡，蹲下对普通方块使用，将卡装入终端。用同样的操作装入成对纠缠态奇点中的一个，把另一个放进绑定主网上已成型、有电的量子桥。这样终端就能在无线覆盖范围以外连接原来的网络。副手留空并重复操作，可以依次取回奇点和卡。

## 配方

<RecipesFor id="ifn:wireless_terminal" />
