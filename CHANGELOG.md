# IFN 1.0 · 车间革命 / The Workshop Revolution

[中文](#中文) · [English](#english)

## 中文

**应用能源 2：集成工厂网络 · Minecraft 1.21.1 · NeoForge · 截至 1.0.2**

在测试工厂里，我们给模拟合成车间下了一单，要求把 **252 颗钻石压成 28 个钻石块**。车间中央投出了钻石块的全息影像，后墙的大屏亮起，显示这批订单的生产用时从基准的 **40 刻降到了 17 刻**，相当于 2.35 倍速。钻石一颗也没少交。省下来的 23 刻，来自工厂里运行的一段程序。

在 IFN 1.0 里，想让产线提速，你可以给车间多装几台分子装配室，也可以打开终端，写一套更快的算法。

从 0.4.7 到 1.0.2，计入可选联动，IFN 新增了 **33 种方块、5 款机柜交换机和 45 条配方**。七种车间里，四种随本体提供，另外三种随对应模组启用。

### 老存档升级前，请先备份整个世界

- **工厂磁盘会逐盘升级。** 只读浏览仍保留 LFS1。每张盘首次成功写入后会升级到 LFS2，支持空目录和修改时间。回退到仅支持 LFS1 的版本时，请同时恢复升级前的世界备份。
- **已有工厂自动获得板载硬件。** 新制控制器面板多消耗一个 AE2 1K 合成存储器，内存插槽多消耗一张 1K 工厂内存卡。使用自动合成的玩家请检查这两张旧样板。
- **正常开机需要 FE、A 槽有效启动盘和至少一张 1K 扩展内存卡。** 缺盘或内存不足时可进入只读维护模式。已接收的 ME 订单保留缓冲，恢复原盘、供电、内存和网络后可继续。普通进程在停机后需要重新启动。
- **旧脚本仍有兼容入口。** 依赖动态对象或 RPC 回调的 LS 脚本可用 `legacy 文件.ls`。旧工序继续使用 `run 文件.loom publish` 发布样板。

### 一座工厂，七种车间

在已成型的集成工厂内换上车间地板，连墙脚下的地板也一起换掉。围好墙，装上总控，接通厂内网络。喜欢自己盖厂房的玩家可以手搭，想让整座厂区自动扩建的玩家可以交给车间构造单元。

| 车间 | 标准图纸尺寸 | 能做什么 |
| --- | --- | --- |
| 弱电室 | 8×8×6 | 查看设备、厂内 IP 和联网状态，扩建厂区，增加路由容量 |
| 序列装配车间 | 8×16×8 | 多台分子装配室共用样板，为序列装配器增加并行和速度 |
| 模拟合成车间 | 32×32×32 | 放入最多 9 张物品合成样板，按批求解 |
| 模拟处理车间 | 32×32×32 | 插入熔炉、AE2 压印器等已适配的单方块机器，搭配最多 8 张处理样板 |
| 闪电处理车间 · 闪电科技 | 20×28×16，隔音版 22×30×17 | 消耗双倍闪电，每份独立判定额外主产物 |
| 超高压石化处理设备车间 · 沉浸工程 | 24×32×16 | 插入流体泵，处理有确定流体产出的精炼、发酵、压榨和混合配方 |
| 潘多拉级核心模拟处理车间 · 奥瑞科技 | 26×26×16 | 插入终极机器核心，处理确定产出的纯物品组装、原子锻造、铸造、离心和粉碎配方 |

表中尺寸含地板和顶盖。按标准图纸建造序列装配与模拟车间时，记得完整封顶。两种基础模拟车间都需要同厂的弱电室。三种联动车间还需要在同一台弱电室总控里插满三张范围卡。石化车间（`petrochemical`）按 mB 核对流体，催化剂必须按配方返还。潘多拉（`pandora`）暂不接收液体、概率或动态产出的配方。

#### 先把弱电室装满

- **厂区扩建分三档。** 工厂默认范围为 32×32×8。依次插入无线范围升级卡后，上限提高到 **48×48×9、80×80×10、96×96×16**。先插卡再扩地板，拔卡前先确认厂区仍在范围内。32 格高的模拟大厅允许显示设备装到顶下，普通设备和总控仍受厂内高度限制。
- **每格机柜 8U，每台交换机 2U。** 一格最多装四台。新增 IFN P1200、P1500、P1900、H600 和 H900P。机柜可以收纳其他设备，弱电室只给交换机供电。
- 有效弱电室里的每台交换机都能让基础转发槽翻倍，机柜交换机的电口再额外增加槽位。全厂上限为 **42 亿个路由槽**。接入设备仍须满足布线、频道和地址要求。光口与交换速率留给后续联动。

#### 让龙门架替你盖下一间

新增**车间构造单元**，每台占用 1 个频道和 1 个厂内 IP。空手潜行右击切换图纸，空手右击开工、暂停或续建。龙门架随楼层升高，绞盘吊装构件，焊枪沿工位移动，逐段验收通过后撤架。小型图纸每刻最多施工 2 步，大型图纸最多 4 步。材料齐全、服务器保持 20 TPS 时，建一间序列装配车间大约需要 19 秒。

默认由脚本向唯一的逻辑面 **α** 供料，六个物理面都不接受漏斗或管道。首次使用自动取料时，先用 `passwd` 设置工厂密码。将下方地址换成构造单元的 IP，先看还缺什么，再让它从 ME 网络取料。

```text
io/materials 192.168.0.21
io/auto -u root -p 192.168.0.21 true
```

回车后在隐藏提示中输入密码。将末尾改为 `false` 可恢复脚本供料。切换模式后仍要右击开工。缺料或断网时施工暂停，恢复后自动继续。已放对的方块不会重复扣料。

### 生产提速的三种办法

#### 1. 给序列装配器加并行

开发初期的「合成车间」更名为**序列装配车间**，保留原方块 ID。外圈屏蔽墙，内圈隔音墙。总控里的 9 个样板槽由室内分子装配室共用，同一张样板只需放一份。

每台分子装配室为室内每台序列装配器增加 1 份并行，最多增加 4 份。装配室中的加速卡每张提供 25% 速度加成，车间加成最高 2 倍，还能与常规装配器自身的加速卡叠加。常规装配器每批最多 64 份，原料和能耗仍按份结算。

#### 2. 给模拟车间写求解器

接到 ME 订单后，车间根据实际用料和批量生成一张一次性任务票，把目标排成张量表。每个样板槽都能单独选择算法。将鼠标移到「日志与收益」上，可查看本批的票号和求解结果。

- **开箱即用**的 `/os/lib/greedy.ls` 逐行求解，放好样板就能下单。
- **想再快一点**，换成 `/os/lib/descent.ls`。例如相邻两行的目标都是 3 时，一次联合运算就能同时满足两行，生产阶段从 40 刻缩短到 14 刻。
- **自己写算法**时，可填入 `/home/` 下的 `.ls` 文件路径。自动求解每张票只提交一次，失败则按基准速度生产。也可以填 `@ls`，让同厂 root 作业通过 `std/solver` 接单。手动提交的解若被拒绝，同一作业可在截止前按错误码修正并重交。

**算法只改变生产用时。** 求解和等待另计，原料、产物、模具和容器按真实配方结算。带 `!` 的行必须精确满足。任务票在 1,200 刻内没有收到合格解时，仍有效的订单回到 40 刻的基准生产时间。

分配 1 CU 时，每批最多执行 32 次。每多 1 CU，上限翻倍。例如一张把 64 个沙子烧成玻璃的熔炉样板，按 64 次处理计。每间模拟车间每刻的理论上限为 **2⁶⁴−1 次**，由所有合成 CPU 共用。实际吞吐还取决于算力、材料、能源、AE2 数值范围、合成 CPU 和存储空间。

#### 3. 用闪电驱动过载矩阵

安装闪电科技后，过载序列装配矩阵从同一张 ME 网络按批扣取闪电。每步投料消耗 **1 个高压闪电**，终装另耗 **3 个**。供料和闪电跟得上，所有步骤可以在同一刻完成。缺闪电时进度保留。

空闲时装入闪电坍缩矩阵，改用等量极高压闪电，并行上限乘以 20。单机从 16 份提升到 **320 份**，序列装配车间加满 4 份基础并行后可达 **400 份**。旧矩阵无需重搭，36 个逻辑面编号不变。成型后六面亮起玫粉色闪电环，终压时四道电弧向中心汇合。

**闪电处理车间**只接收电路板、处理器、闪电存储组件和奇点四条闪电专属工艺。每个工位最多并行 16 份。每批每步消耗 2 个高压闪电，终装另耗 6 个。每份有 **25% 概率额外获得一整份主产物**。取走保底产量后，可用 `sq.available(m, 36)` 查余量。想让厂区安静下来，记得补齐外层隔音墙、隔音顶，再把门关上。

### 厂房里能看见生产进度了

- **拼接屏幕与全息投影。** 计算机柱自动收顶，中央 3×3 投影基座展示目标物品。屏幕总成提供两路 HDMI。HDMI 1 自动显示本室的模拟订单、批量、成本和速度，HDMI 2 可由 LoomShell 的 `display` 命令写入文字。每台终端带 36 KiB 显存。
- **屏幕布线。** 总成免 IP，占 1 个频道，每块屏幕另占 2 个频道。一组最多拼 1,024 块。开头那块 14×7 的屏幕正好用掉 197 个频道。
- **墙面与照明。** 新增隔音、高强度、超净、耐压、耐压密封、耐高温和屏蔽七种墙体，同种墙面自动连接。吊顶可混用合规墙材、带旋转风扇的集成冷排和五款机灯。漫射平板可以在切石机中换成双管、格栅或环形灯。紫光射线最远投射 16 格。冷排目前只作装饰。
- **门与机箱。** 屏蔽门、玻璃门、密封门支持平滑开合与双扇联动。玩家通过且门口连续空出 12 刻后自动关门，持续红石供电可保持常开。内存插槽换上玻璃前盖，隔着盖板就能看到哪些槽装了卡。

### 工厂启动与 LoomOS K0

每座成型工厂的所有面板共用一颗 **Loom L100** 和 **1 KiB 板载内存**。板载处理器提供 2 CU/t，原有算力池继续叠加。断开算力池后，本地任务仍可运行。系统在工厂之间、同厂作业之间轮流分配算力。整数运算复用 JVM 的原生指令，减少临时对象。终端与工程师眼镜会显示 IFN 诊断码，可用 `err 1101`、`cpuinfo`、`meminfo` 排查，修复后用 `reboot` 重试。

#### LoomScript 可以编译成自己的命令

`run` 保留直接执行源码的能力。现在还可以用 `lsc` 把 LS 编译成游戏内 L100 处理器执行的 `.exl` 文件。以 root 身份打开 LoomShell，先输入 `kernel` 确认状态为 `READY`，再试试下面的命令。

```text
run /os/lib/hello.ls
lsc /os/lib/hello.ls -o /bin/hello.exl
ps
```

等编译作业显示 `DONE K0` 后，直接输入 `hello`，示例会输出 `12`。系统会依次搜索 `/os/bin` 和 `/bin`，也可以用 `run /bin/hello` 省略后缀。

- 原生 LS 直跑按需编译，每条用户指令消耗 **2 CU**，EXL 每条消耗 **1 CU**。内核、加载和设备操作另行计费。
- **LS 编译器完成自举验证。** 用 LS 编写的编译器在 K0 上编译自身，第二代和第三代生成的镜像逐字节一致。当前游戏终端的 `lsc` 仍使用 Java 种子编译器。
- 新增 `bigint`、`ubigint`、`i128`、`u128`。前两种支持最多 1,024 位十进制数字，后两种是定宽 128 位整数。大额 I/O 按设备实际能力分批执行。
- `run` 新增对 `.js` 和 `.sfm` 的识别。内置解释器支持部分 JavaScript 和 SFM 语法，可用于定时报告、库存检查和物品搬运。

#### 终端、文件与常驻服务

- 保留 nano，加入可选的 vim 编辑器，支持模式切换、选区、搜索和撤销。用 `tree` 看目录、`find` 找文件，管道和重定向可串起多条命令。`.sh` 脚本支持参数、条件分支和退出码。
- `head`、`tail`、`wc`、`tree`、`cat`、`uniq`、`sort`、`grep` 同时提供 EXL 和 LS 源码。从 `/os/src/loomutils` 复制一份，就能改写并编译自己的工具。
- 工厂文件和文本管道统一使用 UTF-8，写入不自动添加 BOM。LS、JS、SFM 和 Shell 脚本兼容开头的 UTF-8 BOM 和 LF、CRLF、CR 换行。未修改就保存会保留原文，非法编码会报 `E_ENCODING`，写入失败保留旧文件。
- 用 `service list` 查看服务，用 `ps`、`top` 查看任务，`pause`、`resume`、`send` 管理作业。关闭终端后任务继续运行。`service enable` 设置下次开机自启，`service start` 立即启动。重启后自启脚本从头执行。
- `httpd`、`gitd` 和 `dfsd` 默认关闭，只通过游戏内网络提供只读访问。跨厂调用需由接收方放行。新增分布式文件存储服务器控制器原型，每台独立保存文件，暂不自动复制。

#### MPM 与附属接口

系统随附 **11 个标准库模块**，覆盖 AE2、设备、搬运、序列装配、求解、文件、文本行、进程、网络、环境和时间。其中 `std/lines` 可以逐行处理 UTF-8 文本，`std/solver` 用来领取任务、读取张量和提交解。MPM 新增 HTML 页面生成与本地 Git 历史，可查看改动、提交和恢复脚本。

在 LoomShell 输入 `mpm index` 查看已注册的包，用 `mpm info @1` 查第一个包的函数、权限与算力消耗。安装对应模组后，可查询模块化路由器、神化刷怪笼、敌对神经网络和热力设备的状态。热力适配仍为实验性功能。`immersive_engineering` 与 `oritech` 两个包还可查询设备端口、配置桶和电容器的方向，或切换多输入机器的进料模式。

附属作者可以通过实验性的 `ComputeProvider` 接口，让已获池位的 AE2 节点提供算力。同一设备每刻的额度由各工厂共享。附属还可以注册新的车间、地板、墙材、顶板和单方块配方适配器，定义厂内网络提供者和自有线缆。

### 联网、佩戴与可靠性修复

- 网络工程师眼镜支持 Curios 头部饰品槽，可与头盔同时佩戴并查看实时网络状态。摘下或禁用饰品槽后面板消失。未安装 Curios 时仍可使用头盔槽。
- 求解器路径框去掉文字阴影，加深字色，提高「应用」按钮对比度。蓝色描边标出当前输入框。
- DHCP 更新网关或前缀后，保留原 IP 的设备也会刷新网关和掩码。`/25` 到 `/30` 的建议地址池避开网络地址、网关和广播地址。修正无线频率控件重叠与英文掩码标签截断。
- 修复工厂磁盘在强制存档时反复触发区块保存的问题。序列装配机拒收仍装有物品或流体的 ME 存储元件，避免消耗订单恢复单元。

### 版本沿革与移植进度

**从 0.4 系列带来的更新。** 0.4.8 重排路由器和租约列表，区分自动领取与应用网段，ME 过载集成工厂控制终端支持右击打开 ME 存储、潜行右击进入 LoomShell，也能通过左侧按钮切换。0.4.9 修正交换机之间的线缆频道读数。0.4.10 将《计算机网络》扩写为中英双语、12 章、100 页，支持目录跳转和返回。

**1.0.1 → 1.0.2。** 上述功能在 1.0.1 开发周期内陆续加入。1.0.2 统一了构建文件名和模组内的版本号，游戏逻辑与 1.0.1 最后一版开发构建一致。

**Minecraft 1.20.1 Forge 移植已启动。** 独立开发版已在 Java 17 测试服务器上验证 K0 启动、用户程序执行、眼镜合成与佩戴。工厂、车间、终端和完整网络功能仍在移植中。请只用独立新世界测试，勿用它打开现有工厂存档。

**游戏手册**　[车间图纸与求解器](src/main/resources/assets/ifn/ae2guide/_zh_cn/factory/workshops.md) · [LoomShell](src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/os.md) · [LS 标准库](src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/libraries.md) · [工厂使用手册](docs/loomvm/production.md)

**开发资料**　[编译器自举](docs/loomvm/bootstrap.md) · [性能测试记录](docs/loom-performance.md) · [外部算力](docs/compute-api.md) · [车间扩展](docs/workshop-api.md) · [厂内网络](docs/network-api.md) · [MPM](docs/mpm-api.md)

## English

**Applied Energistics 2: Integrated Factory Network · Minecraft 1.21.1 · NeoForge · Through 1.0.2**

We asked a simulated crafting workshop to turn **252 diamonds into 28 diamond blocks**. A hologram of the block appeared in the middle of the room. The screen on the back wall showed **17 ticks of production time**, a 2.35× speedup over the 40-tick baseline. The recipe still used every diamond. A program running inside the factory saved those 23 ticks.

In IFN 1.0, you can speed up a production line by installing more Molecular Assemblers, opening a terminal and writing a better solver, or doing both.

Since 0.4.7, IFN has added **7 workshop types, 33 blocks, 5 rack switches and 45 recipes**, including optional integrations. Four workshops ship with the base mod. Three more unlock with their respective mods.

### Back up your world before upgrading

- **Factory disks upgrade individually.** Reading an LFS1 disk leaves it unchanged. The first successful write upgrades it to LFS2, which stores empty directories and modification times. Restore your world backup if you roll back to a version that only reads LFS1.
- **Existing factories gain onboard hardware automatically.** New controller panels require one additional AE2 1K Crafting Storage. New memory slots require one additional 1K factory memory card. Check both autocrafting patterns.
- **Normal startup requires FE, a valid boot disk in A and at least one 1K expansion card.** Missing media or insufficient memory opens read-only maintenance mode. Accepted ME orders retain their buffers and can resume once the original disk, power, memory and network are back. Ordinary processes must be restarted after shutdown.
- **Older scripts have a compatibility path.** Use `legacy file.ls` for dynamic objects or RPC callbacks. Existing workflows still publish patterns with `run file.loom publish`.

### One factory, seven workshops

Replace a rectangle of factory floor with workshop flooring, including the blocks under the walls. Build the walls, install the controller and connect the factory network. You can build by hand or let a Workshop Construction Unit handle the next expansion.

| Workshop | Standard blueprint | What it does |
| --- | --- | --- |
| Network Room | 8×8×6 | Lists devices, factory IPs and connection states. Expands the factory and its routing capacity. |
| Sequence Assembly | 8×16×8 | Pools patterns across Molecular Assemblers and boosts the speed and parallel capacity of sequence assemblers. |
| Simulated Crafting | 32×32×32 | Accepts up to nine item crafting patterns and solves each batch. |
| Simulated Processing | 32×32×32 | Takes one supported single-block machine such as a furnace or AE2 Inscriber and up to eight processing patterns. |
| Lightning Processing · AE2 Lightning Tech | 20×28×16 or 22×30×17 with soundproofing | Spends double the lightning for an independent chance of extra primary output per craft. |
| Ultra-High-Pressure Petrochemical · Immersive Engineering | 24×32×16 | Takes a Fluid Pump. Supports selected refinery, fermenter, squeezer and mixer recipes with deterministic fluid outputs. |
| Pandora-Class Core Simulation · Oritech | 26×26×16 | Takes an Ultimate Machine Core. Supports deterministic item-only assembly, atomic forging, foundry, centrifuge and pulverizer recipes. |

Dimensions include the floor and roof. Standard sequence assembly and simulation blueprints require a complete roof. Both base simulation workshops need a network room in the same factory. All three optional workshops require three range cards in a single network room controller. Petrochemical processing (`petrochemical`) checks exact mB quantities and catalyst returns. Pandora (`pandora`) excludes fluids, chance outputs and dynamic results.

#### Expand from the network room

- **Range cards unlock three upgrades.** The default 32×32×8 limit expands to **48×48×9, 80×80×10 and 96×96×16**. Install cards before expanding and check the footprint before removing a card. Display equipment can reach the roof of a 32-block simulation hall. Controllers and ordinary devices still obey the factory height limit.
- **Each 8U rack block holds four 2U switches.** Choose from IFN P1200, P1500, P1900, H600 and H900P. Racks can hold other equipment, but the network room only powers switches.
- Each switch in a working network room doubles the base forwarding slots. Copper ports on rack switches add more slots, up to **4.2 billion routing slots** per factory. Devices still need wiring, channels and addresses. Optical ports and switching rates are reserved for future integrations.

#### Put a gantry to work

The **Workshop Construction Unit** uses one channel and one factory IP. Sneak and right-click with an empty hand to choose a blueprint. Right-click to start, pause or resume. The gantry rises with each floor, hoists lift components and welding heads move between stations. The rig retracts after inspection. Small blueprints allow two construction steps per tick, large ones four. With materials ready at 20 TPS, a sequence assembly workshop takes about 19 seconds.

By default, scripts feed the unit through its only logical face, **α**. Hoppers and pipes cannot insert items on any side. Set the factory password with `passwd` before enabling automatic supply. Substitute the unit’s IP below to check materials and switch to ME sourcing.

```text
io/materials 192.168.0.21
io/auto -u root -p 192.168.0.21 true
```

Enter the password at the hidden prompt. Use `false` to return to script supply. Changing the setting leaves an idle builder idle. Right-click to start. It waits for missing materials or a lost connection, resumes when they return and skips correctly placed blocks without charging twice.

### Three ways to speed up production

#### 1. Run more assemblies in parallel

The workshop introduced as the Crafting Workshop during development is now the **Sequence Assembly Workshop** and keeps its block ID. Use shielded walls outside and soundproof walls inside. All Molecular Assemblers in the room share the controller’s nine pattern slots. One copy of each pattern is enough.

Each Molecular Assembler adds one parallel craft to every sequence assembler in the room, up to four extra crafts. Each speed card in a Molecular Assembler adds 25% speed, up to a 2× room bonus. That stacks with an ordinary assembler’s own cards. Ordinary assemblers cap out at 64 crafts per batch and pay materials and energy per craft.

#### 2. Write a solver

For each ME batch, the workshop issues a single-use ticket and builds a target table from the actual inputs and quantities. Each pattern slot can use a different solver. Hover over the log and rewards label to inspect the ticket and its result.

- **Start with** `/os/lib/greedy.ls`. It works row by row and runs as soon as you submit an order.
- **Try** `/os/lib/descent.ls`. When two adjacent targets are both 3, a single shared operation satisfies both rows and cuts production from 40 ticks to 14.
- **Write your own** `.ls` file under `/home/` and enter its path. Automatic solvers submit once per ticket and fall back to baseline speed on failure. Alternatively, enter `@ls` to let a root job in the same factory claim tickets through `std/solver`. If a manual solution is rejected, the same job can use the error code to revise and resubmit it before the deadline.

**Solvers only change production time.** Waiting and computation take additional time. The recipe determines inputs, outputs, molds and container returns. Rows marked `!` require an exact match. If 1,200 ticks pass without a valid solution, an order that is still valid falls back to 40 ticks of production.

One CU allows up to 32 operations per batch. Each additional CU doubles that allowance. A furnace pattern that smelts 64 sand into glass counts as 64 operations. All crafting CPUs share a theoretical limit of **2⁶⁴−1 operations per workshop per tick**. Available compute, materials, power, AE2 numeric limits, crafting CPUs and storage still constrain throughput.

#### 3. Power the overload matrix with lightning

With AE2 Lightning Tech installed, the Overload Sequence Assembly Matrix draws lightning from its own ME grid per batch. Each input step costs **one high-voltage bolt** and final assembly costs **three more**. A fully supplied batch can finish in a single tick. The matrix holds its progress if it runs out of lightning.

Insert a Lightning Collapse Matrix while idle to switch to the same number of extreme-high-voltage bolts and multiply parallel capacity by 20. The standalone limit rises from 16 to **320 crafts**, or **400** with the full four-craft workshop bonus. Existing matrices keep their structure and 36 logical face numbers. Pink lightning rings wrap all six faces and four arcs meet during final compression.

The **Lightning Processing Workshop** accepts only the four lightning sequences for circuit boards, processors, lightning cell components and singularities. Each workstation runs up to 16 crafts in parallel. Each batch consumes two high-voltage bolts per input step and six more at assembly. Every craft rolls a **25% chance of an extra full set of primary products**. Use `sq.available(m, 36)` after collecting the guaranteed output. To silence the thunder, finish the outer soundproof walls and roof, then close the doors.

### See what the factory is doing

- **Displays and holograms.** Compute columns cap themselves. A central 3×3 projector base shows the target item. HDMI 1 shows batch size, cost and speed from the room’s simulation controller. HDMI 2 accepts text from LoomShell’s `display` command. Each terminal has 36 KiB of VRAM.
- **Display wiring.** A hub needs one channel and no IP. Each panel costs two more channels. Tile up to 1,024 panels per group. The 14×7 screen in the diamond example uses 197 channels.
- **Walls and lighting.** Soundproof, reinforced, cleanroom, pressure-resistant, sealed pressure-resistant, heatproof and shielded walls connect to matching neighbors. Mix approved ceiling blocks with spinning radiator fans and five lighting designs. A stonecutter converts flat lights into twin tubes, grids or rings. Violet beams reach up to 16 blocks. Radiators are decorative.
- **Doors and memory slots.** Shielded, glass and sealed doors open smoothly and work in pairs. Once a player passes, doors close after 12 clear ticks. A continuous redstone signal holds them open. Glass fronts reveal which memory slots are occupied.

### Factory startup and LoomOS K0

Each formed factory shares one **Loom L100** and **1 KiB of onboard RAM** across its panels. The onboard processor supplies 2 CU/t. Pooled compute adds to that capacity. Local jobs can run without the external pool. Scheduling rotates between factories and among their jobs. Integer operations use JVM primitives to reduce temporary allocations. Terminals and goggles report IFN diagnostic codes. Try `err 1101`, `cpuinfo` and `meminfo`, then `reboot` after repairs.

#### Compile LoomScript into a command

Keep using `run` for source files or use `lsc` to compile LS into an `.exl` executable for the in-game L100. Open LoomShell as root and check that `kernel` reports `READY`.

```text
run /os/lib/hello.ls
lsc /os/lib/hello.ls -o /bin/hello.exl
ps
```

When the compiler job reports `DONE K0`, type `hello` to get `12`. The shell searches `/os/bin` before `/bin`. You can also omit the extension in `run /bin/hello`.

- On-demand native LS costs **2 CU per user instruction**. EXL costs **1 CU**. Loading, kernel work and device requests are billed separately.
- **The LS compiler passed its bootstrap check.** The compiler written in LS compiled itself on K0. Its second- and third-generation images were byte-for-byte identical. In-game `lsc` still uses the Java seed compiler.
- New integer types include `bigint` and `ubigint` for up to 1,024 decimal digits, plus fixed-width `i128` and `u128`. Large I/O requests are split into batches that devices can handle.
- `run` recognizes `.js` and `.sfm`. The built-in interpreters support subsets of JavaScript and SFM for periodic reports, inventory checks and item transfers.

#### Shell, files and services

- Keep nano or use the optional vim editor with modes, selection, search and undo. Browse with `tree`, search with `find` and combine commands with pipes and redirection. Shell scripts support arguments, conditionals and exit codes.
- `head`, `tail`, `wc`, `tree`, `cat`, `uniq`, `sort` and `grep` ship as EXL programs with LS source. Copy files from `/os/src/loomutils` to customize and recompile them.
- Factory text files and pipelines use UTF-8. Writes add no BOM. LS, JS, SFM and shell scripts accept a leading UTF-8 BOM and LF, CRLF or CR endings. Saving without edits preserves the text. Invalid encoding raises `E_ENCODING`. Failed writes leave the existing file intact.
- Use `service list` to check services and `ps` and `top` to inspect jobs, then `pause`, `resume` or `send` to manage them. Jobs keep running when you close the terminal. `service enable` registers a startup script and `service start` runs it now. Startup scripts run from the beginning after a reboot.
- `httpd`, `gitd` and `dfsd` default to off and provide read-only services on the in-game network. Cross-factory calls require a firewall rule at the destination. Each prototype distributed file storage controller holds its own files without automatic replication.

#### MPM and add-on support

The **11 standard modules** cover AE2, devices, transfers, sequence assembly, solvers, files, text lines, processes, networking, environment and time. Use `std/lines` to process UTF-8 text line by line and `std/solver` to claim tickets, read tensors and submit solutions. MPM adds HTML generation and local Git history for inspecting, committing and restoring scripts.

Run `mpm index` in LoomShell to list registered packages. Use `mpm info @1` to check the first package’s functions, permissions and compute costs. Packages can query Modular Routers, Apotheosis spawners, Hostile Neural Networks and experimental Thermal devices when installed. The `immersive_engineering` and `oritech` packages can inspect ports, configure barrel and capacitor sides or change input modes on multi-input machines.

Add-on authors can supply compute through the experimental `ComputeProvider` API on an AE2 node admitted by a pool connector. All factories share the device’s per-tick allowance. Add-ons can also register workshops, floors, walls, ceiling blocks and single-block recipe adapters, and define factory network providers and cables.

### Network, equipment and reliability fixes

- Network Engineer Goggles now work in an active Curios Head slot alongside a helmet. Removing them or disabling the slot hides the overlay. The vanilla helmet slot still works without Curios.
- Solver paths use darker text without a shadow, a blue focus outline and a higher-contrast Apply button.
- DHCP refreshes the gateway and mask even when a device keeps its IP. Suggested pools for `/25` through `/30` avoid the network, gateway and broadcast addresses. Wireless frequency controls no longer overlap, and the English Netmask label fits.
- Forced saves no longer trigger repeated chunk saves from factory disks. Sequence machines reject ME cells that still hold items or fluids, protecting order recovery cells.

### Version history and port status

**Changes carried over from 0.4.** Version 0.4.8 reorganized the router and lease list, separated automatic subnet selection from applying a subnet, and updated the overloaded terminal. Right-click for ME storage, sneak and right-click for LoomShell, or switch with the left toolbar button. Version 0.4.9 corrected channel readings between switches. Version 0.4.10 expanded *Computer Networks* to 12 chapters and 100 pages in English and Chinese, with clickable navigation.

**1.0.1 → 1.0.2.** The features above landed during development of 1.0.1. Version 1.0.2 updates the artifact name and in-game version. Gameplay matches the final 1.0.1 development build.

**The Minecraft 1.20.1 Forge port is underway.** The separate development build has passed Java 17 server tests for K0 boot, user programs, crafting goggles and equipping them. Factories, workshops, terminals and the full network are still being ported. Test only in a fresh, separate world and keep existing factory saves on their original version.

**Guides**　[Blueprints and solvers](src/main/resources/assets/ifn/ae2guide/factory/workshops.md) · [LoomShell](src/main/resources/assets/ifn/ae2guide/loom/os.md) · [LS libraries](src/main/resources/assets/ifn/ae2guide/loom/libraries.md) · [Factory manual](docs/loomvm/production.md)

**Developer notes**　[Compiler bootstrap](docs/loomvm/bootstrap.md) · [Performance tests](docs/loom-performance.md) · [Compute](docs/compute-api.md) · [Workshops](docs/workshop-api.md) · [Factory networks](docs/network-api.md) · [MPM](docs/mpm-api.md)

# IFN 0.4.7 · 泛洪攻击 / Flood Attack

## 中文

1. 链路风暴期间，附魔台的符文会绕着目标的脑袋旋转。追击引爆或风暴到期时，符文会伴随电火花向外迸开。
2. 死于链路风暴的玩家会收到专属死亡消息，显示引爆者的名字。
3. 新增三个进度「真让人头大」「知识的沉重令人安心」和「果然沉重啊」。

## English

1. Enchanting table glyphs orbit the target’s head during Link Storm. They burst outward with sparks on a follow-up hit or when the storm expires.
2. Link Storm deaths now name the attacker in a custom flood attack message.
3. Added three advancements, “What a Headache”, “The Comforting Weight of Knowledge” and “Heavy Reading Indeed”.

# IFN 0.4.6 · 链路风暴平衡调整 / Link Storm balance

## 中文

链路风暴每级附魔使目标的头部放大 6%，最多放大 60%，持续时间延长至每级 0.5 秒。《计算机网络》自带的链路风暴 X 持续 5 秒，期间再次命中会引爆风暴并重新计时。

## English

Each level of Link Storm now increases head size by 6%, up to 60%, and lasts half a second per level. The book’s Link Storm X lasts five seconds. Another hit during that time detonates the storm and resets the timer.

# IFN 0.4.5 · 链路风暴与重锤 / Link Storm and mace upgrades

## 中文

1. 链路风暴每级附魔使目标头部放大 20%，持续一个游戏刻。附魔 X 使头部变成原来的三倍，持续半秒。旁观玩家也能看到变化。
2. 风暴从 I 级开始，到期时造成效果等级 × 2 点魔法伤害。持续期间再次命中会先按当前等级引爆，再升一级并重置计时，最高 255 级。广播域波及的敌人也会获得风暴。
3. 《计算机网络》现在可以像重锤一样从高处发动重击，支持致密、破甲和风爆，创造模式满附魔版也包含这三种附魔。把书放在旋风棒上方即可合成重锤。

## English

1. Each Link Storm enchantment level increases head size by 20% and adds one tick of duration. At X the target’s head triples in size for half a second. Other players can see the change too.
2. The storm starts at level I and deals twice its current level in magic damage on expiry. Another hit detonates the current storm before raising its level and resetting the timer. The cap is 255. Broadcast Domain spreads the storm to enemies caught in the hit.
3. Computer Networks gains the mace’s falling smash and accepts Density, Breach and Wind Burst. The fully enchanted creative edition includes all three. Craft a mace by placing the book above a breeze rod.

# IFN 0.4.4 · 《计算机网络》 / Computer Networks

## 中文

1. 在福鲁伊克斯级序列装配器中，用书与笔、126 个墨囊和一台交换机装订《计算机网络》。右键阅读八页中英双语内容，合成顺序收录在指南的生产配方表中。
2. 这本书拥有 7 点基础攻击伤害和 12,500 点耐久，攻速和破盾能力与钻石斧相同。手持时移速降低 20%。初始附魔为锋利 X、抢夺 III 和链路风暴 X。铁砧允许锋利、节肢杀手和亡灵杀手共存，拒绝经验修补。
3. 链路风暴使目标减速、头部变大，暂时只能近战。两种宝藏附魔可从战利品和图书管理员处获取。广播域最多波及三个敌人，知识的沉重让目标替你承担减速。创造模式另有满附魔版。

## English

1. Bind Computer Networks in a Fluix Sequence Assembler with a book and quill, 126 ink sacs and a network switch. Right-click to read eight pages in English or Chinese. The production guide lists all steps.
2. The book has 7 base attack damage, 12,500 durability and the attack speed and shield disable of a diamond axe. Holding it slows you by 20%. It comes with Sharpness X, Looting III and Link Storm X. An anvil allows Sharpness, Bane of Arthropods and Smite together. Mending is excluded.
3. Link Storm slows targets, enlarges their heads and temporarily forces melee combat. Find two treasure enchantments in loot or through librarian trades. Broadcast Domain hits up to three nearby enemies. The Weight of Knowledge transfers your movement penalty to the target. Creative mode includes a fully enchanted edition.

# IFN 0.4.3 · 无线网络与频道重算 / Wireless networking and channel updates

## 中文

1. 路由器新增路由、桥接两种模式。路由模式独立划分子网，内置 DHCP，固定占用一个上行频道。桥接模式沿用上游 DHCP，空闲占用一个频道，转发时共占两个，每个游戏刻为一台设备转发。
2. 交换机向上游汇总下游设备。交换机自身使用一个上行频道，路由器按下游设备的实际需求计算配额。
3. 新增 L3、L6、L9 和 MAX 无线路由器，分别提供 8、16、32 和 128 个无线频道，另有两个有线名额。手持无线网卡右键设备安装，空手蹲下右键取回。范围升级卡扩大覆盖半径，极速升级卡免除按距离计算的接入延迟。
4. 安装闪电科技后，可使用闪电频道卡、过载无线路由器、过载无线根服务器和过载集成工厂控制终端。制造过载根服务器会消耗整座过载序列装配矩阵。
5. 过载根服务器支持跨维度无线接入、DHCP、DNS、供电和算力池汇集。域管理员可以在过载终端输入 ls /net 查看工厂，通过路由器 IP 访问文件，蹲下右键打开 ME 存储。
6. 大型 ME 网络复用连接列表和寻路顺序。接入设备时，在线 DHCP 可以在本轮频道计算前发放地址。工厂和池化网络会跳过分配结果相同的重复写入。
7. 将英文界面、物品提示、工程师眼镜、LoomShell 和指南随模组一起打包。切换游戏语言即可使用。

## English

1. Routers now support routing and bridging. Routing creates a subnet with its own DHCP service and uses one uplink channel. A bridge uses upstream DHCP and one channel while idle. It uses two channels while forwarding for one device per tick.
2. Switches aggregate their downstream devices onto one uplink channel. The parent router counts downstream demand against its own budget.
3. L3, L6, L9 and MAX wireless routers provide 8, 16, 32 and 128 wireless channels respectively, plus two wired slots. Use a Wireless Network Card on a device to install it. Sneak-use an empty hand to retrieve it. Range and Instant upgrades extend coverage and remove connection delay.
4. Lightning Tech adds frequency matching, an overloaded wireless router, a wireless root server and a domain terminal. Crafting the overloaded root consumes the entire overload assembly matrix.
5. The overloaded root provides cross-dimensional wireless access, DHCP, DNS, power and pooled compute. Domain administrators can list factories with ls /net and access files by router IP. Sneak-use the terminal to open ME storage.
6. Large ME grids reuse connection snapshots and path discovery order. Active DHCP servers can assign addresses before the first channel calculation. Factory and pool networks skip redundant channel writes.
7. English UI text, tooltips, goggles, LoomShell messages and guides ship in the mod JAR. Select English in the game language settings.

# IFN 0.4.2 · 网络调配工具 / Network Configurator

## 中文

1. 主手持网络调配工具，蹲下滚动滚轮切换 IP 配置、扳手和 MAC 存储。悬停可查看模式、待分配地址和已记录的 MAC。
2. MAC 存储模式下蹲下右键读取设备地址。两种 DHCP 界面新增保留时按背包顺序自动填入 MAC，在输入框上滚动滚轮可切换。
3. 扳手拆下的设备显示保留的 MAC。记录池连接器的 ME 内存卡显示连接器类型、池位、坐标、维度和已保存的 MAC。

## English

1. Sneak and scroll with the Network Configurator in your main hand to switch between IP configuration, wrench and MAC storage. Hover to see its mode, pending address and saved MAC.
2. Sneak-right-click in MAC storage mode to record a device address. Both DHCP screens prefill new reservations in inventory order. Scroll over the MAC field to cycle through saved addresses.
3. Dismantled devices display their retained MAC. ME Memory Cards show the linked connector type, capacity, position, dimension and saved MAC when available.

# IFN 0.4.1 · DHCP 租约与设备身份 / DHCP leases and device identity

## 中文

1. 独立 DHCP 服务器需要先配置地址池。工厂 DHCP 单元会显示默认地址池，范围为厂内的 `.7` 到 `.254`。
2. 手动指定池内地址前需要先排除该地址。新增排除项会解除已有租约。修复重复静态地址只在一端显示冲突的问题。
3. DHCP 租约页可查看设备、坐标、IP 和租期。网络工程师眼镜显示 MAC 地址，ME 内存卡可记录 MAC 地址。
4. 普通拆除会释放租约，使用扳手或 Mekanism 纸箱搬迁可保留 MAC。按住 Ctrl 和 Shift 拆除已保留地址的设备，可同时取消保留。
5. 修复网络配置工具的界面和玉重复显示线缆频道的问题。

## English

1. Standalone DHCP servers require a configured pool. Factory DHCP units show their default pool, from `.7` through `.254` on the factory subnet.
2. Exclude a pooled address before assigning it manually. New exclusions release existing leases. Both devices now report a conflict when they share a static address.
3. The DHCP lease view shows devices, coordinates, IP addresses and lease times. Network Engineer Goggles display MAC addresses, and ME Memory Cards can store them.
4. Breaking a device releases its lease. A wrench or a Mekanism Cardboard Box preserves its MAC address during relocation. Hold Ctrl and Shift while breaking a reserved device to remove its reservation.
5. Fixed the network configuration tool screen and duplicate cable channel counts in Jade.

# IFN 0.4.0 — 网络、池化与 LoomOS / Networking, pooling and LoomOS

## 中文

1. 新增 ME DNS 服务器。打开面板即可建立域、添加或删除主机 A 记录；父域和子域可由不同服务器管理，重叠时优先查询更具体的域。
2. LoomShell 新增 `resolve`。`ping`、无线终端的 `ssh`、跨厂会话与隧道都可使用域名。脚本也能用 `dns:` 选择器定位厂内设备。
3. ME 路由器可配置 `/1` 至 `/30` 的子网掩码。地址分配按掩码识别网段、网关和广播地址；自动领取网段仍使用 `/16`。
4. 网络配置面板统一使用四段式 IPv4 输入框，支持逐段编辑、句点跳段和粘贴完整地址。路由器面板还可粘贴带前缀长度的网段。
5. 同一虚拟池的普通与过载连接器可相邻组成最多九口的以太链路。设备侧共用频道源并合计在线端口的池位，各端口仍需独立上行。池化控制器会标出参与链路的端口。
6. LoomOS 新增 MPM 包管理器。用 `mpm index` 查看本次会话的包编号，`mpm info` 查看版本与接口，`mpm import` 获取导入语句。Shell 和 nano 会补全已登记的工具与库成员。
7. 新增启动盘环境变量。用 `env` 查看变量，root 可设置自己的变量；Shell 可通过 `$MPM` 调用包管理器，脚本可通过 `std/env` 读取配置。
8. 开放 MPM 扩展注册 API。附属模组可声明包名、版本、Shell 工具和脚本函数，将自己的设备操作提供给工厂。
9. 新增 Mekanism Generators 裂变反应堆控制包。可按端口 IP 查询温度、启停反应堆，或设置目标温度和燃烧率上限。
10. 新增 `factory-reset`。本机所有者确认后可重置启动盘、自建账户设置、会话、作业、已发布样板和软件路由，并保留 B 数据盘。
11. 脚本订单的材料数量、传输进度、等待数量和序列投取料支持有符号 64 位正整数。实际搬运按内存带宽分批执行；`power send` 也接受 64 位数量。
12. 修正序列装配的分批投料。脚本按整步请求的数量确定并行倍率；即使内存带宽一次只够送一部分，也能按原倍率继续。配方显示使用 α、β 等逻辑面标记。
13. 拆除工厂时，超大订单缓冲按物品种类封装为可由 ME 读出的回收元件，避免散落大量物品实体。
14. 启动盘的玻璃、序列装配和跨厂库存服务示例改用厂内 IP 指定机器，可从 `devices` 查到要使用的地址。
15. 修复 DHCP 服务器、交换机、池控制器、机柜存储与并行单元及序列装配器放置后的面板朝向。
16. 相邻工厂地板现在共用外框，增减地板时边缘会随轮廓更新。
17. 网络工程师眼镜新增立体佩戴模型。看向或移开设备时，面板、文字和物品图标一起淡入淡出。
18. 重绘网络配置工具、IP 配置器和工厂配件图标；无线访问终端改用接近 AE2 原版无线终端的外形。
19. 六档工厂数据存储元件、组件和外壳按 AE2 的方式命名。驱动器显示元件容量或自定义名称，统一中文物品名中 ME 前缀的间距。
20. 缩小了高级技术顾问的模型和碰撞范围，换用了橡皮鸭挤压音效。
21. 更新了大部分教程文本，现在这更能被人类看懂了。

## English

1. Added the ME DNS Server. Its panel lets you create a zone and add or remove host A records. Parent and child zones can use different servers. The most specific zone answers a query.
2. Added `resolve` to LoomShell. `ping`, wireless `ssh`, cross-factory sessions and tunnels accept domain names. Scripts can select a local device with `dns:`.
3. ME routers accept subnet masks from `/1` through `/30`. Address allocation derives the network, gateway and broadcast addresses from the mask. Automatic subnet claims still use `/16`.
4. Network configuration screens use four-part IPv4 fields. Edit individual octets, advance with a period or paste a complete address. The router also accepts a pasted network with its prefix length.
5. Adjacent standard and overload connectors in the same pool can form an Ethernet link of up to nine ports. They share a device-side channel source and combine online slot budgets. Each port still needs its own uplink. The pool controller marks linked ports.
6. Added the MPM package manager. Use `mpm index` for session package numbers, `mpm info` for versions and interfaces, and `mpm import` for import statements. Shell and nano complete registered tools and library members.
7. Added boot-volume environment variables. Use `env` to inspect them or set custom values as root. Shell can invoke the package manager through `$MPM`, and scripts can read configuration through `std/env`.
8. Opened the MPM registration API to addons. Authors can declare package names, versions, shell tools and script functions to expose machine operations to factories.
9. Added a Mekanism Generators fission reactor package. Use the port IP to read temperature, start or stop the reactor, or set a temperature target and burn-rate limit.
10. Added `factory-reset`. After confirmation, the local owner can reset the boot volume, credentials, sessions, jobs, published patterns and software routes. Data volume B is preserved.
11. Script orders accept positive signed 64-bit quantities for ingredients, transfer progress, wait targets and sequence I/O. Transfers advance in chunks according to memory bandwidth. `power send` also accepts 64-bit quantities.
12. Fixed batch sizing for scripted sequence assembly. The full step request sets the multiplier even when bandwidth splits delivery across several transfers. Recipes use logical face labels such as α and β.
13. When a factory is dismantled, oversized order buffers are packed by item type into ME-readable recovery cells to avoid spawning large numbers of item entities.
14. The boot volume’s glass, sequence assembly and cross-factory stock service examples now select machines by their factory LAN IP. Find the actual address with `devices`.
15. Fixed placement facing for DHCP servers, switches, pool controllers, cabinet storage and parallel units, and sequence assemblers.
16. Adjacent factory floor tiles share an outer frame. Its edges follow the footprint as tiles are added or removed.
17. Network Engineer Goggles have a worn 3D model. The panel, text and item icons fade together when looking at or away from a device.
18. Redrew the network tools, IP configurator and factory accessories. The wireless access terminal now follows the shape of AE2’s wireless terminal.
19. All six factory data storage cell tiers, their components and the housing follow AE2 naming conventions. Drives show the cell capacity or its custom name. Chinese item names use consistent spacing after the ME prefix.
20. Reduced the Senior Technical Consultant’s model and hitbox and replaced its sound with a rubber-duck squeak.
21. Rewrote most of the guide. Humans should have an easier time reading it now.

# IFN 0.3 — LoomOS MPM、工厂地板与工程师眼镜 / MPM, factory floors and goggles

## 中文

- LoomOS 新增 MPM 会话索引、启动盘环境变量和附属模组注册 API。安装 Mekanism Generators 后，可从 Shell 或 LoomScript 启停裂变反应堆并设置目标温度。
- 修复主网 DHCP、交换机、池控制器、机柜式存储与并行单元及序列装配器放置时面板固定朝北的问题。
- 相邻工厂地板现在共用外边框。拆除或补回地板时，边框会随之更新。
- 工程师眼镜新增立体佩戴模型，设备信息面板会在看向设备和移开视线时淡入淡出。更新了眼镜、无线终端等物品的图标。
- 六档工厂数据存储元件、组件和外壳采用 AE2 的命名规则。驱动器也会显示元件容量或玩家给它取的名字。

## English

- LoomOS adds an MPM session index, boot-volume environment variables and a native addon API. With Mekanism Generators installed, shell tools and scripts can start, stop and regulate fission reactors.
- Fixed placement facing for the network DHCP server, switch, pool controller, cabinet-style storage and parallel units, and sequence assemblers.
- Adjacent factory floors share an outer border that updates as tiles are added or removed.
- Engineer goggles now have a worn 3D model. Their HUD fades in when you look at a device and fades out when you look away. Several item icons have been redrawn, including the goggles and wireless terminal.
- All six tiers of factory data storage cells, their components and the housing now follow AE2 naming conventions. Drives display the cell’s tier or its custom name.

# IFN 0.2 — LoomShell / nano

## 中文

- 修复在 nano 输入 `E` 时触发背包快捷键、意外关闭编辑器的问题。
- 补全现在会解释函数的用途和返回值。nano 根据光标位置推荐关键字、作用域内的变量、类、方法和已引入的库成员。用 ↑↓ 选中候选，按 Tab 插入，或按 Alt＋数字直选。
- 按 IP 选择设备时可拖动旋转模型、滚轮缩放。选择方向会让对应面朝向玩家。输入 `.slot(` 可点选该面开放的物品槽，把实际槽号写入脚本。Mekanism、AE2 压印器和常见原版容器支持机器面板预览，其他设备显示端口槽位网格。

## English

- Fixed the inventory key closing nano when typing `E`.
- Completions now explain what functions do and what they return. Nano suggests keywords, in-scope variables, classes, methods and imported library members at the cursor. Select with the arrow keys and press Tab to insert, or use Alt + a number to pick a row.
- Select a device by IP to preview its model. Drag to rotate, scroll to zoom, or choose a direction to face that side. Type `.slot(` and click an accessible item slot to insert its index on that face. Mekanism machines, the AE2 Inscriber and common vanilla containers have machine panel previews. Other devices show a port slot grid.
