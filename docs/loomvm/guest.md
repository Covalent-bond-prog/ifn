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
help | pwd | ls [/path] | cat /path | echo text | exit
loom:/$ ls
bin/
etc/
os/
loom:/$ cat /etc/motd
Welcome to LoomOS K0. Type help to list commands.
loom:/$ echo 工厂 🧶
工厂 🧶
loom:/$ exit
~~~

`pwd` 始终显示根目录 `/`。`ls` 默认列出根目录，也可以指定绝对路径。`cat` 读取 UTF-8 文本，包括镜像的 Base64 原文。路径区分大小写，拒绝相对路径、空段、`.`、`..`、反斜杠和控制字符。空行重绘提示符，`exit` 或输入流结束会关闭本次会话。

[终端前端](../../experiments/loomvm/java/GuestTerminal.java) 一次只交一行，含命令名在内最多 120 个 UTF-8 字节。超长、含控制字符或编码错误的整行返回 `E_INPUT`，下一行仍可使用。单次启动或命令最多推进 50,000 个模拟刻，输出上限为 32,768 个 UTF-16 代码单元。显示前会替换换行和制表以外的控制字符。

[只读盘](../../experiments/loomvm/java/GuestDisk.java) 在启动时只装入下表三个文件。之后所有读操作都在内存快照中完成，客体路径不会传给宿主文件系统。测试也能提供独立的 B 卷，挂在 `/data`。标准演示只挂 A 卷，访问 `/data` 会得到 `E_NOENT`。每卷最多 1,024 个文件，路径和正文合计最多 1 MiB。单个文件或目录清单最多 16,384 B。

交互模式在 2 KiB RAM 中给系统和终端各留 640 B，余下 768 B 可用于用户任务。内核首次空闲后，前端送入一个空行，请求第一个提示符。**从通电到交互就绪共用 168 CU**，其中 CPU 用 156 CU，主板、开机日志和提示符各用 4 CU。2 CU/t 时第 85 刻就绪，256 CU/t 时第 5 刻就绪。交互就绪要求提示符的回执已经领完且内核回到 WAIT。模拟器会连续推进供给刻，实际等待时间取决于服务器调度。

## 单独演示冷启动和用户任务

在 1.0.1 分支根目录执行以下命令。第一条编译并运行演示，第二条单独运行回归测试，第三条将每刻测试额度提高到 256 CU。

~~~powershell
.\gradlew.bat runLoomKernel
.\gradlew.bat checkLoomKernel
.\gradlew.bat runLoomKernel -PloomCu=256
~~~

`assembleLoomKernel` 也可以独立运行。[汇编器](../../experiments/loomvm/java/L100Assembler.java) 先定位标签，再生成小端指令。[镜像工具](../../experiments/loomvm/java/L100Image.java) 按 LVM1 格式写入单行 Base64，装载时检查长度、规范编码、角色、版本、保留位和入口 PC。每个标签独占一行，寄存器写成 `r0` 到 `r15`，操作数用逗号分隔，立即数用十进制。分支和 JAL 的标签相对于下一条指令。

`kernel.asm` 和 `terminal.asm` 按顺序合编为一个 K 镜像。`ADDI` 的立即数也可用单引号表示一至两个可打印的 ASCII 字节，如 `'ls'` 按小端装入，便于和 `LHU` 读出的命令比较。`TEXT 512, "OK"` 从偶地址开始向 K 通信缓冲写入 ASCII 文本，使用 r6 暂存、r4 返回长度。它在汇编期展开成普通的 ADDI、SH 和 SB 指令，逐条计费。

| 构建产物 | 角色 | 指令 | 代码 | 卷内文本 |
| --- | --- | ---: | ---: | ---: |
| `build/loomvm-disk/os/kernel.lvm` | K0 内核与命令行 | 328 | 1,312 B | 1,772 B |
| `build/loomvm-disk/bin/answer.lvm` | [演示程序](../../experiments/loomvm/guest/answer.asm) | 7 | 28 B | 60 B |
| `build/loomvm-disk/etc/motd` | 欢迎文本 | — | — | 49 B |

[启动器](../../experiments/loomvm/java/LoomGuest.java) 先从文件装入 K 镜像，等到首次空闲才装入 U 镜像。以 1 KiB 板载内存和一张 1K 卡为例，系统预留 640 B，未开终端，剩余 1,408 B。默认仅给 2 CU/t。下表从第 1 个供给刻计数，内部在线时钟从 0 开始。

| 供给刻 | 客体行为 |
| ---: | --- |
| 1 至 40 | 检查栈顶、整数乘法和私有 RAM，读取 INFO，通过 SUBMIT、WAIT、COLLECT 查询主板并核对 RAM、卡带宽与板载算力，再提交控制台输出 |
| 41 | 控制台收到 `LoomOS L100 OK`。此时内核还需领取控制台回执 |
| 53 | 首次空闲，进入 WAIT。启动共用 105 CU，其中两笔设备各付 4 CU。等待期间没有事件时每刻消耗 0 CU |
| 54 至 91 | 新任务触发 TASK。用户程序把 6 写入自己的地址 640，主动让出 CPU，恢复后读回并乘以 7，调用 SVC 0 返回 42。内核记录结果、释放分区并再次休眠。这一阶段使用 75 CU |

在每刻 256 CU 的模拟下，首次空闲在第 3 刻，示例任务第 4 刻完成。设备最快在提交的下一刻收款。改变测试额度不改变设备返回的主板配置。这里测量的是虚拟机完成工作所需的供给刻，真实服务器仍要计算排队和设备延迟。

## 任务、计费与故障

- 一次 `tickBudget` 接收 0 至 256 CU，CPU 和先前已提交的设备请求共用该额度。双方活跃时平分，奇数余量交替分配。设备间每 1 CU 轮换一张未付清的票。无事件的 WAIT 让设备独占额度。设备付清后同一刻剩余的 CU 可以交给 CPU。
- Java 为每台机器维护至多 8 个任务，按[准入规则](README.md)分配私有分区。K0 用 NEXT 按升序取下一个句柄，到尾部后回到开头。RUN 每次给 32 条用户指令。宿主额度用完只暂停，不重置用户时间片。YIELD、时间片用完或中断返回后继续轮转。没有任务时执行 WAIT。
- `SVC 0` 终止任务，U.r1 携带结果。其他 SVC 暂时在下次获得时间片时收到 −1。U 故障记录故障号、PC 和句柄后回收该任务。外部撤销会清空私有状态，正在执行的任务先向内核返回 UNAVAILABLE。K 故障或自检失败会停止本次启动、取消未完成票据、释放所有任务并禁止继续准入。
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

## 验收边界

[镜像测试](../../experiments/loomvm/java/L100ToolChecks.java) 检查 32 个助记符、参考启动镜像和错误输入。[整机测试](../../experiments/loomvm/java/LoomGuestChecks.java) 覆盖 1 至 256 CU 的每档冷启动、零额度唤醒、提前中断、内存隔离、撤销、自检失败、死循环与故障任务并存，以及 64 台独立机器运行 128 个任务。`checkLoomKernel` 已加入 Gradle 的 `check`。

[终端测试](../../experiments/loomvm/java/GuestTerminalChecks.java) 在 1、2、3、32 和 256 CU/t 下执行命令，核对提示符、文件内容和费用。另测输入中断、超长行恢复、无效路径、空文件、满 16 KiB 文件、中文与表情跨页、读文件期间后台任务继续运行。具体请求格式见[设备扩展](devices.md)。

K0 使用独立的虚拟盘快照和模拟设备。64 厂场景顺序驱动各机器，只检验功能和隔离。全服准入、外部算力分配、热插拔、游戏终端、IFNV 存档卷、持久写入、LS 装载和 AE2 物流尚未接入。游戏仍走原有 Java 服务，模组 JAR 不含实验内核或驱动。
