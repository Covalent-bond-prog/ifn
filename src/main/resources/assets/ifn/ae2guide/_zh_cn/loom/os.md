---
navigation:
  title: LoomOS
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 21
---

# LoomOS

## 从面板启动

把 A 启动盘、B 数据盘装进驱动器，将内存卡放入内存插槽。右键成型控制器面板打开 LoomShell。第一次由所有者输入 `passwd`，再按提示单独输入新密码。用 `help` 查看命令。用 Tab 补全命令和已知路径，上方向键可取回上一条命令。

## 看懂命令提示符

输入框上方显示玩家名、登录位置和当前目录。例如，`Alex(root)@local:/data $` 表示 Alex 正以工厂所有者身份在本机的 `/data` 目录操作。其他本地玩家显示自己的名字。无线终端待连接时显示 `Alex@wireless $`，SSH 登录后，`local` 的位置会显示目标路由器的 IP。每条命令回显都保留提交时的提示符，密码单独输入并隐藏。

在输入框键入命令后按 **Enter** 执行。命令名忽略大小写，`LS` 和 `ls` 都可以列目录。文件名、LoomScript 标识符及登录密码保留大小写。

用 `cd /data` 进入数据盘，`pwd` 查看当前位置，`ls` 列出当前目录。此时 `nano card.loom` 编辑的是 `/data/card.loom`。用 `cd ..` 返回上一级，或用 `cd /` 返回根目录。每个玩家独立切换目录，同一次 SSH 登录中重新打开无线终端会回到上次的目录。

| 路径 | 用途与检查方法 |
| --- | --- |
| `/os/kernel`、`/os/rc.loom` | 启动盘上的内核说明与启动脚本源文件。使用 `cat /os/kernel` 检查 A 盘。 |
| `/os/etc` | `compute.json` 保存算力选择，另有 DHCP 和路由配置文件。用 `ls /os/etc` 看文件名。 |
| `/os/lib`、`/os/help` | 随系统提供的示例和帮助。`cat /os/lib/sequence.loom` 可读完整工序。 |
| `/data` | B 盘的根目录。在这里保存自编脚本。提示 B 卷缺失时，检查驱动器中的第二块盘。 |
| `/tmp`、`/jobs` | 系统目录。实时订单请用 `orders` 查看。 |

## 编写、保存与发布

独立脚本使用 `run <路径>`。例如 `run /os/lib/hello.ls` 启动后，`ps` 查看作业列表，`ps 1` 查看 1 号作业的输出。`top` 每秒刷新，输入 `q` 或按 Ctrl+C 退出。`kill 1` 停止相应作业。`deps <路径>` 列出脚本和引用库的依赖关系。关闭终端后作业继续运行，工厂卸载或服务器重启时停止。

1. 输入 `nano /data/test.loom`，录入[第一部分](language.md)的完整程序。编辑器区分字符串、数字和关键字，Tab 可补全库名、函数和物品 ID。
2. 按 **Ctrl+S**，确认保存成功，再按 **Ctrl+X** 退出编辑器。用 `cat /data/test.loom` 检查保存内容。
3. 输入 `run /data/test.loom publish`。编译失败时按行号改正；修订已发布脚本后，要再次运行发布。也可直接试 `run /os/lib/sequence.loom publish`。两份脚本演示同一目标，请选择一份发布。
4. 输入 `plan minecraft:lightning_rod 1` 看规划。去 ME 终端请求一件并确认，再用 `orders` 查看进度。`unpublish /data/test.loom` 撤下该文件的新订单入口。

## 运行、诊断与恢复

- `compute` 显示算力来源。默认顺序是主网池、Neo ECO 计算子系统、量子计算机、原版合成 CPU。`nano /os/etc/compute.json` 可调整 `priority` 中的 `pool`、`neoeco`、`quantum`、`ae2`。`fallback` 为 false 时只尝试第一项。
- `resources quartz` 在主网库存搜索 quartz；`devices` 列本厂设备，`inspect IP east` 检查具体机器的东面。用 `dmesg` 回看最近的会话消息，`cancel` 可取消交互式等待或规划。
- `orders` 给出当前订单 UUID 与工厂缓冲。缺成品时先查机器输出面；若回调成功，可手持匹配的成品用 `deliver UUID` 补交。`recover UUID` 终止本厂该单并取回仍在工厂缓冲里的实物，机器里已经收到的原料需要到机器处检查。
- 要远程操作，见[无线终端](../factory/wireless.md)。能源命令和示例见[能源仓](../factory/power.md)。

## 键盘操作

命令栏为空时右侧是快捷命令；输入 `c` 可看到 `cancel`、`cat`、`cd` 和 `compute` 及其含义。点击候选或按 **Alt+对应数字** 将内容填入光标位置，检查后按 **Enter** 执行。**Tab** 接受当前候选。**Ctrl+空格** 展开补全，用上下键选择，再按 **Enter** 接受。在小窗口也可以这样选词。nano 会根据当前标识符、脚本声明和已导入的库提供补全。

**Ctrl+F** 搜索终端输出或当前文档，**Enter / Shift+Enter** 跳到下一处或上一处，查到末尾会回到开头。**Ctrl+H** 替换当前命令或文档内的文字。输入查找词后按 **Tab** 切到替换框，**Enter** 每次替换一处，留空可删除匹配文字。**Esc** 关闭查找栏。

命令栏和 nano 都支持 **Ctrl+A** 全选、**Ctrl+C** 复制选区、**Ctrl+V** 粘贴。nano 中选中文字后 **Ctrl+X** 剪切，无选区时 **Ctrl+X** 退出。按 **Ctrl+S** 保存文件。终端命令栏无选区时 **Ctrl+C** 取消当前请求。

## 恢复会话页

关闭本地 LoomShell 或切换终端页后，再打开同一台工厂，会回到自己的工作目录，保留终端输出、上一条命令、输入草稿和滚动位置。正在编辑的 nano 文件也会恢复草稿和光标。会话页随世界保存，重新进入游戏后仍可继续。草稿需按 **Ctrl+S** 才会写入工厂磁盘；换盘或其他终端修改文件后，保存时会检查原文件。

SSH 会话页随本次登录保留。关闭无线终端后可以继续，输入 `exit` 或退出游戏即结束。关闭口令输入框会取消本次口令输入。
