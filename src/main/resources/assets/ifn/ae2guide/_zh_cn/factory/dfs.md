---
navigation:
  title: 分布式文件存储服务器控制器
  icon: ifn:dfs_controller
  parent: ifn:index.md
  position: 18
item_ids:
  - ifn:dfs_controller
---

# 分布式文件存储服务器控制器

<BlockImage id="ifn:dfs_controller" scale="4" />

在同一座工厂中，两个脚本可以通过这个控制器交接简短的生产记录。原型以 `local` 模式运行，每台设备独立保存文件。两台设备上的同名文件互不影响。当前版本只支持[厂内网络](lan.md)访问，尚未实现自动复制与跨厂访问。

## 写一份交班记录

在厂区内把控制器放在已连通的工厂线缆旁。每台设备占用一个厂内频道，由 DHCP 分配地址。空手右击设备或在终端输入 `devices` 查看地址。用 root 身份执行下面的 [MPM 命令](../loom/mpm.md)，把示例地址换成刚查到的地址。

<ifn:CodeBlock label="LoomShell">

```text
dfs.status 192.168.0.7
dfs.write 192.168.0.7 /shift.txt "A 线已就绪"
dfs.list 192.168.0.7
dfs.read 192.168.0.7 /shift.txt
```

</ifn:CodeBlock>

写入命令返回文件的字节数。读取时应看到 `A 线已就绪`。用 `dfs.remove 192.168.0.7 /shift.txt` 可以删除这份记录。写入和删除都需要 root 权限。能访问本厂终端的用户都能读取文件。

## 容量与搬迁

每台设备最多保存 **32 个文件**，总容量 **16 KiB**，单个文件上限为 **4 KiB**，均按 UTF-8 文本的字节数计算。超限时原文件保持不变。路径以斜杠开头，后接 1 至 64 个字母、汉字、数字、连字符、下划线或句点。文件名不能以句点开头，区分大小写，暂不支持子目录。

输入 `mpm info dfs` 查看函数和算力开销。`dfs.capacity` 与 `dfs.used` 分别返回总容量和已用字节数。文件随方块存入世界。正常采掘后，掉落物保留文件和 `dfs.id` 显示的节点 UUID。重新放置后，请核对设备地址再运行脚本。

## 配方

<RecipesFor id="ifn:dfs_controller" />
