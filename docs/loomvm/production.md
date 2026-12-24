# LoomOS 1.0.2 工厂使用手册

## 第一次开机

工厂成型后接入 FE，给 A 槽插入已格式化的工厂磁盘，再装至少一张 1K 内存卡。板载 1 KiB RAM 与 2 CU/t 可以运行维护功能。正常启动需要至少 2 KiB，复杂程序建议从 16K 卡开始。B 槽可挂另一张盘，路径为 `/data`。首次由所有者在本地输入 `passwd`，在单独的密码提示中设置密码。

两块面板、域终端和 SSH 使用同一座工厂的进程表。`kernel` 显示启动阶段、累计 CU 和 K0 进程数。`READY` 表示内核完成自检。`meminfo` 显示占用，`compute` 显示本厂实际选中的算力来源。断开外部算力后，板载 CPU 仍能调度任务。

~~~text
kernel
check /os/lib/hello.ls
run /os/lib/hello.ls
ps
lsc /os/lib/hello.ls -o /bin/hello.exl
~~~

每条作业命令都返回一个 PID。输入 `ps 3` 查看 3 号作业的状态和最近输出，用命令实际返回的数字替换示例。等 `lsc` 显示 `DONE K0` 后，输入 `hello` 或 `run /bin/hello`。示例输出 `12`。`/os/bin` 的命令优先于 `/bin`，内置命令和 MPM 工具保留优先权。编译保存需要 root。编译失败或付费期间目标文件被改写时，保留磁盘上的现有版本。

用 root 身份运行 `nano /home/demo.ls` 或 `vim /home/demo.ls` 编辑脚本。vim 支持一组常用 Vim 按键。按 `i` 插入，按 `Esc` 回普通模式，输入 `:wq` 后回车保存退出。`:q` 会拦住未保存的修改，`:q!` 放弃修改。两种编辑器共用文件权限和保存冲突检查。

| 入口 | 执行规则 |
| --- | --- |
| `run 文件.ls` | 在内存中按需生成 L100 指令，每条用户指令 2 CU。已执行的操作不会通过兼容解释器重跑 |
| `run 文件.exl` | 直接执行 U 镜像，每条用户指令 1 CU。加载、内核和设备另行计费 |
| `js 文件.js`、`sfm 文件.sfm` | `run` 也会识别后缀。解释器逐步付费，等待输入和定时器期间让出 CPU |
| `sh 文件.sh`、`run 文件.sh` | 在游戏内按顺序执行命令，`check 文件.sh` 只检查语法 |
| `legacy 文件.ls` | 用兼容解释器运行依赖动态字段、闭包 RPC 等旧特性的脚本。`run` 在原生准入时遇到可兼容的 LS 语法会记录原因并尝试此路径。`check` 和 `lsc` 严格检查原生路径 |
| `run 文件.loom publish` | 交给持久化订单服务注册样板。`orders`、`recover`、`deliver` 和 `unpublish` 仍管理订单及缓冲区 |

每厂最多 8 个运行中作业，服务器合计最多 128 个。`top` 跟踪进程，`pause 3` 和 `resume 3` 控制调度，`send 3 start` 回答等待中的 `readLine()`，`kill 3` 结束进程。暂停前已受理的设备请求可完成一次。关闭终端后任务继续。卸载、失电、移除启动盘或重启会清理进程和未完成的规划。已提交的 AE2 合成须通过合成监视器核对。内存减小时优先保留能放下的老任务。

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

## 工业脚本

先输入 `devices`，从输出中取两只已联网容器的工厂内地址。把下面的两个地址改成实际地址，保存到 `/home/copper.ls`。以所有者身份用 `run /home/copper.ls` 试运行。频繁使用时可编译到 `/bin/copper.exl`。

~~~ls
const source = bind("ip:192.168.0.7").one().output;
const target = bind("ip:192.168.0.8").one().input;
const copper = "minecraft:copper_ingot";
wait(source.count(copper) >= 3, 1200);
io source to target with copper x 3 timeout 600;
return 0;
~~~

`bindAll("type:minecraft:barrel")` 按地址生成快照，支持 `for (const device of devices)`、`.count()`、`.length`、`.empty()` 和 `.at(0)`。每次设备访问都会复查当前总线。输入默认从上方，输出默认从下方。可追加 `.side("north").slot(0)`。`supply target with copper x 3` 从主 ME 取料，`craft copper x 3 timeout 2400` 启动一次计划、提交并等待交付。超时范围为 1 到 72000 游戏刻，默认 200。每次成功搬运会刷新无进展超时，合成超时覆盖规划和交付。

### 大数量订单

上面的 `io` 可以把 `x 3` 改成 `x amount`，并在语句前定义数量。例如先用 `const amount: u128 = 18446744073709551616;` 表示 2 的 64 次方。也可写成 `const amount = io.ubigint("18446744073709551616");`。支持的完整范围见[整数类型](languages.md#宽整数)。

`io`、`supply` 和 `craft` 要求最终数量大于零。每次搬运只扣减实际成功的数量。超过有符号 32 位上限的合成订单按可用 CPU 存储量估算分批，每批仍由 AE2 验证。已交付的批次和已搬运的物品在超时后保留。大整数不会增加硬件带宽或仓库容量。先用小订单核对端口，再提交大订单。

### 标准库

用 `import "std/ae2" as ae;` 导入。十一个模块位于只读目录 `/os/lib/std`，不占 MPM 包编号。自举编译器可直接导入这些模块。游戏内 Java 种子编译器支持 `bind` 设备对象。自举编译器的 `io`、`supply` 和 `craft` 支持显式字符串端口和宽整数数量。

| 模块 | 用法 |
| --- | --- |
| `std/ae2` | `count(id)`、`has(id,n)` 查询 ME，`orders()` 查看订单。`craft(id,n)` 开始规划后反复调用 `poll()`，由它提交并返回 `PLANNING`、`CRAFTING` 或 `DONE`。空闲时返回 `IDLE` |
| `std/device` | `bind(selector)` 返回唯一 IP。`bindAll(selector)` 返回按行排列的 IP，用 `size`、`one`、`at` 读取。`name`、`type`、`online`、`cap`、`busy`、`done` 查询设备。`count`、`capacity`、`free` 接受端口文本 |
| `std/transfer` | `item(from,to,id,n)`、`fluid`、`chemical` 和 `energy(from,to,n)` 尝试一次，返回实际数量。化学品需要对应 ME 适配器。物品、流体和化学品共用卡吞吐，FE 由能源能力限流 |
| `std/sequence` | `faces`、`physical` 查询序列机。`available(m,face)` 读取指定逻辑面目前可取的成品数。`put(m,face,id,n)` 与 `take(m,face,id,n)` 在主 ME 和指定逻辑面间搬运。默认 1 件，1200 刻无进展时超时 |
| `std/solver` | `next()` 领取[模拟车间任务票](../workshop-api.md#求解器数据)。`size(t)` 和 `target(t,i)` 读取行数和目标，`read(t,key)` 读文本。`greedy(t)` 和 `coordinateDescent(t)` 生成解，`commit(t,solution)` 提交。总控填 `@ls` 后可由有本厂 root 权限的普通 LS 作业接单 |
| `std/lines` | `endOfLine` 和 `nextLine` 扫描 UTF-8 文本。`put`、`prefix`、`row` 写入缓冲区，`flush` 送出剩余内容。 |
| `std/fs` | `read`、`exists`、`list`、`isDir` 查询文件和目录。`entries` 每行列出一个名称，目录末尾有斜杠。`size` 返回文件的 UTF-8 字节数。`mkdir`、`write`、`copy`、`move` 和 `remove` 需要 root |
| `std/env`、`std/time` | `get("PATH")` 读取环境变量。`tick()` 和 `day()` 读取世界时间 |
| `std/process` | `argc`、`argv(i)`、`cwd`、`resolve(path)`、`stdin()`、`write(text)`、`pid`、`list`、`send(pid,text)`、`receive`、`sender`。邮箱最多 16 条消息，同时受分区一半和 4096 字节上限约束。空邮箱返回空串 |
| `std/net` | `listen(name)` 注册具名邮箱，`send(host,name,text)` 投递。`receive()` 和 `sender()` 读取消息和发送方。`request(host,service,method,path)` 调用只读服务 |

`std/fs` 接受绝对路径。`read` 保留 BOM 和原换行，`write` 写入提供的完整文本。追加内容可在 LoomShell 使用 `>>`。无效编码会触发 `E_ENCODING`。`mkdir` 会补齐上级目录。`copy(src,dst)` 和 `move(src,dst)` 只处理文件，目标必须是完整的新文件名。`remove` 只删除文件或空目录。修改需要 root，`/os`、`.exl` 和 `.lvm` 受保护。下面的程序可重复运行，输出 `2`。

~~~ls
import "std/fs" as files;
files.mkdir("/home/reports/shift");
files.write("/home/reports/shift/status.txt", "OK");
print files.size("/home/reports/shift/status.txt");
~~~

### 按 UTF-8 字节处理文本行

把下面的程序保存为 `/home/number.ls`，运行 `cat /os/lib/hello.ls | run /home/number.ls`。每行前会出现从 1 开始的行号和一个制表符。

~~~ls
import "std/process" as proc;
import "std/lines" as lines;

let data = proc.stdin();
let pos = 0;
let n = 1;
while (pos < text.size(data)) {
    let end = lines.endOfLine(data, pos);
    lines.prefix(n, 9);
    lines.row(data, pos, end);
    pos = lines.nextLine(data, end);
    n += 1;
}
return lines.flush();
~~~

`pos` 和 `end` 都是从 0 开始的 UTF-8 字节偏移。`endOfLine(data,pos)` 找到 CR、LF 或文本末尾，`nextLine(data,end)` 会跳过整个 CRLF。外层循环用 `pos < text.size(data)` 判断是否还有数据，因此也能处理没有换行符的末行。

`prefix(n,9)` 输出十进制数字和制表符，`row(data,pos,end)` 取出从 `pos` 开始、到 `end` 之前的字节并补一个 LF。`put(b)` 可逐字节写入。三者共用按需分配的 256 字节缓冲区，自动在 UTF-8 字符边界送出数据。请在返回前调用 `flush()`，否则最后一段可能留在缓冲区。若要原样复制文本，可直接使用 `proc.write(proc.stdin())`。

### JS 和 SFM

`.js` 适合按周期报告状态，`.sfm` 适合常驻搬运。两者支持的语法范围见[语言说明](languages.md)。下例生成可供 `httpd` 读取的页面。`mpm.call` 的调用结果是文本。

~~~js
while (true) {
    const tick = mpm.call("std/time.tick");
    const page = mpm.call("html.heading", "Tick " + tick);
    mpm.call("std/fs.write", "/home/index.html", page);
    sleep(200);
}
~~~

~~~sfm
EVERY 20 TICKS DO
    INPUT RETAIN 3 minecraft:copper_ingot FROM "192.168.0.7" BOTTOM SIDE SLOTS 0
    OUTPUT 1 TO "192.168.0.8" TOP SIDE
END
~~~

SFM 以物品为单位，支持已注册物品、唯一设备名、地址、选择器和 `me`。用 `OUTPUT 1 TO EACH a, b` 依次尝试两个目标。定时器错过周期时跳过积压。检查脚本只验证语法和物品名，运行时才会访问世界容器。

## 服务与权限

将 JS 示例存为 `/home/report.js`，执行下列命令。页面首次写入后即可请求。`enable` 设置下次启动的行为，`start` 立即启动，`disable` 取消自启，`stop` 立即停止。`restart` 重启服务，`remove` 停止并注销脚本服务，保留文件。

~~~text
service enable report /home/report.js
service start report
service start httpd
service list
request localhost httpd get /
~~~

路由器最多保存 8 条脚本注册，绑定机器、A 盘和所有者。重启后从文件开头运行，换盘会报告 `E_FACTORY_CHANGED`。服务脚本使用普通进程额度。网络、存储和 SSH 默认启用。`storage` 控制 B 盘及文件服务。停止 `network` 或 `sshd` 会断开 SSH 会话。

| 默认关闭的服务 | 支持的请求 |
| --- | --- |
| `httpd` | `get /` 返回 `/home/index.html`。也可以读取 `/home` 直属的简单文件名 HTML 页面 |
| `gitd` | `log /home`、`export /home` 读取本地历史和 fast-import 数据。先执行 `git.init /home` 和 `git.commit /home/report.js "report"` |
| `dfsd` | `list 192.168.0.9`、`read 192.168.0.9/report` 访问目标工厂连接的 DFS 原型控制器。文件仍保存在单个节点 |

这些请求只在游戏内路由。跨厂时，接收方需显式执行 `firewall allow <调用工厂UUID> httpd 1 get`。用 `firewall deny` 及相同参数撤回。具名邮箱的方法名是 `send`。本机与跨厂请求都受服务状态约束。仅在希望共享相应内容时启动服务，尤其注意 `gitd export` 包含历史版本。

## 验证入口

- `gradlew assembleLoomUtils` 生成八个 EXL 并验证两套编译器的产物。[管道测试](../../src/loomGameTest/java/com/covalent/ifn/loom/UtilsGameChecks.java)在有 AE2 合成 CPU 的工厂内修改源码、安装命令并检查重定向。[脚本测试](../../src/loomGameTest/java/com/covalent/ifn/loom/ShellScriptChecks.java)验证分支、退出码、暂停、停止、换盘、UTF-8 参数和追加内容。
- `gradlew checkLoomText -PloomCheckEncoding=COMPAT` 按本机默认编码运行磁盘、脚本、客机终端和编辑器回归。再用 `-PloomCheckEncoding=US-ASCII` 复核。这个选项只作用于测试 JVM。磁盘正文始终按 UTF-8 校验，目录名沿用旧盘的 Java `writeUTF` 格式。[坏盘用例](../../src/loomChecks/java/com/covalent/ifn/loom/LoomVolumeChecks.java)会重算校验和，验证解码被拒绝后原文件逐字节不变。
- `gradlew build` 运行 CPU、内核、编译器自举、解释器、Nano 补全、Vim 按键、订单数量、翻译与 JAR 内容检查。
- `gradlew runLoomServer -PloomGameTest` 运行[正式工厂场景](../../src/loomGameTest/java/com/covalent/ifn/loom/ProductionChecks.java)及并发、MPM 测试。AE2 样板测试用预置玻璃模拟加工产出，验证订单、扣料和交付。FE 和流体测试使用分开的 NeoForge 能力容器。
- `gradlew runLoomGuestServer -PloomGuestGameTest` 在隔离测试世界验证自举镜像和工厂硬件。两个 GameTest 命令都可加 `-PloomMpmMods=build/optional-mods` 加载可选附属。
