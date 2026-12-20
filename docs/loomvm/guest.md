# LoomOS 客户机内核 K0

K0 是在 [L100](isa.md) 上执行的第一版客户机内核。[内核](../../experiments/loomvm/guest/kernel.asm) 和[命令行](../../experiments/loomvm/guest/terminal.asm) 用 L100 汇编编写。客户机负责启动、设备应答、任务选择、故障处置和命令解析。[Java 虚拟机](../../experiments/loomvm/java/Machine.java) 提供 CPU、内存隔离、时钟、中断和虚拟设备。只需 JDK 21 和项目的 Gradle 构建环境。

## 打开交互终端

在 1.0.1 分支根目录运行以下命令。加上 `-PloomCu=256` 可以提高每个模拟刻的供给额度。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q
~~~

~~~text
LoomOS L100 OK
loom:/$ help
help | pwd | ls [/path] | cat /path | echo text | run /path | ps | kill PID | send PID [text] | meminfo | cpuinfo | exit
write /path text | append /path text | lsc /path.ls -o /bin/file.exl | check /path | js /path.js | sfm /path.sfm | stock | step
env | name or run name searches PATH for name.exl | run /path/name[.exl] | .ls 2 CU/instr | .exl 1 CU/instr
mpm index | mpm list | mpm info name | mpm import name | mpm tools | name.tool [args] | env list | env get NAME
loom:/$ env
PATH=/os/bin:/bin
loom:/$ ls /bin
answer.lvm
echo.lvm
loop.lvm
loom:/$ run /bin/answer.lvm
PID 1
exit 1 = 42
loom:/$ run /bin/echo.lvm
PID 2
stdin 2
loom:/$ run /bin/loop.lvm
PID 3
loom:/$ ps
PID STATE RAM(B)
2 STDIN 384
3 READY 384
loom:/$ send 2 你好 🧶
你好 🧶
exit 2 = 11
loom:/$ kill 3
killed
loom:/$ meminfo
RAM 2048 B | free 768 B | terminal 640 B
loom:/$ cpuinfo
L100 | onboard 2 CU/t | external 0 CU/t
loom:/$ write /home/task.ls return 21 * 2;
OK
loom:/$ run /home/task.ls
PID 4
exit 4 = 42
loom:/$ lsc /home/task.ls -o /bin/task.exl
OK
loom:/$ write /home/task.ls return 7;
OK
loom:/$ run /home/task.ls
PID 5
exit 5 = 7
loom:/$ run /bin/task.exl
PID 6
exit 6 = 42
loom:/$ run /bin/task
PID 7
exit 7 = 42
loom:/$ run task
PID 8
exit 8 = 42
loom:/$ task
PID 9
exit 9 = 42
loom:/$ exit
~~~

PID 4 和 5 运行当时的源码。改写源码后，PID 5 返回 7。PID 6 至 9 用四种写法启动之前保存的 `/bin/task.exl`，结果都是 42。只有再次成功编译才会替换旧镜像。直接运行 LS 时每条用户指令需 2 CU，运行镜像只需 1 CU。

`pwd` 始终显示根目录 `/`。`ls` 默认列出根目录，也可以指定绝对路径。`cat` 读取 UTF-8 文本，包括镜像的 Base64 原文。路径区分大小写，拒绝相对路径、空段、`.`、`..`、反斜杠和控制字符。空行重绘提示符，`exit` 或输入流结束会关闭本次会话。

[终端前端](../../experiments/loomvm/java/GuestTerminal.java) 一次只交一行，含命令名在内最多 120 个 UTF-8 字节。超长、含控制字符或编码错误的整行返回 `E_INPUT`，下一行仍可使用。单次启动或命令最多推进 50,000 个模拟刻，输出上限为 32,768 个 UTF-16 代码单元。显示前会替换换行和制表以外的控制字符。

[启动盘](../../experiments/loomvm/java/GuestDisk.java) 默认含下表八个文件。交互终端还会加载装入命令目录的 EXL。缺省不挂 B 卷，访问 `/data` 会得到 `E_NOENT`。每卷最多 1,024 个文件，路径和正文合计最多 1 MiB。单个文件或目录清单最多 16,384 B。客体路径不会传给宿主文件系统。每台机器可以在内存中临时保存源码和编译产物，详见[编译和运行脚本](languages.md)。

交互模式在 2 KiB RAM 中给系统和终端各留 640 B，余下 768 B 可用于用户任务。内核首次空闲后，前端送入一个空行请求提示符。下表测到提示符的回执已经领完且内核回到 WAIT。第二行从收到命令开始计数，当时没有其他任务。模拟器会连续推进供给刻。游戏服务器的排队时间和 TPS 还需单独测量。

| 场景 | CPU | 设备 | 2 CU/t | 256 CU/t |
| --- | ---: | ---: | ---: | ---: |
| 通电到首次可交互 | 164 CU | 12 CU | 89 刻 | 5 刻 |
| `run /bin/answer.lvm` 到返回 42 并回收分区 | 356 CU | 16 CU | 186 刻 | 5 刻 |

### MPM 工具和库

K0 独立终端内置 `git` 和 `html`。`mpm index` 按包名排序，`mpm list` 显示简介，`mpm info @1` 列出参数、CU 和权限，`mpm tools` 列出工具。用 `mpm import 包名` 生成不依赖编号的导入语句。`env list` 和 `env get NAME` 可查内置变量。K0 不持久化自定义变量。

~~~text
mpm index
mpm import html
$HTML__HEADING 'A & B'
write /home/h.ls import "/os/lib/mpm/html.mpm" as h; print h.heading("A & B"); return 42;
git.init /home
git.commit /home/h.ls "First report"
run /home/h.ls
lsc /home/h.ls -o /bin/report.exl
report
~~~

三次标题输出都是 `<h1>A &amp; B</h1>`。程序在后台时可输入 `step` 继续。独立终端的 `/home` 是本次会话的临时卷，退出时会丢弃提交和编辑。默认 2 KiB 主板只给首个进程 256 B 私有空间。拼接整页或读取长记录时，可给 `runLoomTerminal` 加 `-PloomRam=17408`，模拟 1 KiB 板载和一张 16 KiB 内存卡。参数单位为字节，允许 2048 至 1049600。该选项只改变普通终端 RAM。

接入游戏时由工厂生成[可用包目录](../mpm-api.md)，设备按本厂 IP 寻址。当前通过 NeoForge GameTest 验证 K0 桥接，正式终端继续使用原有 Java 服务。设备包不会出现在未绑定工厂的独立终端中。

### 命令查找

在终端中执行 `lsc /home/hello.ls -o /bin/greet.exl`，随后输入 `greet` 就能运行。`env` 显示固定的 `PATH=/os/bin:/bin`。直接输入命令时先匹配内置命令和 MPM 工具，再依次查找 `/os/bin/greet.exl` 和 `/bin/greet.exl`。`run greet` 跳过内置命令和 MPM 工具。命中损坏镜像会报错，避免悄悄改用另一份同名程序。

- 命令名可含字母、汉字、数字、短横线和下划线，可带小写 `.exl`。当前不接受位置参数，需要交互时用 `send` 发送标准输入。
- `run /bin/greet` 优先使用指定的现有路径。末段没有扩展名且路径不存在时才补 `.exl`。旧 `.lvm` 和源码需写明后缀。`/data`、`/home` 和当前目录不会被自动搜索。
- `lsc` 写入的 `/bin` 文件仅在本次会话有效。要在实验终端重启后保留命令，可把独立 EXL 文件放入项目的 `build/loomvm-disk/os/bin/` 或 `build/loomvm-disk/bin/` 再启动终端。目录不存在时可先创建。只读取直属文件的只读快照，普通自举和回归测试不加载额外的命令。`gradlew clean` 会清理构建目录，请另存原件。

### 挂载一个源码或镜像文件

`-PloomSource` 在启动时把一个普通文件的只读快照挂到 `/data/原文件名`。支持 `.ls`、`.js`、`.sfm` 源码和 `.exl`、`.lvm` 镜像。后缀须小写，文件名不能含空格，含 `/data/` 的完整客体路径最多 108 个 UTF-8 字节。宿主目录中的其他文件不可见，修改宿主原件后需重启终端。

可以用构建生成的示例镜像验证挂载。在提示符输入 `ls /data`，目录里只有 `answer.lvm`。执行 `run /data/answer.lvm` 会返回 42。

~~~powershell
.\gradlew.bat runLoomTerminal --console=plain -q "-PloomSource=build/loomvm-disk/bin/answer.lvm"
~~~

## 从终端管理进程

[进程服务](../../experiments/loomvm/guest/process.asm) 在客户机内解析命令、轮转用户任务、处理系统调用并输出结果。[语言命令](../../experiments/loomvm/guest/languages.asm) 在 K0 分隔参数。Java 从当前机器的虚拟盘读取镜像或源码，复核角色、入口和资源限制。命令中用的 PID 就是本次启动的任务句柄，从 1 开始递增，退出后不复用。

| 命令 | 行为 |
| --- | --- |
| `run /path` | 按后缀运行 `.ls`、`.js`、`.sfm` 源码，其他文件按 LVM1 用户镜像装载，兼容 `.exl` 和 `.lvm`。成功显示 PID。K 镜像、损坏镜像和普通文本报 `IFN-1603`。RAM 不足报 `IFN-1102`，八个槽都满时报 `IFN-1602` |
| `lsc /path.ls -o /bin/file.exl` | 将 LS 编译为 L100 用户镜像。仍可指定 `/bin/file.lvm`，两种后缀生成相同内容。只能写入 `/bin` 直属的临时文件，不能覆盖挂载文件。关闭会话后临时文件清空 |
| `check /path` | 检查源码，LS 还会试编译。成功返回 `OK`，不创建文件或进程。对 `.exl` 或 `.lvm` 返回 `E_SUFFIX` |
| `ps` | 列出存活 PID、状态和分区字节数。分区含 128 B 上下文。`READY` 表示就绪，`STDIN` 表示等待一行输入，`TIMER` 表示等待触发时刻，`SVC` 表示等待系统调用返回，`FAULT` 表示待回收的故障任务 |
| `send PID [文本]` | 把一行送给指定的等待者。省略文本发送空行。没有等待者报 `E_NO_READER`，超出程序缓冲报 `E_TOO_LONG` 并保留等待状态。程序收到的文本不会再次作为命令执行 |
| `kill PID` | 立即回收指定任务及其私有 RAM。无效数字报 `E_PID`，已经退出的 PID 报 `E_STALE` |
| `meminfo` | 查询总 RAM、当前空闲字节和终端预留 |
| `cpuinfo` | 经主板设备重新读取板载与外部算力。`-PloomCu` 只改变模拟供给，主板报价保持原值 |

`run`、`js`、`sfm`、`send` 和 `step` 成功后，内核最多轮转八次 RUN，再把提示符交还给用户。就绪队列为空时提前返回。等标准输入或定时器的进程保留分区并跳过调度，所有任务都在等待时整机可休眠。独立命令行按输入驱动，等待键盘时暂停模拟。若有任务仍可运行，下一条有效输入送入前最多再推进 128 CU。外部逐刻驱动的虚拟机可持续运行后台任务。`exit` 或 EOF 结束本次实验会话并释放机器。

### 用户态系统调用

| 指令 | U.r1 | U.r2 | 恢复时的 U.r1 |
| --- | --- | --- | --- |
| `SVC 0` | 有符号退出值 | 忽略 | 任务结束，终端显示退出值 |
| `SVC 1` | 私有缓冲地址 | 1…120 B | 写到标准输出的 UTF-8 字节数。连续写入不会自动换行，内核在退出报告前补齐缺少的换行 |
| `SVC 2` | 私有缓冲地址 | 容量 1…120 B | 等待 `send`，返回实收字节数。无行尾或零终止符，空行返回 0 |

交互模式还提供下表的文件调用。无终端的冷启动演示只支持 `SVC 0`。标准输入输出只在调用者自己的缓冲区与 K 通信缓冲之间复制数据。示例中 `你好 🧶` 占 11 个 UTF-8 字节，因此回显程序返回 11。

| 指令 | 参数 | 成功返回 |
| --- | --- | --- |
| `SVC 3` 读 | r1 指向以零结尾的 UTF-8 绝对路径，r2 为文件字节偏移，r3 为私有缓冲地址，r4 为 0…120 的长度 | 读取字节数，文件末尾返回 0 |
| `SVC 4` 暂存 | 与读操作相同。首次从偏移 0 开始，同一 PID 只能顺序写一个路径 | 已接收的字节数 |
| `SVC 5` 提交 | r1 指向同一路径。校验 UTF-8、容量、旧版本和可执行文件的 U 角色 | 0 |
| `SVC 6` 放弃 | r1 指向同一路径，释放未提交的内容 | 0 |
| `SVC 7` 调用 MPM | r1 函数全名，r2…r5 最多四个参数，r6 参数个数。名称和参数均为 LS 字符串指针。r7 指向空闲堆顶，r8 为可用空间上界 | 新字符串指针，空串为 0。−4 表示内存不足，−7 表示调用出错 |

文件调用在 r1 返回负数时，−1 表示参数或路径有误，−2 表示找不到普通文件，−3 表示目标只读，−4 表示偏移或写事务不符，−5 表示容量不足，−6 表示编码或镜像无效，−7 表示目标已被其他任务替换。写入、提交失败或任务终止会清除该任务的暂存数据。读取只能看见已经提交的版本。LS 的 `fs` 封装还会先校验字节块边界。

## 单独演示冷启动和用户任务

在 1.0.1 分支根目录执行以下命令。第一条编译并运行演示，第二条单独运行回归测试，第三条将每刻测试额度提高到 256 CU。

~~~powershell
.\gradlew.bat runLoomKernel
.\gradlew.bat checkLoomKernel
.\gradlew.bat runLoomKernel -PloomCu=256
~~~

`assembleLoomKernel` 也可以独立运行。[汇编器](../../experiments/loomvm/java/L100Assembler.java) 先定位标签，再生成小端指令。[镜像工具](../../experiments/loomvm/java/L100Image.java) 按 LVM1 格式写入单行 Base64，装载时检查长度、规范编码、角色、版本、保留位和入口 PC。每个标签独占一行，寄存器写成 `r0` 到 `r15`，操作数用逗号分隔，立即数用十进制。分支和 JAL 的标签相对于下一条指令。

`kernel.asm`、`terminal.asm`、`process.asm` 和 `languages.asm` 按顺序合编为一个 K 镜像。`ADDI` 的立即数也可用单引号表示一至两个可打印的 ASCII 字节，如 `'ls'` 按小端装入。`TEXT 512, "OK"` 从偶地址开始向 K 通信缓冲写入 ASCII 文本，使用 r6 暂存，r4 返回长度。`PREPEND "PID "` 将 r3 后退四字节并写入前缀，允许和十进制数拼成完整的一行再提交。调用者须留出空间。两种伪指令都在汇编期展开为普通指令，逐条计费。

| 构建产物 | 角色 | 指令 | 代码 | 卷内文本 |
| --- | --- | ---: | ---: | ---: |
| `build/loomvm-disk/os/kernel.lvm` | K0 内核与命令行 | 1,382 | 5,528 B | 7,392 B |
| `build/loomvm-disk/bin/answer.lvm` | [演示程序](../../experiments/loomvm/guest/answer.asm) | 7 | 28 B | 60 B |
| `build/loomvm-disk/bin/echo.lvm` | [读取一行并回显](../../experiments/loomvm/guest/echo.asm) | 17 | 68 B | 112 B |
| `build/loomvm-disk/bin/loop.lvm` | [持续计算，直到被终止](../../experiments/loomvm/guest/loop.asm) | 2 | 8 B | 32 B |
| `build/loomvm-disk/etc/motd` | 欢迎文本 | — | — | 49 B |
| `build/loomvm-disk/home/hello.ls` | [LS 程序](../../experiments/loomvm/guest/hello.ls) | — | — | 60 B |
| `build/loomvm-disk/home/demo.js` | [JS 程序](../../experiments/loomvm/guest/demo.js) | — | — | 89 B |
| `build/loomvm-disk/home/move.sfm` | [SFM 程序](../../experiments/loomvm/guest/move.sfm) | — | — | 96 B |

[启动器](../../experiments/loomvm/java/LoomGuest.java) 先从文件装入 K 镜像，等到首次空闲才装入 U 镜像。以 1 KiB 板载内存和一张 1K 卡为例，系统预留 640 B，未开终端，剩余 1,408 B。默认仅给 2 CU/t。下表从第 1 个供给刻计数，内部在线时钟从 0 开始。

| 供给刻 | 客体行为 |
| ---: | --- |
| 1 至 40 | 检查栈顶、整数乘法和私有 RAM，读取 INFO，通过 SUBMIT、WAIT、COLLECT 查询主板并核对 RAM、卡带宽与板载算力，再提交控制台输出 |
| 41 | 控制台收到 `LoomOS L100 OK`。此时内核还需领取控制台回执 |
| 55 | 首次空闲，进入 WAIT。启动共用 109 CU，其中两笔设备各付 4 CU。等待期间没有事件时每刻消耗 0 CU |
| 56 至 102 | 新任务触发 TASK。用户程序把 6 写入自己的地址 640，主动让出 CPU，恢复后读回并乘以 7，调用 SVC 0 返回 42。内核记录结果、释放分区并再次休眠。这一阶段使用 94 CU |

在每刻 256 CU 的模拟下，首次空闲在第 3 刻，示例任务第 4 刻完成。设备最快在提交的下一刻收款。改变测试额度不改变设备返回的主板配置。这里测量的是虚拟机完成工作所需的供给刻，真实服务器仍要计算排队和设备延迟。

## 任务、计费与故障

- 一次 `tickBudget` 接收 0 至 256 CU，CPU 和先前已提交的设备请求共用该额度。双方活跃时平分，奇数余量交替分配。设备间每 1 CU 轮换一张未付清的票。无事件的 WAIT 让设备独占额度。设备付清后同一刻剩余的 CU 可以交给 CPU。
- Java 为每台机器维护至多 8 个任务，按[准入规则](README.md)分配私有分区。K0 用 NEXT 按升序取下一个句柄，交互模式用 HOST 8 跳过等待输入的任务，到尾部后回到开头。RUN 每次给 32 CU，完整时间片可执行 32 条镜像指令或 16 条直跑 LS 指令。宿主额度用完只暂停，不重置用户时间片。YIELD、时间片用完或中断返回后继续轮转。没有就绪任务时执行 WAIT。
- U 故障记录故障号、PC 和句柄后回收该任务。外部撤销会清空私有状态，正在执行的任务先向内核返回 UNAVAILABLE。K 故障或自检失败会停止本次启动、取消未完成票据、释放所有任务并禁止继续准入。
- 中断由宿主在刻边界锁存。ACK 清除边沿事件，未领取的回执维持 COMPLETION。K0 每次只等待一张设备票，提前被其他事件唤醒时检查 AGAIN 并继续等待。HARDWARE 应只在硬件实际变化时注入。连续每刻注入中断可能使低额度机器一直在内核处理事件，有限中断结束后可继续运行。

K0 将以下诊断值保存在 K 私有区，均为小端格式。它们服务于本版启动器及测试，U 无权读写。

| 字节地址 | 内容 |
| --- | --- |
| 128、132、136、140 | 四个 u32，依次为 RAM 字节数、卡 I/O、板载和外部 CU/t |
| 144 | i64，0 启动中，1 自检与设备初始化完成，−1 CPU 或 RAM 自检失败，−2 主板检查失败，−3 开机日志失败，−4 终端设备事务失败 |
| 152、160、168 | 正常退出次数、最近一次返回值和任务句柄，各 8 B |
| 176、184、192、200 | 最近一次 U 故障号、故障 PC、任务句柄及累计 U 故障次数，各 8 B |
| 208、210、212 | 翻页时保存的磁盘操作号 u8、请求地址 u16 和请求长度 u8。字节偏移保存在 r12 |
| 216 | u64，收到新输入时清零，`exit` 写 1 通知前端结束会话 |
| 224、248 | 命令临时数据和标准输出末尾是否需要补换行，各 8 B。r12 为负时表示交还提示符前的调度倒计数 |

## 验收边界

[镜像测试](../../experiments/loomvm/java/L100ToolChecks.java) 检查 32 个助记符、参考启动镜像和错误输入。[整机测试](../../experiments/loomvm/java/LoomGuestChecks.java) 覆盖 1 至 256 CU 的每档冷启动、零额度唤醒、提前中断、内存隔离、撤销、自检失败、死循环与故障任务并存，以及 64 台独立机器运行 128 个任务。`checkLoomKernel` 已加入 Gradle 的 `check`。

[终端测试](../../experiments/loomvm/java/GuestTerminalChecks.java) 在 1、2、3、32 和 256 CU/t 下执行命令，核对提示符、文件内容和费用。另测输入中断、超长行恢复、无效路径、空文件、满 16 KiB 文件、中文与表情跨页、读文件期间后台任务继续运行。具体请求格式见[设备扩展](devices.md)。

[进程测试](../../experiments/loomvm/java/GuestProcessChecks.java) 在 1…256 CU/t 每一档执行启动、输入、并发查询、内存不足、终止和回收。另测八任务等待、指令故障、输入隔离、非法缓冲、PID 溢出、满尺寸镜像逐刻付费、重复领取和复位取消。

[语言测试](../../experiments/loomvm/java/GuestLanguageChecks.java) 在全部供给档位上执行 LS 编译与装载、JS 和 SFM 启停。64 台机器各运行一个 JS 长循环和一个 SFM 定时器，分别核对目标库存、终止和空闲 RAM。

[文件测试](../../experiments/loomvm/java/GuestFileChecks.java)覆盖跨页传输、配额、并发修改、非法镜像和任务撤销。[自举测试](bootstrap.md)在禁用宿主语言服务的 K0 中重建编译器和独立汇编器。另有可选的 NeoForge 测试把真实工厂的盘、内存和板载算力接到 K0，覆盖断开源码盘后的独立执行和 64 厂并发。生产游戏仍走原有 Java 服务，正式模组 JAR 不包含实验内核、测试桥或自举工具链。
