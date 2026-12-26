---
navigation:
  title: LoomOS
  icon: ifn:factory_controller_panel
  parent: ifn:index.md
  position: 21
---

# LoomOS

LoomOS 运行在[集成工厂控制器](../factory/controller.md)上。你在本地面板或无线终端看到的命令界面叫 LoomShell。想看设备、打开文件或查看作业时，在命令栏输入命令；要写一段会反复执行的加工逻辑，则用 nano 或 vim 将它保存成脚本，再交给系统运行。

## 从面板启动

给能源输入仓接入 FE，驱动器 A 槽装入启动盘，内存插槽至少加装一张 1K 工厂内存卡。B 槽数据盘按需安装。右键成型控制器面板打开 LoomShell。第一次由所有者输入 `passwd`，再按提示单独输入新密码。用 `help` 查看命令。用 Tab 补全命令和已知路径，上方向键可取回上一条命令。

## 编译与执行

用 `kernel` 确认内核到了 `READY`。先输入 `check /os/lib/hello.ls`，再以 root 身份运行 `lsc /os/lib/hello.ls -o /bin/hello.exl`。用 `ps` 查看编译作业。完成后输入 `hello` 或 `run /bin/hello`，示例会输出 `12`。系统依次在 `/os/bin` 和 `/bin` 查找已安装的命令。自己的脚本可以存到 `/home`。

K0 直接运行 LS 源码时每条用户指令收 2 CU，EXL 收 1 CU。加载、内核和设备另行收费。依赖动态对象或 RPC 回调的脚本可以用 `legacy`。`.js` 和 `.sfm` 文件用 `run` 或对应的 `js`、`sfm` 命令启动。用 `pause 3`、`resume 3` 控制 3 号作业，用 `send 3 hello` 回答它的输入请求。

## 管理服务

`service list` 显示运行状态和自启设置。所有者用 `service enable line /home/line.sfm` 注册自启脚本，输入 `service start line` 立即启动。`restart` 重启，`stop` 停止，`disable` 取消自启，`remove` 注销并保留文件。自启绑定工厂、启动盘和所有者。冷启动时从脚本开头执行。

`network`、`storage` 和 `sshd` 默认启动。停止存储服务会让 B 盘和文件服务离线。要共享页面，先保存 `/home/index.html`，执行 `service start httpd`，再输入 `request localhost httpd get /`。需要共享仓库历史或节点文件时才启动 `gitd` 或 `dfsd`。这些只读服务使用游戏内网络。跨厂访问须在接收方执行 `firewall allow <调用工厂UUID> httpd 1 get`，撤销时用 `firewall deny` 和相同参数。

## 启动自检与最小维护模式

两块面板共用一颗 Loom L100。它给本厂提供 **2 CU/t**，只供本厂的脚本、ME 订单和交互调用使用。外部算力按策略选取后叠加。断开算力池时仍能进行本地计算，依赖网络的操作需要等网络恢复。用 `cpuinfo` 看总量，用 `compute` 查来源与占用。

有电但不能启动时，终端顶部显示**最小维护模式**，提示符以 `[ROM]` 开头。输入 `help` 查看当前可用命令。可以执行 `meminfo`、`devices`、`ping` 和只读的 `power`。按原有权限用 `ls`、`tree`、`df`、`cat` 查看已挂载的卷，用 `more` 翻页。此时不能改文件、启动脚本或发布样板。修好后自动重试，`reboot` 可手动重新检测。

| 代码 | 处理方法 |
| --- | --- |
| IFN-1001 | 已停机。用 `power` 查待机耗电，检查 FE 输入仓。 |
| IFN-1101 | 板载 1 KiB，启动至少需要 2 KiB。加装内存卡。 |
| IFN-1201 | 缺启动盘。将工厂磁盘装入第一格 A。 |
| IFN-1202 至 1204 | 检查卷文件、内核说明或重复磁盘标识。先备份再恢复。 |
| IFN-1303 | 仅板载算力可用。检查池位、频道和优先级。 |

输入 `err IFN-1101` 或 `err 1101` 查询处理方法，单独输入 `err` 列出全部代码。缩减内存时先保留能放下的较早作业。停机或进入维护模式会停止独立作业，修好后需手动重跑。已接收的 ME 订单暂停并保留缓冲，装回原盘、补足内存和供电并接回原网络后继续。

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

## 文件和目录

先输入 `tree -L 2 /` 查看两层目录。用 root 身份逐行执行下面的命令，给一条产线建立工作目录。最后一行需要 B 盘和运行中的 `storage` 服务。

~~~text
mkdir -p /home/line/src
cp /os/lib/hello.ls /home/line/src/main.ls
tree -ah /home/line
find /home -name '*.ls' -type f
cp -r /home/line /data/backup
~~~

`ls -lah` 列出隐藏项、大小和修改时间，`ls -R` 递归列出路径。`tree -d` 只显示目录，`-f` 显示完整路径。`find` 的 `-name` 按文件名匹配，`*` 代表任意长度的文字，`?` 代表一个字符。`-type d` 只找目录。输出较长时输入 `more` 翻页，换命令即结束翻页。`clear` 清空屏幕。

用 `file` 按扩展名判断类型，`stat` 查看字节数和 UTC 修改时间。旧文件和只读资源没有记录时间时显示 `-`。`df -h` 显示磁盘实际用量、预留和剩余空间。`du -h /home` 统计这一目录下文件的 UTF-8 字节数。`du /` 包含系统内置文件，跳过 B 盘。

修改文件需要 root。路径有空格时用引号括起来。`touch` 新建空文件或更新修改时间，`mv` 移动或改名。`cp` 和 `mv` 遇到已有目录时把源放进该目录，目标重名时会停止。跨盘移动先写目标，再删除源。中途断电可能留下两份。`rmdir` 只删空目录，`rm` 删除文件。**`rm -r` 会直接删除整个目录及其内容。**

**升级前请备份存档。** 只读浏览会保留旧盘格式。每张盘首次成功写入后使用 LFS2，能保存空目录和修改时间。只支持 LFS1 的旧版无法读取升级后的盘。

## 文本编码与换行

工厂磁盘的文件正文和文本管道使用 UTF-8。写入时不会自动添加 BOM，也不会猜测 GBK 或 UTF-16。`.ls`、`.js`、`.sfm` 和 `.sh` 的解析器接受 LF、CRLF 和单独的 CR，忽略文件开头的一个 UTF-8 BOM。解析不会改写源文件。加载用户 EXL 时也允许一个开头的 BOM 和一个末尾换行，Base64 正文仍须保持单行。

`cat.exl`、`std/fs.read` 和 `std/process.write` 保留普通文本中的 BOM、空行、原换行符和末行是否换行。`>>` 直接接在原文后，不自动补分隔符。若想接在同一行，可用 `echo -n "完成" >> 日志`。无效的 UTF-8 字节或不完整的 Unicode 字符会触发 `E_ENCODING`。请检查输入或从备份恢复，写入失败时原文件会保留。

Nano 和 Vim 在编辑时统一显示换行。未改动就保存会保留原文。修改后保存优先沿用 CRLF，其次是 CR，其余使用 LF。编辑上限为 12,000 个 UTF-16 代码单元，磁盘文件上限为 16 KiB。恢复换行后超限时会保留草稿，请缩短内容再保存。

## 筛选和保存终端输出

用 `which tree` 查看命令来源，`which hello` 查找已安装的 `hello.exl`。下面的命令在工作目录内创建一份日志，记录两次报警，再统计每种报警出现的次数。

~~~text
mkdir -p /home/line
echo "WARN input empty" > /home/line/shift.log
echo "WARN input empty" >> /home/line/shift.log
grep WARN /home/line/shift.log | sort | uniq -c
find /home -type f -name '*.ls' | wc -l
devices | head -n 5
~~~

`>` 只新建文件，目标已存在会返回 `E_EXIST`。`>>` 在文件末尾追加，目标不存在时会创建。写入需要 root，不能写入 `/os`、`.exl` 或 `.lvm`。`echo` 默认换行，用 `-n` 省略换行。路径或文字中有空格、`|` 或 `>` 时请用引号括起来。

`grep` 按原文匹配，`-i` 忽略大小写，`-n` 显示行号，`-v` 反选，`-c` 统计匹配行。`head` 和 `tail` 默认显示开头或末尾 10 行。`wc -l` 数换行符，`-w` 数单词，`-m` 数字符，`-c` 数 UTF-8 字节。`sort -r` 倒序，`sort -u` 排序去重，`uniq` 合并相邻重复行。

文件查询命令、`cat`、`echo`、`which`、`pwd`、`ps`、`devices`、`orders`、`dmesg` 和 `kernel` 可以把输出交给上述六个文本工具。管道最多接七个筛选步骤。`ls` 在管道中每行列一项。纯内置命令之间的文本超过 65,536 个 UTF-16 代码单元会返回 `E_OUTPUT_LIMIT`，请缩小查询范围。单文件上限为 16 KiB。维护模式下禁用管道和重定向。

## 用 LoomScript 修改系统工具

LoomUtils 提供八个 LS 工具。交互终端保留 `cat`、`grep`、`sort`、`uniq`、`head`、`tail`、`wc` 和 `tree` 的内置快捷命令。输入 `head.exl`、`run head` 或 `run /os/bin/head.exl` 会启动 K0 进程。`run head` 优先查找当前目录，下列示例使用带后缀的命令名查找安装好的工具。

~~~text
ls /os/src/loomutils
which head.exl
cat /os/help/start.txt | head.exl -n 5 | wc.exl -l
tree.exl -L 1 /os/src/loomutils
~~~

第三条命令的结果是 `5`。**整条管道共用一个作业号**。用终端返回的编号执行 `ps 3` 或 `kill 3`，把 `3` 换成实际编号。关掉本地终端后作业继续运行。`head.exl` 和 `tail.exl` 默认取 10 行，`-n` 可指定行数。`wc.exl` 支持 `-lwcm`。这三个工具有文件参数时读取文件，省略文件时读取管道。`tree.exl` 默认列出当前目录，支持 `-a`、`-d`、`-f` 和 `-L 0` 到 `-L 16`，默认最多 16 层。

试试 `cat.exl /os/lib/hello.ls | grep.exl -F vm | sort.exl | uniq.exl -c`。这条管道只统计包含 `vm` 的代码行。新工具都能读管道，也能用 `-` 指定管道输入。

- `cat.exl [-n] [文件…]` 按顺序拼接多个文件，`-n` 连续编号。
- `grep.exl [-invcF] 文字 [文件]` 按原文匹配，`-i` 只忽略 ASCII 英文字母的大小写。`-n` 显示行号，`-v` 反选，`-c` 计数。搜索以短横线开头的文字时用 `grep.exl -F -- "-n" 文件`。命中返回 0，无匹配返回 1，参数错误返回 2。
- `sort.exl [-ru] [文件]` 按行排序，`-r` 倒序，`-u` 去重。`uniq.exl [-c] [文件]` 合并相邻重复行，`-c` 在行首显示次数。要统计所有重复行，先排序。
- `grep.exl`、`sort.exl` 和 `uniq.exl` 把 LF、CRLF 和 CR 都当作行尾，输出的每行以 LF 结束。需要保留原文时用不带 `-n` 的 `cat.exl`。

系统源码和随附的 EXL 只读。以 root 身份复制源码，把 `let count = 10;` 改成 `let count = 3;`，保存并退出编辑器后执行编译命令。

~~~text
cp /os/src/loomutils/head.ls /home/myhead.ls
vim /home/myhead.ls
lsc /home/myhead.ls -o /bin/myhead.exl
~~~

等编译作业显示 `DONE K0` 后，执行 `cat /os/help/start.txt | myhead`。查看这个新作业的输出，会看到 `help`、`cpuinfo` 和 `meminfo` 三行。要自己写筛选程序，可以从下面这个保留空行和末尾换行的例子开始。

~~~ls
import "std/process" as proc;
proc.write(proc.stdin());
return 0;
~~~

`stdin()` 每次返回本段完整输入，没有输入时返回空串。`write(text)` 原样输出，`print` 会加换行。`resolve(path)` 按启动目录生成绝对路径，可传给 `std/fs`。交互式 `readLine()` 仍由 `send` 提供输入。

程序管道按顺序运行，上游成功退出后才把文本交给下一段。每段输入和输出各不超过 16 KiB，实际容量还受作业内存限制。发生 `E_NO_MEMORY` 或 `E_OUTPUT_LIMIT` 时，请缩小输入或增加内存。使用 K0 原生程序，避免依赖 `legacy` 回退。只有整条管道以退出码 0 完成，终端才会写入 `>` 或 `>>` 的目标。目标内容或磁盘身份发生变化时，写入会被拒绝。程序自己执行的写盘或机器操作依然生效。

## 用 .sh 批量执行命令

`.sh` 只在游戏内的 LoomShell 中执行，文件路径都指向工厂磁盘。先试试系统自带的脚本。逐条执行下面的命令，用 `ps <作业号>` 查看每次结果。

~~~text
check /os/lib/tools.sh
sh /os/lib/tools.sh
run /os/lib/tools.sh grep
~~~

`check` 只检查脚本语法，命令和文件到运行时才会查找。第二条命令统计工具源码，默认输出 `8`。第三条把 `grep` 作为第一个参数，输出 `grep.ls`。用 `cat /os/lib/tools.sh` 可以查看脚本。

~~~text
cd /os/src/loomutils || exit 2
if test -z "$1"; then
    ls | wc -l
else
    ls | grep -F -- "$1"
fi
~~~

`cd` 只改变脚本自己的工作目录。每行写一条命令或管道，`#` 在新词开头引入注释。`&&` 在前一条成功时继续，`||` 在失败时继续。每条管道会等前一段成功退出再启动下一段。脚本中的 `cat`、`grep`、`sort`、`uniq`、`head`、`tail`、`wc` 和 `tree` 都运行已安装的 EXL。

`$0` 是脚本路径，`$1` 到 `$9` 是位置参数，缺少时为空串。`$#` 是参数个数，`$?` 是上条命令的退出码。双引号内可用参数和 `$PATH` 等环境变量，单引号保留原文。`test -f 路径` 判断文件，`-d` 判断目录，`-e` 判断是否存在，`-z` 和 `-n` 判断空串与非空串。字符串可用 `=` 或 `!=` 比较。

无匹配等普通失败可用 `if` 或 `||` 处理。`exit 0` 表示成功，`exit 1` 到 `exit 255` 表示失败。省略退出码时沿用上条状态。写盘仍须 root，权限不足、换盘或内核故障会终止作业。停止作业会保留此前已经写入的文件。

脚本及其子命令共用一个 PID，用 `pause`、`resume` 和 `kill` 控制。脚本、参数和累计输出共享作业内存，累计输出最多 16 KiB。每条管道最多 8 段，`if` 最多嵌套 16 层，命令和分支跳转合计最多 256 条。`E_SH_SYNTAX line N` 表示第 N 行附近的语法有误。请把管道和重定向写在脚本内部。暂不支持嵌套调用 `.sh`、循环、后台命令或 `legacy`。

## 给程序传参

在交互终端中，单独写 `$NAME` 会展开变量。`run` 和 `sh` 会把变量值作为一个参数传递，值里的空格、引号、`|` 和 `>` 都保留。要传递字面量 `$NAME`，用单引号括起来。脚本里还可以在双引号内展开变量。

把下面的代码保存到 `/home/line.ls`。执行 `run /home/line.ls "A 线"` 后用 `ps` 查看输出。也可以用 `lsc /home/line.ls -o /bin/line.exl` 编译，完成后直接输入 `line "A 线"`。

~~~ls
import "std/process" as proc;
print proc.cwd();
if (proc.argc() > 1) { print proc.argv(1); }
~~~

`argc()` 包含程序本身，`argv(0)` 返回程序的绝对路径。`argv(1)` 起是用户参数，越界返回 `E_OOB`。`cwd()` 保留启动时的工作目录，之后在终端执行 `cd` 不影响运行中的进程。`std/fs` 仍使用绝对路径。

`run 文件 publish` 保留发布样板的用法。要把 `publish` 作为普通参数，请输入 `run /home/line.ls -- publish`。已有文件名包含空格时，建议用引号括住整个路径。`""` 表示空参数。JS 可以调用 `mpm.call("std/process.argv", 1)`。

## 编写、保存与发布

独立脚本使用 `run <路径>`。例如 `run /os/lib/hello.ls` 启动后，`ps` 查看作业列表，`ps 1` 查看 1 号作业的输出。`top` 每秒刷新，输入 `q` 或按 Ctrl+C 退出。`kill 1` 停止相应作业。`deps <路径>` 列出脚本和引用库的依赖关系。关闭终端后作业继续运行，工厂卸载或服务器重启时停止。

用 root 身份输入 `nano <路径>` 打开或新建文件，按 **Ctrl+S** 保存，退出后用 `cat <路径>` 核对内容。`run <路径>` 从文件启动一个普通作业；终端会给出作业号，用 `ps <作业号>` 查看它打印了什么。如果文件声明了 ME 样板，则用 `run <路径> publish` 发布。发布成功后只是多了一个可以下单的目标，机器要等 ME 派单才开始加工。修改后再发布一次。完整文件和撤下方式见[工厂样板](card.md)。

## 用 Vim 快捷键编辑

以 root 身份输入 `vim /home/demo.ls`，按 **i** 开始输入。插入模式沿用 nano 的高亮、设备预览和 **Tab** 补全。按 **Esc** 回到普通模式，输入 `:wq` 并按 **Enter** 保存退出。写入失败时会显示错误，并保留当前缓冲区。

- `:w` 保存，`:q` 退出。文件名旁的 `[+]` 表示有未保存的修改，确认放弃时用 `:q!`。
- 用 `h j k l` 左下上右移动，`w b` 跳词，`gg G` 到首行或末行。输入 `:12` 并按 **Enter** 跳到第 12 行。
- `o` 在下方开新行，`x` 删除字符，`dd` 剪切一行，`yy` 复制一行，`p` 粘贴。比如 `3dd` 一次剪切三行。用 `u` 撤销，用 **Ctrl+R** 重做。
- 按 `v` 选择字符，或按 `V` 选择整行。移动光标扩大选区，再按 `y` 复制、`d` 剪切或 `c` 改写。
- 输入 `/print` 并按 **Enter** 查找文本，用 `n` 继续查找，`N` 反向查找。

## 运行、诊断与恢复

- `compute` 显示算力来源。默认顺序是主网池、Neo ECO 计算子系统、量子计算机、原版合成 CPU。`nano /os/etc/compute.json` 可调整 `priority` 中的 `pool`、`neoeco`、`quantum`、`ae2`。`fallback` 为 false 时只尝试第一项。
- `resources quartz` 在主网库存搜索 quartz；`devices` 列本厂设备，`inspect IP east` 检查具体机器的东面。用 `dmesg` 回看最近的会话消息，`cancel` 可取消交互式等待或规划。
- `orders` 给出当前订单 UUID 与工厂缓冲。缺成品时先查机器输出面；若回调成功，可手持匹配的成品用 `deliver UUID` 补交。`recover UUID` 终止本厂该单并取回仍在工厂缓冲里的实物，机器里已经收到的原料需要到机器处检查。
- 要远程操作，见[无线终端](../factory/wireless.md)。能源命令和示例见[能源仓](../factory/power.md)。

## 与网络和扩展有关的命令

`resolve <域名>` 查询 A 记录，`ping <地址或域名>` 检查目标能否应答。`route list` 查看下一跳规则，`firewall list` 查看本厂开放的方法，`tunnel list` 查看已保存的远端服务。具体参数和两端各自的权限见[跨厂通信](network.md)。

`mpm index` 列出本次会话发现的扩展包，`mpm tools` 列出工具，`env` 查看当前环境变量。不同整合包能用的机器命令可能不同，先用 `mpm info <包名或索引>` 查本机登记的信息。详见 [MPM 与包管理器](mpm.md)。

## 键盘操作

命令栏为空时右侧是快捷命令；输入 `c` 可看到 `cancel`、`cat`、`cd` 和 `compute` 及其含义。点击候选或按 **Alt+对应数字** 将内容填入光标位置，检查后按 **Enter** 执行。**Tab** 接受当前候选。**Ctrl+空格** 展开补全，用上下键选择，再按 **Enter** 接受。在小窗口也可以这样选词。nano 会根据当前标识符、脚本声明和已导入的库提供补全。

**Ctrl+F** 搜索终端输出或当前文档，**Enter / Shift+Enter** 跳到下一处或上一处，查到末尾会回到开头。**Ctrl+H** 替换当前命令或文档内的文字。输入查找词后按 **Tab** 切到替换框，**Enter** 每次替换一处，留空可删除匹配文字。**Esc** 关闭查找栏。

命令栏和 nano 都支持 **Ctrl+A** 全选、**Ctrl+C** 复制选区、**Ctrl+V** 粘贴。nano 中选中文字后 **Ctrl+X** 剪切，无选区时 **Ctrl+X** 退出。按 **Ctrl+S** 保存文件。终端命令栏无选区时 **Ctrl+C** 取消当前请求。

## 恢复会话页

关闭本地 LoomShell 或切换终端页后，再打开同一台工厂，会回到自己的工作目录，保留终端输出、上一条命令、输入草稿和滚动位置。nano 和 vim 都会恢复草稿和光标。vim 恢复时进入普通模式。会话页随世界保存，重新进入游戏后仍可继续。用 **Ctrl+S** 或 vim 的 `:w` 将草稿写入工厂磁盘；换盘或其他终端修改文件后，保存时会检查原文件。

SSH 会话页随本次登录保留。关闭无线终端后可以继续，输入 `exit` 或退出游戏即结束。关闭口令输入框会取消本次口令输入。

## 恢复出厂设置

工厂所有者在本地终端输入 `factory-reset` 查看清除范围，再输入 `factory-reset --confirm` 执行。A 盘上的自建文件和设置会被清除，系统文件从 ROM 恢复。如果生产脚本还在 A 盘，请先把它们保存到 B 盘的 `/data`。B 盘、机器内的物品和工厂储能会保留。

重置会结束本厂的脚本与 SSH 会话，清除本地终端草稿、已发布的样板、软件路由、防火墙和隧道，并恢复默认供电策略。如果提示有未结清的 ME 订单，先用 `orders` 查看状态，交付或回收材料后再重试。恢复后在本地输入 `passwd` 设置新的 root 密码。
