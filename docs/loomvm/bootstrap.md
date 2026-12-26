# LoomScript 编译器自举验收

**LoomScript 是一门面向工业自动化的通用高级编程语言，拥有类 JavaScript 的语法、原生机器码编译能力，以及由 LoomOS 提供的系统级资源管理能力。**

**1.0.1 开发分支已在 LoomOS K0 上完成自举。** LS 编写的编译器读取自己的全部源码，生成下一代 L100 用户镜像。第二代和第三代完整的 LVM1 文件逐字节一致。目标处理器是虚拟的 Loom L100。Java 负责模拟 CPU 和设备。[游戏终端](production.md)默认运行 K0，使用 Java 种子编译器生成工厂程序。

## 在本地复现

使用项目的 JDK 21 和 Gradle 环境，在仓库根目录执行。第一条运行自举和双编译器对照，第二条复测普通终端、现有游戏解释器与 L100 的行为。两者均已纳入 `check`。

~~~powershell
.\gradlew.bat checkLoomBootstrapParity
.\gradlew.bat checkLoomKernel checkLoomParity
~~~

构建在 `build/loomvm-bootstrap/` 下生成 `lsc-1.exl`、`lsc-2.exl`、`lsc-3.exl`、`las-2.exl`、`las-3.exl` 和 `metrics.tsv`。单独编译一个文件时，下面的第一条命令会先完成自举，再由第三代编译器生成 `program.exl`。第二条打开普通 K0 终端，在提示符输入 `run /data/program.exl`，可以看到示例输出 `12`。如果先看到 PID，可用 `step` 继续调度。

~~~powershell
.\gradlew.bat checkLoomBootstrap "-PloomCompile=src/main/resources/data/ifn/loomos/rom/os/lib/hello.ls"
.\gradlew.bat runLoomTerminal --console=plain -q "-PloomSource=build/loomvm-bootstrap/program.exl"
~~~

`-PloomCompile` 只把指定的源码当作 `/data/input.ls`，另挂载工具链模块和标准库。它不会扫描用户目录。独立程序要在普通板上运行，还须符合普通卷和目标任务的 RAM 上限。

## 命令兼容性

| 命令 | 已验证的行为 |
| --- | --- |
| `run /home/hello.ls` | 直接运行当前源码，在内存中编译，无须事先生成文件或更换命令 |
| `lsc /home/hello.ls -o /bin/hello.exl` | 生成独立的 [LVM1 用户镜像](README.md)，编译失败保留上一次成功的文件 |
| `run /bin/hello.exl` | 只装载指定镜像。原源码被改写或从挂载卷移除后，已编译程序的行为保持不变 |
| `run /bin/hello`、`run hello` 和 `hello` | 省略后缀或通过[命令查找](guest.md#命令查找)启动 EXL。每条用户指令 1 CU，直跑 LS 源码每条 2 CU |
| `lsc /home/hello.ls -o /bin/hello.lvm` 和 `run /bin/hello.lvm` | 保留旧用法。两种后缀均校验 U 角色、封装和入口，改名不能让内核镜像以用户程序身份运行 |

普通 K0 的 `run` 和 `lsc` 共用 [Java 种子编译器](../../experiments/loomvm/java/LoomCompiler.java)。这样低配机器也能直接编译短脚本。下述自举从第二轮起关闭宿主语言服务，两条验收路径分别测试。

## 三轮构建

[验收驱动](../../experiments/loomvm/java/LoomBootstrap.java)固定 [lsc.ls](../../experiments/loomvm/toolchain/lsc.ls)、[lexer.ls](../../experiments/loomvm/toolchain/lexer.ls)、[assembler.ls](../../experiments/loomvm/toolchain/assembler.ls) 和[标准库汇编文件](languages.md#模块和标准库)的输入快照。每轮使用新会话、空白写入区和相同的 L100 ABI。前一轮产物只作为待启动的程序，客体卷中没有预制的编译器镜像。

1. Java 种子解析编译器和导入模块，生成 `lsc-1.exl`。
2. [K0 会话](../../experiments/loomvm/java/ToolchainMachine.java)启动 `lsc-1.exl`。它通过 [SVC 3…6](guest.md#用户态系统调用) 读取源码，自己完成词法分析、模块解析、函数特化、指令生成、地址回填、运行库汇编、不可达代码裁剪及 Base64 封装，提交 `/bin/output.exl`。驱动取出该文件作为 `lsc-2.exl`。
3. 仅把上一轮启动程序换为 `lsc-2.exl`，得到 `lsc-3.exl`。比较完整的规范 Base64 文件，涵盖角色、头部、入口和指令。以 137 CU/t 再执行一次第三轮。
4. 分别用第二、三代编译 [las.ls](../../experiments/loomvm/toolchain/las.ls) 和汇编器模块。比较两个独立工具，再只挂一份带前后跳转的汇编输入，运行第三代汇编器，核验产物返回 42。

每个会话会拒绝宿主源码启动、编译、解释或检查请求。驱动只提供设备、调度、镜像装载、输出收集及结果对比。汇编器支持 32 个实际操作码和数字立即数。构建内核所用的 `TEXT`、`PREPEND` 等伪指令仍由 Java 构建工具展开。

## 验收结果

- [x] 三轮正常完成，完整 U 镜像可装载。第二、三轮及更换时间片供给后的第三轮逐字节一致。两代独立汇编器也一致。
- [x] 第三代分别编译 `return 6 * 7;` 和 `return 6 * 8;`。移除源码后返回 42 和 48。第二行引入语法错误后返回行号 2，已有可写产物仍返回 48。
- [x] [兼容性测试](../../src/loomParity/java/LoomParityChecks.java)覆盖 21 个游戏解释器对照程序、36 个种子与自举编译器对照程序、18 个拒绝用例和中文输入回显。检查输出、退出值、错误路径，以及真实 ROM 示例脱离源码在 1、2、256 CU/t 下运行。用例包含递归、类、数组、模块、嵌套 finally、位运算、UTF-8、动态集合、宽整数运算与溢出、文件调用。
- [x] 测量各轮消耗。CU 中断、提交前撤销、低内存、写满卷后检查旧镜像和资源回收，撤销后可重试。组装、装载和编译由不同测试交叉验证。

以下是一次含源码注释的本地构建。注释和换行会影响需要扫描的字节数，实际数值见当次的 `metrics.tsv`。CU 包含从任务准入到退出、设备付款、内核收尾的消耗。峰值按刻边界采样堆指针和栈指针，不含独立的只读代码、128 B 上下文与系统预留，短暂的刻内峰值可能更高。

| 产物 | 供给 CU/t | 总 CU | 采样峰值 B | 代码 B | 文件 B | 结果 |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| `lsc-1.exl` | 宿主 | — | — | 63,424 | 84,588 | 成功 |
| `lsc-2.exl` | 256 | 176,259,514 | 481,808 | 92,404 | 123,228 | 0 |
| `lsc-3.exl` | 256 | 216,232,194 | 484,376 | 92,404 | 123,228 | 0 |
| 第三轮复跑 | 137 | 216,232,194 | 484,376 | 92,404 | 123,228 | 0 |
| `las-2.exl` 和 `las-3.exl` 各一次 | 256 | 46,949,404 | 475,256 | 14,452 | 19,292 | 0 |
| `return 6 * 7;` | 256 | 583,061 | 470,480 | 88 | 140 | 0 |

第二、三代编译器的完整文件 SHA-256 为 `C4733242C0C5646CDCAC0E63AB745700FAA65AB88E4AD01360247D44CEAAEA1C`。验收直接比较当次构建的字节，后续改动允许产生新的镜像。

## 开发机与游戏验证

| 配置 | 普通 K0 终端 | 自举开发机 |
| --- | ---: | ---: |
| 物理 RAM | 2,048 B | 1,049,600 B |
| 第一个任务私有数据区 | 256 B | 524,288 B |
| 单文件上限 | 16,384 B | 262,144 B |
| L100 机器码上限 | 12,272 B | 122,880 B |
| 镜像文本上限 | 16,384 B | 163,864 B |
| 会话写入区 | 16 项、64 KiB | 128 项、1 MiB |

开发机的 RAM 对应 1 KiB 板载加四张 256 KiB 卡。增大文件和代码上限需要显式选择开发配置。自举编译器为输入、符号表、待回填指令与运行库预留工作区，普通板无法容纳编译器本身。词法分析器保留 147,456 B 源文件缓冲，每个文件占用一个额外结束字节，最多 2,048 个不同的驻留名称。工具链按需链接运行库，编译小程序时可省去无关库的汇编和装载。

~~~powershell
.\gradlew.bat runLoomGuestServer -PloomGuestGameTest
.\gradlew.bat runLoomServer -PloomGameTest
~~~

第一条命令在独立 NeoForge 测试世界运行[四组原生程序 GameTest](../../src/loomGuestGameTest/java/com/covalent/ifn/loom/guesttest/LoomGuestGameTests.java)。编译器和运行库来自测试资源，开发机在后台线程加速编译，服务器线程独占世界访问。第二条命令复测 64 厂脚本、待机、拔卡、断电、恢复和生产终端的 MPM。两条命令都可加 `-PloomMpmMods=build/optional-mods`，把该目录里的可选模组及其依赖加载到测试服务器。

- `IFN_GUEST_MPM_OK` 验证真实工厂的 MPM。独立编译线程只接收只读模块和当前索引。板载 CPU 分别运行源码、种子 EXL 和自举 EXL，写入和读回带转义的 DFS 报表。另一个用户可读取报表，写入被拒绝。
- 计费测试从工厂盘读取同一份循环源码，依次直跑、用 `lsc` 编译并关闭源码服务，再用 `run /bin/calibrate` 和 `calibrate` 启动。三次均返回 42，日志 `IFN_GUEST_BILLING_OK` 显示用户执行费用依次为 94、47、47 CU。

- 单厂从 B 盘取源码，K0 内核和生成的 `.exl` 放在 A 盘。验证满盘替换失败后拔下 B 盘、重挂 A 盘，改用 2 KiB RAM 并按真实板载 2 CU/t 启动。`run /answer.exl` 打印 42、退出 42，释放任务 RAM。
- 64 座实体工厂各自拥有独立磁盘和处理器，每座同时运行两个由第三代编译的算术任务。两个 PID 均须返回 42。日志 `IFN_GUEST_FLEET_OK` 给出 64 台合计耗用与预付 CU、启动和运行刻数、活跃期每刻耗时 P95。只计硬件检查、算力扣费和 K0 推进，未计入编译、建厂、物流或整服其他系统。

测试桥只在显式的 GameTest 构建中装载。生产 JAR 包含 K0、Java 种子编译器、标准库和 LoomUtils。`assembleLoomUtils` 使用 `lsc-3.exl` 编译[八个工具](../../src/main/resources/data/ifn/loomos/rom/os/src/loomutils)，在 `build/loomvm-utils` 生成 EXL 和独立的 `metrics.tsv`。构建时按普通板的用户镜像上限解码，再对自举和种子编译器的产物运行[同一组 K0 用例](../../experiments/loomvm/java/LoomUtilsChecks.java)。自举用的开发机、测试桥与编译器 EXL 留在构建目录。第三代的 `system-bindings` 检查在关闭宿主语言服务后导入 `std/fs`、`std/time` 并独立执行。生产终端的验收见[游戏接入](production.md)。
