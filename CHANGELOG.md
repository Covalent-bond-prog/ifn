# IFN 1.0

## 1.0.2｜构建版本更新

- 将模组文件名和游戏内显示的版本号统一为 1.0.2，游戏内容与最后一版 1.0.1 开发构建一致。
- 从 0.4 系列升级前请备份存档。工厂磁盘首次成功写入后会升级为 LFS2，仅支持 LFS1 的旧版将无法读取该盘。

## 1.0.1｜车间革命与 LoomOS K0

- 集成工厂内新增弱电室、序列装配车间、模拟合成车间和模拟处理车间。
- 弱电室总控可查看厂内设备和 IP。插入三张范围卡后，工厂范围最高可扩展至 96×96×16。
- 新增 8U 机柜和五款 2U 交换机。每格机柜可安装四台交换机，厂内路由上限可提升至 42 亿。
- 序列装配车间内的分子装配室共用总控中的样板，并提高序列装配器的并行上限。安装加速卡可进一步提高装配速度。
- 模拟车间按批生成任务票，可选用内置求解器或自编 LoomScript 脚本缩短生产时间。原料消耗和产物数量仍按配方结算。
- 模拟处理车间支持熔炉、AE2 压印器等单方块机器。每座模拟车间的理论处理上限为每刻 2⁶⁴−1 次，由所有合成 CPU 共享。
- 新增车间构造单元，可按图纸自动施工。默认通过逻辑面 α 接收脚本供料，也可在 LoomShell 中使用 `io/auto` 开启 ME 自动取料。
- 新增计算机柱、全息投影仪和拼接屏幕。屏幕总成的 HDMI 1 显示车间订单和生产效率，HDMI 2 可显示 LoomShell 发送的文字。
- 新增车间地板、七种墙体、五款吊顶机灯和集成冷排。屏蔽门、玻璃门和密封门支持双扇联动，玩家通过后自动关闭。
- 重做过载序列装配矩阵的外观和放电动画。每步投料消耗 1 个高压闪电，终装消耗 3 个。闪电和原料充足时可在同一刻完成全部步骤。
- 装入闪电坍缩矩阵后，过载序列装配矩阵改用极高压闪电，并行上限提高至原来的 20 倍。
- 联动闪电科技，新增四条闪电专属序列配方。闪电处理车间仅处理这四条配方，消耗双倍闪电，每份有 25% 概率额外产出一份主产物。
- 联动沉浸工程和奥瑞科技，分别新增超高压石化处理设备车间和潘多拉级核心模拟处理车间。
- 集成工厂现在默认启动 LoomOS K0。每座工厂配备一颗 Loom L100 处理器和 1 KiB 板载内存，保留原有算力池。内存插槽新增玻璃前盖，可直接查看装卡情况。
- 控制器面板和内存插槽的配方分别增加 1K 合成存储器和 1K 工厂内存卡。缺少启动盘或内存不足时，工厂进入只读维护模式。
- LoomScript 编译器完成自举验证。`run` 仍可直接执行源码，`lsc` 可将脚本编译为 `.exl` 文件。每条用户指令在直跑源码时消耗 2 CU，运行编译后的文件时消耗 1 CU。
- LoomScript 新增 `bigint`、`ubigint`、`i128` 和 `u128`，支持大数量物资分批传输。`run` 可运行 `.js` 和 `.sfm` 脚本，目前支持部分 JavaScript 和 SFM 语法。
- LoomShell 新增可选的 `vim` 编辑器、`tree`、`find`、管道、重定向和开机服务。统一使用 UTF-8 处理文本，改善不同系统间的脚本换行兼容性。
- 系统内置 11 个标准库模块。编译后的程序放入 `/os/bin` 或 `/bin` 即可直接输入命令名运行，旧版动态脚本可通过 `legacy` 执行。
- MPM 新增模块化路由器、神化刷怪笼、敌对神经网络、热力（实验性）、沉浸工程和奥瑞科技适配包，支持生成 HTML 页面和管理本地 Git 历史。
- 新增分布式文件存储服务器控制器原型。附属模组可注册算力提供者、车间、墙体、地板、厂内网络提供者和自定义线缆。
- 网络工程师眼镜可放入 Curios 头部饰品槽，与头盔同时佩戴。移除求解器路径框的文字阴影，提高输入框和按钮的对比度。
- 修复 DHCP 修改网关或子网前缀后部分设备仍沿用旧配置的问题。修正地址池的建议范围，解决无线路由器界面控件重叠的问题。
- 修复工厂磁盘反复触发区块保存的问题。序列装配机不再接受仍有物品或流体的 ME 存储元件。
- 同步 0.4.8 至 0.4.10 的路由器和过载终端界面调整、交换机间频道读数修复及《计算机网络》双语手册更新。

## English

### 1.0.2 | Build Version Update

- Updated the mod filename and in-game version to 1.0.2. Gameplay is unchanged from the final 1.0.1 development build.
- Back up your world before upgrading from 0.4.x. The first successful write upgrades each factory disk to LFS2. Versions that only support LFS1 can no longer read that disk.

### 1.0.1 | The Workshop Revolution and LoomOS K0

- Integrated factories now support network rooms, sequence assembly workshops, simulated crafting workshops and simulated processing workshops.
- The Network Room Controller lists factory devices and IP addresses. Three range cards expand the factory limit to 96×96×16.
- Added 8U racks and five 2U switch models. Each rack holds four switches. Network rooms can raise factory routing capacity to 4.2 billion slots.
- Molecular Assemblers in a Sequence Assembly Workshop share the controller’s patterns and let sequence assemblers run more crafts in parallel. Acceleration Cards further increase assembly speed.
- Simulation workshops issue a ticket for each batch. Built-in solvers or custom LoomScript programs can shorten production time without changing recipe inputs or outputs.
- Simulated Processing Workshops support single-block machines such as furnaces and AE2 Inscribers. Each simulation workshop has a theoretical limit of 2⁶⁴−1 operations per tick, shared by all crafting CPUs.
- Added the Workshop Construction Unit, which builds workshops from blueprints. Scripts supply materials through logical face α by default. Use `io/auto` in LoomShell to draw materials from ME storage.
- Added Compute Columns, holographic projectors and tiled displays. HDMI 1 on the Display Hub shows workshop orders and production statistics. HDMI 2 displays text from LoomShell.
- Added workshop flooring, seven wall types, five ceiling lights and integrated radiators. Shielded, glass and sealed doors open in pairs and close automatically after players pass through.
- Redesigned the Overload Sequence Assembly Matrix and its discharge animation. Each input step costs one high-voltage bolt and final assembly costs three. A fully supplied batch can finish in a single tick.
- Installing a Lightning Collapse Matrix switches the assembly matrix to extreme-high-voltage lightning and multiplies its parallel capacity by 20.
- Added four exclusive Lightning Tech sequences. The new Lightning Processing Workshop accepts only these sequences, consumes twice as much lightning and gives each craft a 25% chance of an extra set of primary outputs.
- Added the Ultra-High-Pressure Petrochemical Workshop for Immersive Engineering and the Pandora-Class Core Simulation Workshop for Oritech.
- Integrated factories now boot LoomOS K0 by default. Each factory has a Loom L100 processor, 1 KiB of onboard memory and access to pooled compute. Glass covers show which memory slots are occupied.
- Controller panels now require an additional 1K Crafting Storage, and memory slots require a 1K factory memory card. A missing boot disk or insufficient memory puts the factory in read-only maintenance mode.
- The LoomScript compiler passed its bootstrap test. `run` still executes source files directly. Use `lsc` to compile scripts to `.exl` files. Each user instruction costs 2 CU from source or 1 CU from an executable.
- Added `bigint`, `ubigint`, `i128` and `u128` to LoomScript, with batched transfers for large quantities. `run` now accepts `.js` and `.sfm` files using a subset of each language.
- Added an optional `vim` editor, `tree`, `find`, pipes, redirection and startup services to LoomShell. Text processing now uses UTF-8 and accepts scripts with different line endings.
- The system includes 11 standard library modules. Run compiled programs in `/os/bin` or `/bin` by name. Use `legacy` to run older dynamic scripts.
- Added MPM packages for Modular Routers, Apotheosis spawners, Hostile Neural Networks, Thermal (experimental), Immersive Engineering and Oritech. MPM also supports HTML generation and local Git history.
- Added a prototype Distributed File Storage Server Controller. Add-ons can register compute providers, workshops, walls, floors, factory network providers and custom cables.
- Network Engineer Goggles now fit the Curios Head slot alongside a helmet. Removed the text shadow from the solver path field and improved field and button contrast.
- Fixed devices retaining outdated DHCP settings after gateway or prefix changes. Corrected suggested address pools and overlapping wireless router controls.
- Fixed factory disks triggering repeated chunk saves. Sequence assemblers now reject ME storage cells that still contain items or fluids.
- Carried over the router and overloaded terminal UI changes, switch channel display fix and bilingual Computer Networks guide updates from 0.4.8 through 0.4.10.

[1.0 系列详细说明 / Detailed 1.0 notes](docs/ifn-1.0.md)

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
