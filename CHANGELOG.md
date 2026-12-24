# IFN 1.0.2 · LoomVM 开发分支 / LoomVM development branch

## 中文

网络工程师眼镜可以放入 Curios 头部饰品槽，与头盔同时使用。车间求解器路径框取消文字阴影，调整文字和应用按钮的颜色，并用蓝色边框标出当前输入框。

**升级前请备份存档。** 本分支从 0.4.7 建立，仍能读取 LFS1 工厂磁盘。只读浏览保留旧格式。每张盘首次成功写入后升级为 LFS2，可保存空目录和修改时间。只支持 LFS1 的旧版无法再读取该盘。

[车间革命](src/main/resources/assets/ifn/ae2guide/_zh_cn/factory/workshops.md)新增车间地板、七种墙体和四种基础总控。弱电室提供设备面板和三档扩建，最高 96×96×16。序列装配车间保留样板池，分子装配室与加速卡还能提升序列机的并行度与速度。16×8×8 序列装配车间和 32³ 模拟车间需要完整封顶。模拟车间可以布置计算机柱、全息投影仪和拼接屏幕。LoomShell 的 `display` 命令可使用终端的 36 KiB 显存驱动第二路 HDMI。附属可以[注册车间、材料和单方块配方](docs/workshop-api.md)，也可以[提供厂内网络和自定义网线](docs/network-api.md)。

过载序列装配矩阵成型后，每一面都会拼出白色装甲和玫粉色闪电环。进料时晶体导轨依次点亮，终压时四道电弧汇向中心。原有矩阵无需重搭，36 个逻辑面的编号不变。

屏蔽门、玻璃门和密封门在玩家通过且门口连续空出 12 刻后自动关闭。双扇门联动，红石持续供电时不会自动关门。修复了工厂磁盘在强制存档时反复触发区块保存的问题。序列装配机拒收仍有库存的 ME 存储元件，避免误用订单恢复单元。

新增车间构造单元，使用 1 个频道和独立厂内 IP。空手潜行右击选蓝图，右击开工。默认只接收脚本向逻辑面 α 灌入的材料。可用 `io/materials <IP>` 查看库存和蓝图用量。`io/auto -u root -p <IP> true` 在下一行隐藏输入密码，验证后改用 ME 取料。施工时龙门架逐层升起，绞盘吊装构件，焊枪沿工位移动，验收后撤架。小型蓝图每刻最多施工 2 步，大型蓝图每刻最多 4 步。备料充足且保持 20 TPS 时，序列装配车间约需 19 秒。

闪电科技的过载矩阵改从本机 ME 网络按批扣取闪电。每次进料消耗 1 个高压闪电，终装再扣 3 个。闪电足够即可在同一刻完成，缺电会保留进度。空闲时插入闪电坍缩矩阵，将并行上限乘以 20 并切换为极高压闪电。四条闪电专属序列配方也能在闪电处理车间执行。车间每批消耗双倍闪电，每份有 25% 概率再产出一份主产物。可用 `sq.available(m, 36)` 查询剩余产量。封好外层隔音墙和顶盖并关门可隔绝雷声。

新增两座可选模拟处理车间。两者均需要装满三张范围卡的弱电室。首槽放指定设备，其余八槽放 ME 处理样板。沉浸工程的超高压石化处理设备车间（`petrochemical`，24×32×16）用流体泵启用，按 mB 核对流体和催化剂返还。奥瑞科技的潘多拉级核心模拟处理车间（`pandora`，26×26×16）用终极机器核心启用，支持产出确定的纯物品配方。两者都能按批领取任务票、切换求解器并向 ME 返回副产物。[MPM 设备库](docs/mpm-api.md)新增 `immersive_engineering` 与 `oritech`，可查询设备端口、设置桶和电容器的方向或切换多输入机器的进料模式。

模拟合成和模拟处理车间按批生成一次性任务票。总控根据实际用料和样板生成张量表，显示求解成本、误差和生产用时。每个样板槽可选内置贪心或坐标下降脚本，也可指定自己的 LS 文件，或填 `@ls` 让本厂 root 作业接单。玩家设计的算子组合决定生产用时。相邻两行的目标都是 3 时，联合求解能将 40 刻缩短到 14 刻。求解另耗算力，扣料、产物和容器返还仍按真实配方结算。模拟处理只接受已验证的单方块机器配方。

每座成型工厂共用一颗 Loom L100（2 CU/t）和 1 KiB 板载内存，外部算力池按原策略叠加。面板配方增加 AE2 1K 合成存储器，内存插槽配方增加一张 1K 工厂内存卡。已有工厂自动获得板载硬件。

正常启动需要 FE、有效的 A 盘和至少一张扩展卡。供电不足时停机，缺盘或内存不足时进入最小维护模式。终端和眼镜显示 IFN 错误码。用 `err 1101`、`cpuinfo`、`meminfo` 和 `reboot` 诊断或重试。硬件不足时保留 ME 订单缓冲，独立作业受可用内存限制。

LoomScript 新增 `bigint`、`ubigint`、`i128` 和 `u128`，大数量 I/O 分批执行。整数表达式复用 JVM 的原生整数运算，减少临时对象。脚本按可用 CU 分批运行，工厂之间和每座工厂内部各自轮换。新增[性能与回归测试](docs/loom-performance.md)。

新增实验性 [ComputeProvider 接口](docs/compute-api.md)。附属模组可以通过已获池位的 AE2 节点向算力池提供 CU，同一台设备的每刻额度由所有工厂共享。

成型工厂现在默认启动 LoomOS K0。输入 `kernel` 检查启动状态，`run /os/lib/hello.ls` 直接运行，或用 `lsc /os/lib/hello.ls -o /bin/hello.exl` 编译后输入 `hello`。原生 LS 源码按需编译，每条用户指令消耗 2 CU，EXL 消耗 1 CU。旧版动态脚本可用 `legacy`，已发布的 ME 工序沿用原有订单和缓冲区。详见[工厂使用手册](docs/loomvm/production.md)和[编译器自举记录](docs/loomvm/bootstrap.md)。

ROM 现附带[十一个标准库模块](src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/libraries.md)。新增的 `std/lines` 用于逐行处理 UTF-8 文本，`std/solver` 用于领取车间任务、读取张量和提交解。`run` 也支持游戏内的 JS 和 SFM 子集。MPM 增加模块化路由器、神化刷怪笼、热力和敌对神经网络查询，以及 HTML、本地 Git 历史和单节点文件存储控制器原型。

[LoomShell](src/main/resources/assets/ifn/ae2guide/_zh_cn/loom/os.md) 保留 nano，新增可选的 `vim` 编辑器，支持模式切换、选区、搜索和撤销。用 `tree` 浏览目录，`find` 查找文件，`|` 串联命令，`>` 新建文件，`>>` 追加文本。`.sh` 脚本支持参数、条件分支和退出码。八个 LoomUtils 工具同时提供 EXL 和 LS 源码，可从 `/os/src/loomutils` 复制后自行修改、编译。

工厂文件正文和文本管道统一用 UTF-8，写入时不自动添加 BOM。LS、JS、SFM 和 Shell 脚本兼容开头的 UTF-8 BOM 以及 LF、CRLF 和 CR 换行。nano 和 vim 未改动就保存时保留原文。无效编码会报 `E_ENCODING`，写入失败保留原文件。

用 `service list` 查看服务，用 `service enable` 注册开机脚本。`httpd`、`gitd` 和 `dfsd` 默认关闭，启用后仅在游戏网络内提供只读访问。跨厂请求需要防火墙放行。普通进程在重启后结束，自启脚本从头运行。

DHCP 修改网段前缀或网关后，保留原 IP 的设备也会刷新子网掩码和网关。为 `/25` 到 `/30` 的子网新增地址池时，建议范围会避开网络地址、网关和广播地址。

无线路由器装上闪电频道卡后，频率输入框和「设频」按钮不再重叠。英文版的掩码标签可完整显示。

本分支还移植了 0.4.8 至 0.4.10 的游戏更新。

1. **0.4.8** 重排路由器面板和租约列表，区分「自动领取」与「应用网段」。ME 过载集成工厂控制终端采用 AE2 风格的显示屏，右键打开 ME 存储，蹲下右键进入 LoomShell。左侧按钮可在两者间切换，沿用原有网络权限检查。
2. **0.4.9** 工程师眼镜从 AE2 线缆部件读取频道占用，修复两台交换机之间的线缆误报零占用的问题。
3. **0.4.10** 《计算机网络》扩写为十二章、100 页的双语读本。点击目录跳转到各章，点击页标题返回目录。

## English

Network Engineer Goggles now work in a Curios Head slot alongside a helmet. The workshop solver field uses shadow-free text, a blue focus outline and higher-contrast text and button colors.

**Back up your world before upgrading.** This branch started from 0.4.7 and can read LFS1 factory disks. Browsing leaves each disk unchanged. The first successful write upgrades that disk to LFS2, which stores empty directories and modification times. Older versions that only support LFS1 cannot read the upgraded disk.

[Workshops](src/main/resources/assets/ifn/ae2guide/factory/workshops.md) add a floor, seven wall materials and four base controllers. The network room lists devices and expands a factory to 96×96×16 in three stages. Sequence assembly workshops pool Molecular Assemblers and use assemblers and speed cards to boost parallelism and speed. The 16×8×8 assembly hall and 32³ simulation halls require complete roofs. Simulation rooms support compute columns, holographic projectors and tiled displays. LoomShell’s `display` command uses 36 KiB of terminal VRAM to drive HDMI 2. Add-ons can register [rooms, materials and machine adapters](docs/workshop-api.md) and [factory LAN providers and cables](docs/network-api.md).

Each side of the assembled Overload Sequence Assembly Matrix now forms a white casing around a pink lightning ring. Pulses travel down the crystal rails during feeding. Four arcs converge on the center during compression. Existing matrices keep all 36 logical face numbers and need no rebuilding.

Shielded, glass and sealed doors close automatically after a player passes and the opening stays clear for 12 ticks. Paired doors close together. Continuous redstone power holds them open. Sequence machines reject nonempty ME cells to protect items and fluids in order recovery cells.

The workshop builder uses one channel and a factory IP. Sneak and right-click with an empty hand to choose a blueprint, then right-click to build. By default only scripts can deliver materials through logical face α. Run `io/materials <IP>` to compare stock with the blueprint. Use `io/auto -u root -p <IP> true` to enter a password at a hidden prompt and enable ME sourcing. A gantry rises with the structure, hoists lift parts into place and welding heads follow the work. The rig retracts after inspection. Small plans place up to two steps per tick and large ones up to four. A fully supplied sequence assembly hall takes about 19 seconds at 20 TPS.

The overload matrix now draws lightning from its own ME grid per batch. Each input step costs one high-voltage bolt and final assembly costs three more. With sufficient charge, all steps can finish in one tick. Otherwise the job waits. Install a Lightning Collapse Matrix while idle for 20 times the parallel capacity at extreme high voltage. The Lightning Processing Workshop runs only the four lightning sequences, at twice the charge. Each craft has an independent 25% chance of an extra set of primary products. Use `sq.available(m, 36)` to check the balance. Complete the outer soundproof walls and ceiling and close the doors to silence the thunder.

Two optional simulation workshops require a network room with three range cards. Place the required device in the first slot and up to eight ME processing patterns in the remaining slots. Immersive Engineering’s petrochemical workshop (`petrochemical`, 24×32×16) requires a fluid pump and checks exact mB amounts and catalyst returns. Oritech’s Pandora workshop (`pandora`, 26×26×16) requires an ultimate machine core and runs deterministic item-only recipes. Both support batch tickets, custom solvers and ME byproduct returns. The new [MPM packages](docs/mpm-api.md) `immersive_engineering` and `oritech` query sided ports, configure barrel and capacitor sides and select input modes for multi-input machines.

Simulated crafting and processing workshops issue a single-use ticket for each batch. The controller builds a tensor from the actual ingredients and patterns and displays solution cost, error and production time. Each pattern slot can run the built-in greedy or coordinate descent script, load your own LS file, or use `@ls` to let a root job in the factory claim tickets. Your choice of operations determines production time. For two adjacent targets of 3, one shared operation cuts production from 40 ticks to 14. Solving takes additional compute. The recipe still determines all inputs, products and returned containers. Simulated processing accepts only verified single-block machine recipes.

Each formed factory shares one Loom L100 (2 CU/t) and 1 KiB of onboard RAM across its panels. External capacity adds to the board under the existing policy. Each new panel consumes one AE2 1K Crafting Storage and each slot one 1K factory memory card. Existing machines gain the onboard hardware automatically.

Boot requires FE, a valid disk in A and at least one expansion card. Loss of power halts the system. Missing boot media or insufficient RAM triggers minimal maintenance mode. Check IFN codes on the terminal or goggles. Use `err 1101`, `cpuinfo`, `meminfo` and `reboot` for diagnosis. ME orders retain their buffers while waiting for hardware. Standalone jobs must still fit in available memory.

LoomScript adds `bigint`, `ubigint`, `i128` and `u128` with batched I/O. It uses primitive integer arithmetic for eligible expressions and requests bounded CPU slices. Scheduling rotates across factories and locally between jobs. See [performance and regression tests](docs/loom-performance.md).

The experimental [ComputeProvider API](docs/compute-api.md) lets add-ons supply CU through AE2 nodes admitted to the pool. All factories share each device’s per-tick budget.

Formed factories now boot LoomOS K0. Check the boot state with `kernel`. Run `run /os/lib/hello.ls` or compile it with `lsc /os/lib/hello.ls -o /bin/hello.exl` and then type `hello`. Native LS compiles statements on demand at 2 CU per user instruction. EXL costs 1 CU per user instruction. Use `legacy` for older dynamic scripts. Published ME workflows retain their order and buffer handling. See the [factory guide](docs/loomvm/production.md) and [compiler bootstrap results](docs/loomvm/bootstrap.md).

The ROM now includes [eleven standard modules](src/main/resources/assets/ifn/ae2guide/loom/libraries.md). The new `std/lines` processes UTF-8 text line by line. Use `std/solver` to claim workshop tickets, read tensors and submit solutions. `run` also accepts the in-game JS and SFM subsets. MPM adds queries for Modular Routers, Apothic Spawners, Thermal and Hostile Neural Networks, plus HTML, local Git history and a single-node file storage controller prototype.

[LoomShell](src/main/resources/assets/ifn/ae2guide/loom/os.md) adds an optional `vim` editor alongside nano, with modes, visual selections, search and undo. Browse directories with `tree`, locate files with `find`, connect commands with `|`, create files with `>` and append with `>>`. Shell scripts (`.sh`) support arguments, conditionals and exit codes. All eight LoomUtils tools ship as EXL programs with LS source in `/os/src/loomutils`. Copy the source to edit and recompile your own versions.

Factory files and text pipelines use UTF-8. Writes do not add a BOM. LS, JS, SFM and shell scripts accept a leading UTF-8 BOM and LF, CRLF or CR line endings. Saving without edits in nano or vim preserves the original text. Invalid encoding raises `E_ENCODING` and a failed write leaves the original file intact.

Use `service list` to inspect services and `service enable` to register startup scripts. The read-only `httpd`, `gitd` and `dfsd` services default to off and operate only inside the game. Requests from other factories require a firewall rule. Rebooting ends ordinary processes and restarts enabled scripts from the beginning.

DHCP now refreshes the subnet mask and gateway on devices that keep their IP address after a configuration change. Suggested address pools for `/25` through `/30` subnets exclude the network, gateway and broadcast addresses.

On wireless routers with a Lightning Frequency Card, the frequency field and **Tune** button now sit side by side. The English **Netmask** label fits beside the address field.

This branch also includes gameplay updates from 0.4.8 through 0.4.10.

1. **0.4.8** The router screen rearranges the lease list and distinguishes **Auto subnet** from **Apply subnet**. The Overloaded ME Integrated Factory Control Terminal now has an AE2-style display. Right-click for ME storage or sneak and right-click for LoomShell. The left toolbar button switches between them under the existing network permissions.
2. **0.4.9** The Network Engineer’s Goggles read channel usage from the AE2 cable part. Cables between switches now show their actual usage.
3. **0.4.10** Computer Networks now spans twelve chapters and 100 pages in English and Chinese. Click a contents entry to jump to a chapter or a page heading to return.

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
