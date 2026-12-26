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

**游戏手册**　[车间图纸与求解器](../src/main/resources/assets/ifn/ae2guide/_zh_cn/factory/workshops.md) · [LoomShell](../src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/os.md) · [LS 标准库](../src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/libraries.md) · [工厂使用手册](../docs/loomvm/production.md)

**开发资料**　[编译器自举](../docs/loomvm/bootstrap.md) · [性能测试记录](../docs/loom-performance.md) · [外部算力](../docs/compute-api.md) · [车间扩展](../docs/workshop-api.md) · [厂内网络](../docs/network-api.md) · [MPM](../docs/mpm-api.md)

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

**Guides**　[Blueprints and solvers](../src/main/resources/assets/ifn/ae2guide/factory/workshops.md) · [LoomShell](../src/main/resources/assets/ifn/ae2guide/loom/os.md) · [LS libraries](../src/main/resources/assets/ifn/ae2guide/loom/libraries.md) · [Factory manual](../docs/loomvm/production.md)

**Developer notes**　[Compiler bootstrap](../docs/loomvm/bootstrap.md) · [Performance tests](../docs/loom-performance.md) · [Compute](../docs/compute-api.md) · [Workshops](../docs/workshop-api.md) · [Factory networks](../docs/network-api.md) · [MPM](../docs/mpm-api.md)
