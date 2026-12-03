# 池化控制器 v1：虚拟池、虚拟池连接器与共享地址

> 2026-11-30 按李运昇的需求整理。范围：池化控制器、ME 虚拟池连接器、过载连接器、池成员
> （合成存储器 / 并行单元 / 量子计算机 / ME 驱动器 / Neo Eco 子系统）、9 格连接卡页面、
> 共享地址、16 / 128 池位、量子桥卡与 Neo Eco 主机卡。
> 不包含：真正的跨维度数据同步实现、LoomOS 的 `proc` / `vfs` 接口、AE2 寻路改造、
> 以及「池 CPU 桥」的具体代码（§4.4 只给方案与代价）。
> 标记：**[定]** 需求里已给的事实 / 已拍板；**[推]** 我给出的设计判断，待确认；
> **[开]** 未定，需要李运昇拍板（§9）。

## 0 一句话

池化控制器是主网上的一个**池头**：它自己占 1 个主网频道、1 个主网地址，持有 9 张连接器卡；
每个虚拟池连接器是主网上的 1 频道设备，同时是它自己那张小 AE 子网的单方块控制器；
池头把各子网里的驱动器、合成 CPU、量子计算机、Neo Eco 子系统的存储、合成存储和并行数
汇总成一份池，再以 `IStorageProvider` 挂回主网。

**16 / 128 是池的接入预算（池位），不是 AE2 的硬频道上限。** 这一条先看 §0.1。

## 0.1 先看：四条不能照字面实现的地方

这四条如果含糊过去，实现时一定返工。每条都给「事实 → 落法 → 代价」，最后在 §9 拍板。

| # | 原话 | 应用能源 2 的事实 | 本文的落法 | 状态 |
|---|---|---|---|---|
| C1 | 连接器「作为子网的频道提供者，提供 16 个频道」；过载连接器「提升为 128」 | AE2 **没有**「每个方块提供 N 个频道」的公开机制。频道源只有 `ControllerBlockEntity`；无控制器子网是 ad-hoc，默认 8 频道（服务器全局频道模式 X2 才是 16、X4 是 32）；单方块控制器的一根线缆 8（普通）/ 32（致密）× 全局频道模式 | 连接器做成**单方块子网控制器**，子网是真 AE 网络；16 / 128 落成**池位预算**，由 IFM 准入，不冒充 AE 的频道数。可选「每子网频道模式 X2 / X4」去贴近硬上限，但要碰 AE2 内部类（`PathingService#setForcedChannelMode`），列为 spike S2 | [开] Q1 |
| C2 | 连接器 / 池成员「和池控制器共享 IP」 | IP 只是 IFN 挂在方块实体上的元数据（`DeviceAddress`），不参与 AE 路由；根 DHCP 会给**每个**要频道的网格设备发租约；`ChannelGate` 的规则是「没租约就不给频道」 | 租约表里**只有控制器一行**；连接器和成员是这张 IP 的**别名**，不领自己的租约。DHCP 跳过池设备；`ChannelGate` 对池设备改为「查池头的租约」；冲突计数不把别名算成第二台设备 | [推] |
| C3 | 把「并行数、算力（合成存储器提供的那个）」分享到 AE 网络 | AE2 公开 API 只能挂**存储**（`IStorageProvider` / `MEStorage`）。`ICraftingService.getCpus()` 只返回由 `CraftingBlockEntity` 组成的 CPU 集群，**没有**注册外部 CPU 的入口；`CraftingCPUCluster` 是 `final`，`addBlockEntity` 包内可见 | MVP 只把**存储**挂进主网；并行 / 算力在池面板与眼镜里显示，并作为池自己的调度资源（以后给 LoomOS）。要让 AE 自动合成直接吃池的并行 / 算力，必须做「池 CPU 桥」（一个真的 `CraftingBlockEntity` 把池的数值报成自己的存储 / 协处理器）或动 AE2 内部，列为 §4.4 的可选阶段 | [开] Q4 |
| C4 | 「量子桥卡……把一个纠缠态量子放入连接器，另一个放入池化控制器，跨维度、无视距离」 | AE2 的量子网络桥是 3×3×3 多方块（量子环 + 链接室），不是一张卡；它用 `GridHelper.createConnection(a, b)` 把两张网并成一张，**要求两边区块加载**。AE2WTLib 的 `ae2wtlib:quantum_bridge_card` 是无线终端的升级卡，不是方块插件 | 复用 `GridHelper.createConnection` 做「迷你量子链接」：连接器和控制器各一张卡 + 一对纠缠量子；两边加载时建连接，卸载时拆。语义与 AE2 量子桥一致：**连接器所在的整张本地 AE 网会并进主网**（不是只并连接器自己） | [开] Q5 |

C1 展开见 §3.3，C2 见 §3.2，C3 见 §4.4，C4 见 §6.1。

## 0.2 需求逐条对照

| # | 你的原话 | 本文位置 | 结论 |
|---|---|---|---|
| 1 | 池化控制器用于搭建虚拟化平台，把计算、存储、多个能力虚拟成单台计算机 | §2.1、§4、§8.5 | 做到「一个池 = 一份合并存储 + 一份合成资源账 + 一个共享地址」；「单台计算机」的调度层留给 LoomOS，本文只留接口 |
| 2 | 必须连接主网，所在网段必须存在根服务器，否则不运作 | §3.1 | 能。池头是普通主网设备；没有根服务器时状态 `NO_ROOT`，不挂存储、不并卡 |
| 3 | 页面为九个空格子排成一排放在最上面 | §2.1.2、§6 | 能。标准 176 宽，9×18=162，正好一排；只收带池连接信息的内存卡 |
| 4 | 添加方块：ME 虚拟池连接器 | §2.2 | 能。新方块 `ifn:pool_connector`，不叫「ME 虚拟池连接器」的注册名，但中文名按你的叫法 |
| 5 | 内存卡 shift 右键连接器记录虚拟池；插进池化控制器九格即并入池 | §5.1、§5.2 | 能。用**应用能源 2 的内存卡**（`ae2:memory_card`）的自定义设置组件，不另造卡 |
| 6 | 把直连的合成存储器、并行单元、量子计算机、ME 驱动器、Neo Eco 子系统视为一个池 | §4.1–§4.3 | 能，但分「原生 AE 机器」和「附属适配器」两层；量子计算机 / Neo Eco 需要可选依赖 |
| 7 | 连接器必须接 AE 线缆，占这条线缆 1 个频道，要求池化控制器的 IP；两者共用 IP | §3.2 | 能。主网节点 1 频道；租约只在池头；连接器是别名 |
| 8 | DHCP 不分配给在野连接器；池化控制器插入了记录信息的内存卡之后才分配 IP | §3.2、§5.2 | 能，但有两种读法（池头的 IP 何时发、连接器的别名何时生效），见 Q2 |
| 9 | 连接器占频道后创建子网，作为子网频道提供者，提供 16 频道 | §3.3、§2.2 | **有条件**。子网是真 AE 子网，但 16 只能是池位预算或每子网 X2；没有「每方块 16 频道」的原生机制（C1） |
| 10 | 直连设备都算池成员，和池控制器共享 IP | §4.1、§4.2 | 能；超过 16 / 128 的设备显示「池满」，不静默算进去 |
| 11 | 高级 AE 附属：量子桥卡、纠缠量子、跨维度 / 距离 | §6.1 | **有条件**。复用 AE2 量子桥的连接原语；实际卡是 AE2WTLib 的物品，需确认（Q5） |
| 12 | Neo Eco：每个主机带的多方块结构算一台机器，按原本逻辑占频道，但只占一个 IP | §6.3 | 能。主机卡 = 主机成员；不建子网、不额外给频道；共享池地址 |
| 13 | 闪电科技：过载虚拟池连接器，频道提升为 128 | §6.2 | **有条件**。128 是池位；AE 原生一根致密线 32，要 128 需每子网 X4 或 4 条致密分支（C1） |
| 14 | Neo Eco 池化连接卡插主机，主机视为连接器；不额外提供频道，遵循主机自身连接 | §6.3 | 能，但卡的方向与连接器卡相反（卡带池 ID 进主机），见 Q5 |

## 1 术语、边界、不做什么

### 1.1 玩家词与内部词

| 玩家看到的 | 内部叫法 | 备注 |
|---|---|---|
| 池化控制器 | `PoolControllerBlockEntity` | 一个方块，不是多方块 |
| 虚拟池连接器 / 过载虚拟池连接器 | `PoolConnectorBlockEntity`，`PoolKind.NORMAL / OVERLOAD` | 主网 1 频道 + 一条子网 |
| 池 | `PoolRecord` / `PoolBindingsSavedData` | 一个控制器 + 最多 9 张连接器卡 |
| 池成员 | `PoolMember` | 子网里的驱动器 / 合成 CPU / 量子计算机 / Neo Eco 主机 / 普通机器 |
| 共享地址 | `PoolBinding.sharedIp()` | 就是池头在主网的地址；别名不另发 |
| 池位 | `budget`（16 / 128） | **不叫「频道」**；一个需要频道的成员占 1 池位，多方块整体算 1 |
| 子网 | `subnetGrid` | 连接器自己的小 AE 网 |
| 主网 | 含根服务器的 AE 网格 | 池头必须在这张网上 |
| 连接器卡 | `PoolLink` 数据组件 | 存在应用能源 2 的内存卡上 |

**界面、Jade、GuideME 里不许出现**：权威、频道提供者、GridNode、IGridService、NAT、租约表、
`IStorageProvider`、池位预算的「预算」两个字（写「池容量」或「已接 n / 16」）。

### 1.2 与现有系统的边界

- **不是集成工厂控制器**。它不进 4×2×2、不占工厂 16 块、不参与 `FactoryBus` 的 1024 频道。
  工厂线缆的隔离必须把它当「禁止邻居」：`FactoryCableBlockEntity.isForbiddenNeighbor()` 加上
  `PoolControllerBlock` / `PoolConnectorBlock`；`FactoryBus` 的外部设备扫描也要把它们排除，
  否则池方块会被工厂总线当成一台普通 `IInWorldGridNodeHost` 收进去。**[推]**
- **不是第二个 AE2 控制器**。池头是普通设备；只有连接器在自己的子网里扮演单方块控制器。
- **不是 LoomOS**。池只提供「一份存储 + 一份合成资源账 + 一个地址」；LoomOS 要用时通过
  `PoolResources` 读，不反向依赖（§8.5）。
- **不改 AE2 寻路**。池不新增 `PathingCalculation` mixin，不碰 `tryUseChannel`；唯一可能的
  内部接触是每子网频道模式（S2，且要你点头）。现有 `PathingCalculationMixin` 是工厂
  `ChannelGate` 的，不要往里加池逻辑。**[定]**
- **不自研大面板**。控制器和连接器的界面都用 `AEBaseScreen` / `AEBaseMenu`、标准 176 宽、
  左侧模式切换、`?` 走 GuideME；不新增背景大图，不自己写一套控件。

### 1.3 现有 `pool_storage` / `pool_parallel` 怎么办

`IfnBlocks` 里已经有 `pool_controller`、`pool_storage`、`pool_parallel` 三个占位方块
（普通 `Block`，只有模型和贴图，没有方块实体）。本设计**只启用 `pool_controller`**，
把它从占位方块升级成带方块实体的真方块；`pool_storage` / `pool_parallel` 保留注册
（删 ID 会让旧存档掉方块），但在 v1 里不参与池：中文名标「（旧版占位）」，GuideME 不写它们，
合成表不给。以后如果要做「池化合成存储 / 池化并行单元」独立方块，再另开文档。**[推]**

---

## 2 方块与页面

### 2.1 池化控制器

#### 2.1.1 方块与方块实体

- 方块 ID：`ifn:pool_controller`（沿用现有 ID；现有中文名「ME 集成工厂池化控制器」改成
  「ME 池化控制器」——它不是工厂零件，别让玩家以为要拼工厂）。
- 方块类：`PoolControllerBlock extends AEBaseEntityBlock<PoolControllerBlockEntity>`。
  - 朝向：`OrientationStrategies.horizontalFacing()`，正面是屏幕面；扳手可转。
  - 方块状态：`facing`（四个水平方向）+ `active`（有池在跑时亮，供模型/贴图做指示灯）。
  - 属性：`strength(3.5F, 8.0F)`、`sound(SoundType.METAL)`，与现有机器一致。
  - 右键（空手 / 非内存卡）：服务端打开 `PoolControllerMenu`。
  - 右键（应用能源 2 内存卡）：不导入通用设置，提示「把记录了连接器的内存卡放进九格」；
    `useItemOn` 对内存卡返回 `PASS`，避免 AE2 的 `AEBaseEntityBlock` 走
    `importSettings(SettingsFrom.MEMORY_CARD, ...)` 把别的东西导进来。
  - 右键（`ifn:pool_host_card` 空白主机卡）：把这张卡绑到本池（Neo Eco 主机卡，§6.3）。
    只有池主能绑；绑定后卡上写 `PoolHostLink`。
- 方块实体：`PoolControllerBlockEntity extends AENetworkedInvBlockEntity
  implements IStorageProvider, IPoolController, IPoolActor`。
  - 主网节点：`getMainNode()`，`GridFlags.REQUIRE_CHANNEL`，`setIdlePowerUsage(1.0)`，
    `addService(IStorageProvider.class, this)`；六面都可接线。
  - 9 格库存：`AppEngInternalInventory links = new AppEngInternalInventory(this, 9, 1, new PoolLinkFilter())`。
  - 量子槽（可选附属）：`AppEngInternalInventory quantum = new AppEngInternalInventory(this, 2, 1)`
    （0 = 量子桥卡，1 = 纠缠量子）；只有装了可选附属才显示/接受。
  - 库存暴露：`getInternalInventory()` **只**返回 9 格主库存；量子 2 格通过
    `ISegmentedInventory.getSubInventory(id)`（或菜单直接引用 `quantum()`）暴露。
    **不要**把 9 格和量子格合并成一个 11 格库存——漏斗/自动化会绕过过滤器，把量子卡塞进九格。
  - 持久字段：
    ```text
    pool_id        UUID        第一次 onLoad 生成，永不改
    owner          UUID        放置者；没有放置者时第一个打开界面的玩家认领
    created        long        现实时间戳，只用于 tooltip
    links          inv         9 张连接器卡（AEBaseInvBlockEntity 的 "inv"）
    quantum        inv         2 格（可选）
    ```
  - 不持久：`cachedState`、`cachedMembers`、`cachedStorageHash`、`lastRefreshTick`。
- 池头的主网地址：`getData(IfnAttachments.DEVICE_ADDRESS)`，由根 DHCP 正常发；
  它是**唯一**持有池 IP 的设备（§3.2）。
- 池头不是 `AddressAuthority`，不发任何地址；它只是根 DHCP 的一个普通客户。

#### 2.1.2 九个格子

- 位置：内容区最上面一排，`x = 8 + i*18`，`y = 18`，9 格 ×18 = 162，落在 176 宽里。
  这是全屏唯一一排 9 格；下面才是状态行 / 成员列表 / 玩家背包。
- 槽位类：`PoolLinkSlot extends AppEngSlot`。
  - 过滤器（`mayPlace`）：物品必须是 `ae2:memory_card`，且带 `ifn:pool_link` 组件。
  - 插入即尝试并入池（服务端 `onChangeInventory`）；**校验失败不留在槽里**：
    把卡退回玩家背包，背包满就掉在方块脚边；槽位保持空。失败原因用动作栏文字 + 界面错误行。
  - 拔出即解除：连接器回到「在野」，池存储里立刻去掉它的部分；**不删任何存储内容**。
  - 同一张卡（同一个 `connectorId`）不能在本池占两格；同一连接器不能同时属于两个池。
  - 允许漏斗/自动化插入：过滤器在库存层，`isItemValid` 与界面共用同一个判断；
    但**绑定唯一性**在服务端 `PoolBindingsSavedData` 里裁决（§5.3）。
- 空槽 tooltip：「把记录了虚拟池连接器的内存卡放在这里」。
- 槽位语义：注册为 `SlotSemantics.STORAGE_CELL`（复用 AE2 的快速移动逻辑）；过滤器兜底，
  不会把存储元件塞进来。

#### 2.1.3 页面、菜单、同步

**菜单 `PoolControllerMenu extends AEBaseMenu`**

- 9 个 `PoolLinkSlot`（顶排）+ `createPlayerInventorySlots(playerInventory)`。
- 宿主是 `PoolControllerBlockEntity`；`stillValid` 检查距离与方块实体。
- 左侧模式（屏幕侧）：
  - **池**：9 格 + 汇总（主网状态、共享地址、连接器 n/9、成员 n、存储、并行、算力）。
  - **成员**：成员列表（名称、种类、频道、存储、并行、算力、状态），可滚动。
  - **量子**：只有检测到量子桥卡提供者时出现；2 格 + 链接状态。没有附属时这一页不画，
    也不在语言文件里留半截按钮。
- `ContainerData`（16 个 int，快速同步）：
  ```text
  0 stateOrdinal        1 connectorCount      2 memberCount        3 channelsUsed
  4 channelBudget       5 storageUsedLow      6 storageUsedHigh    7 storageTotalLow
  8 storageTotalHigh    9 craftingLow        10 craftingHigh      11 parallel
  12 quantumState      13 errorCode          14 refreshTick       15 reserved
  ```
  `long` 拆高低 32 位；`ContainerData` 只做「一眼能变」的数，成员明细走 `PoolStatusPayload`。
- `PoolStatusPayload`（S→C，自定义包）：
  ```java
  record PoolStatusPayload(
      UUID poolId, int state, int errorCode,
      List<ConnectorView> connectors,   // 最多 9
      List<MemberView> members,         // 最多 128，按槽位/位置稳定排序
      long storageUsed, long storageTotal,
      long craftingBytes, int parallel,
      int hiddenMembers)                // 超过 128 的只报数
  ```
  `ConnectorView`：槽号、连接器 UUID、维度、位置、在线、已用池位、池位上限、五档状态。
  `MemberView`：名字、种类、五档状态、频道、存储字节、合成字节、并行。
  发送时机：打开界面、成员/状态变化、每 20 tick 且哈希变化；**不每 tick 发**。
- 屏幕 `PoolControllerScreen extends AEBaseScreen<PoolControllerMenu>`：
  - 样式 `assets/ifn/screens/pool_controller.json`，176 宽；左侧 `TabButton` 做模式切换；
    `?` 走 GuideME 的 `ae2guide/pool/controller.md`。
  - 顶排 9 格用标准槽位框（`1px` 深色边框 + 内凹高光，与 `MemorySlotScreen` 同一套画法），
    不新增背景大图；其余是文字行 + 一条滚动条。
  - 汇总示例（玩家词）：
    ```text
    主网     已接入 · 10.0.0.12/16
    连接器   3 / 9
    池成员   27
    存储     12.4 MB / 48.0 MB
    并行     32
    算力     8.0 MB
    状态     运行中
    ```
  - 成员列表每行：`[图标] 名称 · 种类 · 频道 n · 状态`；存储/并行/算力放 tooltip，
    不把 176 宽挤爆。
  - 颜色只用 AE2 的浅灰底、深色字、蓝/琥珀/红三种状态色；不加自绘大仪表盘。

**连接器界面 `PoolConnectorMenu` / `PoolConnectorScreen`（小界面）**

- 2 格：量子桥卡、纠缠量子；只在装了量子桥卡提供者时出现。
- 状态行：主网（已接 / 未接）、池（已并入 / 在野）、共享地址、子网 n/16（或 n/128）、
  成员 n、量子链接（未配对 / 已连接 / 对方未加载）。
- 同样是 `AEBaseScreen` / `AEBaseMenu`、176 宽、`?` 走 `ae2guide/pool/connector.md`；
  没有量子附属时，右键连接器只报状态（Jade/眼镜），不打开空界面。

#### 2.1.4 状态机与错误码

池头状态按优先级判，先满足的先报：

| 状态 | 判据 | 玩家看到的 | 行为 |
|---|---|---|---|
| `NO_GRID` | 主网节点不在任何网格里 | 「没有接主网」 | 不挂存储、不并卡 |
| `NO_ROOT` | 网格里没有根服务器单元（`RootServerDetector.findRoot == null`） | 「主网没有根服务器」 | 不运作；已有卡保留，不解除 |
| `NO_CHANNEL` | 有根服务器，但节点不满足频道 / `ChannelGate` 拒 | 「缺少频道」+ 拒因 | 不挂存储；卡保留 |
| `CONFLICT` | 池地址冲突 / 同一个连接器被两个池声称 | 「地址冲突」/「连接器已被别的池使用」 | fail-closed，不并冲突的那张卡 |
| `IDLE` | 在线、0 张有效卡 | 「待机 · 等待连接器」 | 不挂存储 |
| `RUNNING` | 在线、≥1 张有效卡、所有已绑定连接器在线 | 「运行中」 | 挂合并存储 |
| `DEGRADED` | 在线、≥1 张有效卡，但有连接器离线 / 未加载 / 子网超池位 | 「部分连接器不可用」 | 挂**可用**部分的存储，不静默丢 |

错误码（内部枚举，界面用语言键）：

| 码 | 触发 | 界面一句话 |
|---|---|---|
| `POOL_NO_GRID` | 没接线 | 没有接主网 |
| `POOL_NO_ROOT` | 网里没根服务器 | 主网没有根服务器，池不会运作 |
| `POOL_NO_CHANNEL` | 频道被拒 | 缺少频道：<拒因> |
| `POOL_IP_CONFLICT` | 池地址冲突 | 池地址冲突，先解决地址 |
| `POOL_CARD_INVALID` | 卡上没有池连接信息 / 版本不认 | 这张卡不是池连接卡 |
| `POOL_CARD_DUPLICATE` | 同一连接器占两格 | 这个连接器已经在本池里 |
| `POOL_CONNECTOR_BOUND` | 连接器已属于别的池 | 连接器已被别的池使用 |
| `POOL_CONNECTOR_MISSING` | 卡指向的连接器不存在 | 连接器已丢失，取出这张卡 |
| `POOL_FULL` | 9 格已满 | 池已满（9 个连接器） |
| `POOL_QUANTUM_UNPAIRED` | 量子卡/纠缠量子缺一半 | 量子链接缺一半 |
| `POOL_QUANTUM_OFFLINE` | 对方区块未加载 | 量子链接对方未加载 |
| `POOL_MEMBER_UNLOADED` | 成员区块未加载 | 有设备未加载 |
| `POOL_SUBNET_OVER` | 子网需求超过池位 | 子网超过池容量 |
| `POOL_HOST_NOT_ON_MAIN` | Neo Eco 主机不在主网 | 主机不在主网 |

`NO_ROOT` / `NO_CHANNEL` 时**不解除**任何卡：根服务器修好后池自己恢复；解除是玩家动作，
不是故障的副作用。**[推]**

#### 2.1.5 交互细则

- 放置：`setPlacedBy` 写 `owner`；如果放置者是假玩家/自动化，`owner` 为空，第一个打开界面的
  玩家认领（写一次，之后不变）。
- 破坏：9 格里的卡 + 量子槽物品 + 方块本身一起掉；`PoolBindingsSavedData` 里这个池标记
  「已解散」，连接器在下一轮刷新时回到在野（§5.4）。
- 右键池头不会打开主网的存储终端；主网终端本来就能看到池挂上去的存储。池头的界面只做
  「并卡 / 看池 / 看成员 / 量子」。
- 池头不消耗 FE；它只消耗主网 1 个频道的待机电力（AE 的频道功耗由主网能源服务算）。
  连接器的子网电力由连接器从主网取（§2.2.5），不从池头单独拉线。

### 2.2 虚拟池连接器（含过载型）

#### 2.2.1 方块、面与交互

- 方块 ID：
  - `ifn:pool_connector`（普通，16 池位）
  - `ifn:pool_connector_overload`（过载，128 池位；合成表需要 AE2 闪电科技，§6.2）
- 方块类：`PoolConnectorBlock extends AEBaseEntityBlock<PoolConnectorBlockEntity>`。
  - 朝向：`OrientationStrategies.horizontalFacing()`；**正面是主网口**，其余五面是子网口。
  - 方块状态：`facing` + `active`（池已并入且在线时亮）+ `linked`（量子链接已建立时亮）。
    两个方块共用同一个方块实体类型；`PoolKind` 由方块实例给（`PoolConnectorBlock(16)` /
    `PoolConnectorBlock(128)`），不读方块状态，避免状态爆炸。
  - 模型：沿用 `pool_storage` / `pool_parallel` 的占位几何改一个连接器外形；正面一个网口，
    其余五面出臂；过载型用暖橙/过载纹理区分。不新增美术大图，先占位。
- 交互：
  - 空手右键：有量子槽时打开 `PoolConnectorMenu`；没有量子附属时只报状态（动作栏 + Jade）。
  - 持应用能源 2 内存卡 **shift 右键**：走 `AEBaseEntityBlock.useItemOn` 的
    `exportSettings(SettingsFrom.MEMORY_CARD, ...)`；我们覆写 `exportSettings` 写 `PoolLink`
    （§5.1）。不 shift 的右键不导入任何东西。
  - 持量子桥卡 / 纠缠量子右键：放进 0/1 槽（§6.1）；持这两样 shift 右键：不导出池卡，
    避免误操作。
  - 扳手：旋转；旋转后主网口/子网口跟着转，`getGridConnectableSides` 重新算。
- 破坏：2 格量子槽 + 方块本身掉落；`PoolBindingsSavedData` 里这个连接器标记「已丢失」，
  池头在下一轮刷新时把卡标成「连接器已丢失」，但**不自动删卡**（玩家自己取）。

#### 2.2.2 两个网格节点：主网口 + 子网口

这是整个设计最需要先做 spike 的地方（S1）。

```java
public class PoolConnectorBlockEntity extends ControllerBlockEntity
        implements IPoolConnector, InternalInventoryHost {

    // 继承来的 getMainNode() 是“子网控制器节点”：
    //   ControllerBlockEntity 构造器已经设好 CANNOT_CARRY + DENSE_CAPACITY，
    //   idle 3.0 AE/t，内部 8000 AE 缓冲；PathingCalculation 会把它当子网唯一的控制器源。
    private IManagedGridNode mainNetNode;   // 第二个节点：主网消费者，1 频道
    private final AppEngInternalInventory quantum = new AppEngInternalInventory(this, 2, 1);
}
```

- **子网节点 = 继承的 `getMainNode()`**。它只朝非正面暴露；`ControllerValidator` 会把本方块
  实体当成 `ControllerBlockEntity`；子网里只有这一个控制器时 `CONTROLLER_ONLINE`。
  - 覆写 `updateState()` 为空：`ControllerBlockEntity.updateState()` 会读
    `ControllerBlock.CONTROLLER_STATE`，我们的方块不是 `ControllerBlock`，不覆写会崩。
  - 覆写 `onMainNodeStateChanged(...)`：只标脏，不调 `super.updateState()`。
- **主网节点 = `mainNetNode`**：
  ```java
  mainNetNode = GridHelper.createManagedNode(this, BlockEntityNodeListener.INSTANCE)
          .setInWorldNode(true)
          .setTagName("main_net")
          .setFlags(GridFlags.REQUIRE_CHANNEL)
          .setIdlePowerUsage(1.0);
  mainNetNode.create(level, worldPosition);          // onLoad/onReady
  mainNetNode.setExposedOnSides(Set.of(front()));    // 只露正面
  ```
  - 主网节点占 **1 个频道**；`ChannelGate` 对它有专门规则（§3.2）。
  - 保存/读取：`mainNetNode.saveToNBT(tag)` / `loadFromNBT(tag)`，与继承节点的 `"proxy"` 分开。
  - 销毁：`setRemoved()` / `onChunkUnloaded()` 里 `mainNetNode.destroy()`，再调 `super`。
- **按面返回节点**：
  ```java
  @Override public IGridNode getGridNode(Direction dir) {
      if (dir == front()) return mainNetNode == null ? null : mainNetNode.getNode();
      return getMainNode().getNode();   // 其余五面 = 子网
  }
  @Override public Set<Direction> getGridConnectableSides(BlockOrientation o) {
      return nonFrontSides(o);          // 给继承的子网节点
  }
  @Override public AECableType getCableConnectionType(Direction dir) {
      if (dir == front()) return AECableType.SMART;                 // 主网
      return kind() == PoolKind.OVERLOAD ? AECableType.DENSE_SMART  // 子网
                                         : AECableType.SMART;
  }
  ```
  `getGridConnectableSides` 在 `AENetworkedPoweredBlockEntity` 构造器里就会被调用一次，
  此时朝向/方块状态可能还没就绪；实现要能容忍 `level == null`，返回空集合，等 `onLoad`
  再补一次 `onGridConnectableSidesChanged()`。
- **库存暴露**：`getInternalInventory()` 只返回量子 2 格；连接器**没有**九格主库存，也
  **不要**把子网的 `IStorageService` 暴露成方块库存——那会让漏斗/管道把子网存储当容器抽，
  绕过池头的合并存储、优先级和权限。子网存储只通过池头挂到主网。
- **两个节点在两个网格里**：正常时主网节点在主网（或量子链接并进主网），子网节点在子网；
  两者之间没有 `GridConnection`，所以不会合并。**这是 S1 要实测的第一件事**：
  同一方块实体的两个节点、两根线缆、两张网，是否真的保持两张网；如果 AE2 在
  `Grid` 组装/寻路时把它们并了，就必须退回「两个方块」方案（连接器 + 相邻的子网核心），
  不能硬上。

#### 2.2.3 在野（未绑定）连接器

- 「在野」= `poolId == null`，没有被任何池头插卡。
- 在野连接器**仍然**：接主网线缆、占主网 1 频道、建子网、给子网成员 16 池位的
  子网频道（受 §3.3 的 AE 原生容量限制）。这是按你的原话「占用一个频道后，会创建自己的子网」
  做的；池头只负责「并入池 / 共享地址 / 汇总资源」。
- 在野连接器**没有**：池地址（`sharedIp` 空）、池存储、池成员资格、池面板里的位置。
- 在野连接器的主网节点仍然要吃 1 个频道；`ChannelGate` 放行（它是池设备，见 §3.2）。
  这不是「白送频道」：它占的是主网真实频道，且不提供任何池资源；要并池才有用。
- 一个在野连接器可以直接被另一张卡记录、插入另一个池；只要它还没被别的池绑定。

#### 2.2.4 子网与池位预算

- `subnetGrid()` = 继承节点的 `getGrid()`；没有线缆/没有电就是 `null`。
- 成员 = 子网网格里所有要频道的节点，按方块实体归并（一根线缆上的多个部件算一台）；
  多方块结构（`GridFlags.MULTIBLOCK`）整体算 1 个池位。
- 池位预算：`kind() == NORMAL ? 16 : 128`。排序稳定：先按到连接器的曼哈顿距离，
  再按 `BlockPos` 字典序；前 `budget` 台算池成员，后面的标「池满」。
- **池位是 IFN 的准入账，不是 AE 的频道账**：AE2 子网实际能给多少频道，由
  §3.3 的线缆/频道模式决定。池位超了，多出来的设备在子网里可能还有 AE 频道
  （如果线缆够），但**不会**进池的汇总，也不会被池头挂到主网。界面写
  「已接 16 / 16」和「线缆容量不足」两行，把两本账分开。
- 子网控制器冲突：如果玩家把另一个 AE2 控制器接到子网，`ControllerValidator` 会判
  `CONTROLLER_CONFLICT`，整个子网没频道；连接器状态 `SUBNET_CONFLICT`，池头把该连接器
  标红，不静默当正常。
- 区块卸载：连接器所在区块卸载 → 连接器方块实体移除 → 池头把这个连接器的存储/成员
  从池视图里去掉（标「未加载」），不报错、不删卡；加载回来再挂上。

#### 2.2.5 子网供电：从主网取电

连接器是 `ControllerBlockEntity`（`AENetworkedPoweredBlockEntity`），它自己就是子网的
能量缓冲（8000 AE）。但子网不能凭空有电：

- 每 tick（或每 5 tick）从**主网节点的网格**取 AE：
  `mainGrid.getEnergyService().extractAEPower(amount, Actionable.MODULATE, PowerMultiplier.CONFIG)`；
- 注进连接器自己的缓冲：`injectExternalPower(PowerUnit.AE, amount, Actionable.MODULATE)`；
- 缓冲再经控制器节点注入子网（`ControllerBlockEntity` 已经覆写了 `funnelPowerIntoStorage`）。
- 取电量 = 子网当前需求 + 连接器 idle 3.0；主网没电 → 子网停电，状态 `NO_POWER`，
  池成员全部 `MISSING_CHANNEL`（不是离线，是没电）。
- 这个「电力桥」是 [推]；如果你更想让子网自己接能源接受器，也可以，但那样连接器就不该
  继承 `ControllerBlockEntity` 的供电逻辑，需要另写一个不耗电的控制器节点——更麻烦。
  先按从主网取电做，S1 里一起验。

#### 2.2.6 连接器状态（比五档更细，但界面仍用五档词）

| 连接器状态 | 判据 | 界面 |
|---|---|---|
| `WILD` | 没有池绑定 | 在野 · 未并入池 |
| `NO_MAIN_CABLE` | 主网口没有线缆 / 主网节点不在网格 | 主网未连接 |
| `NO_SUBNET` | 子网节点不在网格（没有子网线缆） | 没有子网 |
| `NO_POWER` | 主网取不到电 / 子网没电 | 子网没电 |
| `SUBNET_CONFLICT` | 子网里出现第二个控制器 | 子网冲突 |
| `BOUND_OFFLINE` | 已绑定，但池头缺失/未加载 | 池控制器未加载 |
| `QUANTUM_PENDING` | 量子卡/纠缠量子缺一半 | 量子链接未配对 |
| `ONLINE` | 主网 + 子网 + 池绑定都通 | 在线 |

成员的五档状态见 §3.4；连接器本身不要硬套五档（它同时是「设备」和「子网头」）。

#### 2.2.7 方块实体持久字段

```text
connector_id     UUID        第一次 onLoad 生成，永不改
kind             NORMAL / OVERLOAD   由方块给，不存
pool_id          UUID        可空；缓存，权威在池头的卡 + SavedData
controller_id    UUID        可空
controller_dim   ResourceKey<Level>
controller_pos   BlockPos
controller_slot  int         0..8；缓存
bound_at         long
quantum          inv         2 格（可选附属）
```

`pool_id` 等是**缓存**：连接器加载时按 `PoolBindingsSavedData` + 池头卡的现状校正；
不一致时以「池头的卡 + SavedData」为准，连接器只负责报错（§5.3）。

### 2.3 数据组件、物品与卡

#### 2.3.1 两张卡，别混

- **池连接卡 = 应用能源 2 的内存卡**（`ae2:memory_card`）。shift 右键连接器写入
  `ifn:pool_link` 组件；插进池头九格。
- **IFN 的内存卡**（`ifn:memory_card_1k` … `256k`，容量/IO 那张）**不是**这张卡：
  它是插内存插槽的 RAM，没有 shift 右键记录功能。两者中文都叫「内存卡」，最容易混；
  GuideME 和 tooltip 要写清楚：「池连接卡用的是应用能源 2 的内存卡」。
- **Neo Eco 主机卡 = 新物品 `ifn:pool_host_card`**，是另一条流程（卡带池 ID 进主机，§6.3）。

#### 2.3.2 数据组件

```java
// ifn:pool_link —— 写在 ae2:memory_card 上
record PoolLink(
    UUID connectorId,
    ResourceKey<Level> dimension,
    BlockPos pos,
    UUID owner,
    int version            // 1
) {}

// ifn:pool_binding —— 挂在连接器方块实体上的附加数据（缓存）
record PoolBinding(
    UUID poolId,
    UUID controllerId,
    ResourceKey<Level> controllerDimension,
    BlockPos controllerPos,
    int slot,
    long boundAt
) {}

// ifn:pool_host_link —— 写在 ifn:pool_host_card 上
record PoolHostLink(
    UUID poolId,
    UUID controllerId,
    ResourceKey<Level> controllerDimension,
    BlockPos controllerPos,
    int version
) {}
```

- 三个 record 都要 `Codec` + `StreamCodec`；`PoolLink` / `PoolHostLink` 进 `IfnDataComponents`，
  `PoolBinding` 进 `IfnAttachments`（或直接存连接器 NBT；两者选一，不要三份）。
- `ifn:pool_link` 的数据组件类型要加进 `ae2:exported_settings` 组件标签（数据包
  `data/ae2/tags/data_component_type/exported_settings.json`，具体路径实现时核），
  这样应用能源 2 的内存卡 tooltip 会多一行「池连接器：…」，`clearCard` 也会清掉它。
- 版本号 `version`：认不出的版本 → 卡无效，**不当成旧版凑合用**；界面报「这张卡版本不认」。

#### 2.3.3 连接器记录流程（服务端）

1. 玩家 shift 右键一个**在野**连接器，手持应用能源 2 内存卡。
2. `AEBaseEntityBlock.useItemOn` 认出 `IMemoryCard` + `isInAlternateUseMode`，先
   `MemoryCardItem.clearCard(card)`，再 `blockEntity.exportSettings(SettingsFrom.MEMORY_CARD, builder, player)`。
   **注意顺序**：AE2 是先清卡、后调 `exportSettings`。所以「已绑定就拒绝」不能只写在
   `exportSettings` 里——那时玩家卡上的旧数据已经被清掉了。要覆写
   `PoolConnectorBlock.useItemOn`，在 `super` 之前检查 `poolId != null`，直接拒绝并返回，
   避免清掉玩家手里的卡。
3. 我们覆写 `PoolConnectorBlockEntity.exportSettings`：
   - 若 `poolId != null`：不导出，动作栏「已经并入池，先取出卡/解除」；返回空设置。
   - 否则写 `PoolLink(connectorId, level.dimension(), pos, player.getUUID(), 1)`，
     并写 `AEComponents.EXPORTED_SETTINGS_SOURCE = 方块名`；卡上出现池连接信息。
4. `MemoryCardItem` 把设置 `applyComponents` 到玩家手里的卡；卡是 stack 1，不会被复制成多张。
5. 连接器本身仍是 `WILD`；卡是「钥匙」，不是「已并池」。

#### 2.3.4 卡 tooltip 与提示

- tooltip：`池连接器：<方块名>`、`位置：<dim> <x,y,z>`、`状态：在野`。
- 插进池头后：`已并入：<池名/池头位置>`、`共享地址：10.0.0.12`（池头有地址时）。
- 卡被复制（创造模式/NBT）不会复制连接器；第二个池头插同一张卡的副本会在
  `PoolBindingsSavedData` 上撞到「已绑定」，拒绝（§5.3）。

### 2.4 菜单、网络包、注册清单

| 东西 | 名字 | 说明 |
|---|---|---|
| 菜单 | `ifn:pool_controller` / `ifn:pool_connector` | `PoolControllerMenu` / `PoolConnectorMenu` |
| 屏幕 | `PoolControllerScreen` / `PoolConnectorScreen` | `AEBaseScreen`，176 宽 |
| 包（S→C） | `ifn:pool_status` | `PoolStatusPayload`，打开/变化时发 |
| 包（C→S） | `ifn:pool_action` | 取卡、刷新、解除主机卡（可选） |
| 数据组件 | `ifn:pool_link` / `ifn:pool_host_link` | 卡上 |
| 附加数据 | `ifn:pool_binding` | 连接器缓存 |
| 方块实体 | `ifn:pool_controller` / `ifn:pool_connector` | 两个方块实体类型 |
| 物品 | `ifn:pool_host_card` | Neo Eco 主机卡 |
| GuideME | `assets/ifn/ae2guide/pool/*.md` | 控制器 / 连接器 / 量子 / 过载 / Neo Eco |

`PoolStatusPayload` 用现有 `NetCodecs` 的口径注册；`IfnMod.onRegisterPayloads` 里
`playToClient`。`ContainerData` 只放短整数；长数字拆高低 32 位，**不要**把 `long` 硬塞进
`ContainerData` 的 `int`。

---

## 3 地址与频道

### 3.1 主网要求与池头状态

- 池头主网节点 `REQUIRE_CHANNEL`；它必须在**含根服务器**的 AE 网格里：
  `RootServerDetector.findRoot(grid) != null`。没有根服务器 → `NO_ROOT`，不挂存储、不并卡。
- 根服务器可以是原版控制器 + `ifn:root_controller_unit`；池头不关心根服务器是几块控制器，
  只认 `RootServerDetector`。
- 池头在主网里占 **1 个频道 + 1 个租约**；它的 `DeviceAddress` 就是池地址。
- 池头不能放在工厂线缆上（工厂线缆对它返回 `NONE`，且 `FactoryBus` 扫描要排除它）；
  它可以和工厂路由器挂在同一张主网里，两者各占 1 频道/1 IP，互不影响。
- 池头不是 `AddressAuthority`：它不发任何地址，只从根 DHCP 领一个地址。
- 池头的状态机见 §2.1.4；`NO_ROOT` / `NO_CHANNEL` 时卡保留，修好自恢复。

### 3.2 共享 IP：租约只有一行，其他都是别名

**核心模型（NAT 语义）**：池头是主网上一台有租约的设备；连接器和池成员是「池内端点」，
对外只显示池头的地址。根服务器的租约表里**只有池头一行**，没有连接器/成员的行。

| 角色 | 有没有自己的租约 | `DeviceAddress` | 显示地址 |
|---|---|---|---|
| 池化控制器 | 有（根 DHCP 发） | 正常 `DeviceAddress` | 池地址；也是别名共享的地址 |
| 虚拟池连接器 | 没有 | `NONE` | `PoolBinding.sharedIp()`（池头的地址） |
| 过载连接器 | 没有 | `NONE` | 同上 |
| 池成员（子网设备） | 没有 | 不适用（子网） | 共享池地址（只显示，不参与主网路由） |
| Neo Eco 主机成员 | 没有 | 不写自己的地址 | 共享池地址 |

**要改的四个地方（都是小口子，但要一起改）**：

1. `DhcpBlockEntity.assignRound(...)`：
   ```java
   if (target instanceof IPoolActor actor && !actor.holdsPoolAddress()) {
       continue;   // 连接器/主机成员永远不从根 DHCP 领地址
   }
   ```
   `IPoolController` 的 `holdsPoolAddress()` 返回 `true`；连接器/主机返回 `false`。
2. `ChannelGate.reason(GridNode)`：
   - 池头：按普通设备走（有租约、地址在同网段、不冲突 → 放行）。
   - 连接器 / 主机成员：`IPoolActor` 且 `holdsPoolAddress() == false` → **直接放行**。
     理由：它占的是主网 1 个真实频道，但它的「地址」是池头的别名；在野时没有别名，
     也不该被「无 IP」踢掉——否则在野连接器连频道都没有，和你的「先占频道、后并池」矛盾。
     这是对 `design-v0.1` §1.2「IP 是准入证」的**一处显式例外**，只给池设备，别的设备不享受。
   - 已绑定、但池头的租约暂时无效（池头区块未加载/被拆）：连接器仍放行（它的子网还能跑；
     池视图标「池控制器未加载」）；池头恢复后自动续上。
3. `ChannelGate.addressOwners(...)` / 冲突计数：跳过 `IPoolActor` 非持有者；池头是唯一持有者。
   不做这一步，连接器的别名会被算成「同一地址的第二台设备」，界面天天报冲突。
4. `ChannelGate.prune(...)` / `RootControllerUnitBlockEntity.retain(...)`：租约表里只有池头的
   MAC；连接器/成员不写租约，自然不参与回收。池头节点离开网络 → 池头租约被回收；
   池头回来 → DHCP 重发，别名跟着新地址走（`sharedIp` 是实时读的，不缓存 IP 字符串）。

**在野连接器与 DHCP**：

- `DhcpBlockEntity` 完全跳过它，所以它永远没有自己的地址；界面写「未分配（在野）」。
- 池头插入记录卡后，连接器不是「获得一个新 IP」，而是「获得一个池地址别名」；
  这个别名就是池头当前的租约地址。池头还没地址（`NO_CHANNEL`）时，别名显示「池地址未分配」。
- 你的原话「只有池化控制器插入了记录信息的内存卡之后才会分配 IP」有两种读法，见 Q2：
  - **A（推荐）**：池头的 IP 在它接入根网络时就由 DHCP 发；「分配 IP」指的是连接器获得
    别名（= 插卡之后）。池头没有卡时是 `IDLE`，有地址但不共享给任何连接器。
  - **B（字面）**：池头也要等到第一张有效卡插入，才允许根 DHCP 给它发地址；之前它没频道，
    但界面还能开（方块交互不需要频道），插卡后 DHCP 发地址、池开始运作。
  - A 实现简单、故障少；B 更贴字面，但「先插卡再发地址」会让池头在插卡前看起来像离线。
    默认按 A 做，B 作为配置/拍板项。

**地址冲突**：

- 池头地址冲突（根 `isConflicted`）→ 池头 `CONFLICT`，不挂存储；连接器别名一起标红。
- 两个池头抢同一个连接器 → 由 `PoolBindingsSavedData` 裁决（§5.3），不是 IP 冲突。
- 连接器/成员不参与「同子网重复 IP」判定；它们没有独立 IP。

**池头搬家/换网**：

- 池头被拆下搬到另一张根网络：旧租约在旧网重算时回收；新网 DHCP 会给它发新地址。
  现有 DHCP 对「身上带着旧网段地址」的设备不会主动清（`assignRound` 只在同网段时补租约），
  所以池头 `serverTick` 要加一条：`DeviceAddress` 存在但不在当前根网段 → 清成 `NONE`，
  让 DHCP 重发；界面报「地址已更新」。
- 池头地址变了，连接器的 `sharedIp` 实时跟着变；不需要重新插卡。

### 3.3 频道：主网 1 + 子网 16/128（池位）

#### 3.3.1 AE2 的真实频道表

AE2 19.2.18 的 `GridNode#getMaxChannels()`：普通节点 8 × `ChannelMode.cableCapacityFactor`，
致密节点 32 × factor；服务器 `channels` 默认 `DEFAULT`（factor 1）。无控制器子网（ad-hoc）
的上限是 `ChannelMode.getAdHocNetworkChannels()`：DEFAULT 8 / X2 16 / X3 24 / X4 32。

| 服务器频道模式 | 普通线缆一根 | 致密线缆一根 | 无控制器子网总上限 |
|---|---|---|---|
| DEFAULT（默认） | 8 | 32 | 8 |
| X2 | 16 | 64 | 16 |
| X4 | 32 | 128 | 32 |

**结论**：16 和 128 都不是「每个方块固定给 N 个」的原生能力；它们要么是
「某档频道模式 + 某类线缆」的结果，要么是 IFM 自己的池位账。

#### 3.3.2 连接器子网怎么给频道

- 连接器是子网的**单方块控制器**（继承 `ControllerBlockEntity`），所以子网是真 AE 控制器网：
  - 子网控制器节点 `CANNOT_CARRY`，不占子网频道，只做寻路源；
  - 子网的第一根线缆是瓶颈：普通线 8（×模式），致密线 32（×模式）；
  - 子网里可以正常放 AE2 机器、合成 CPU、量子计算机、Neo Eco 主机；它们按原本逻辑吃频道。
- **池位预算**（16 / 128）是 IFN 的准入账：
  - 一个要频道的成员占 1 池位；多方块整体 1 池位；
  - 前 16 / 128 个进池；第 17 / 129 个起标「池满」，不进池的存储/合成/并行汇总；
  - 这是**软上限**：AE2 可能仍然给第 17 个成员发频道（如果线缆够），但它不在池里。
    界面把「池容量 16/16」和「线缆容量」分开写，不混。
- **硬上限的可选做法（S2，需拍板）**：
  - 在子网网格创建时，把该网格的频道模式设成 X2（普通）或 X4（过载）：
    `((PathingService) subnetGrid.getPathingService()).setForcedChannelMode(ChannelMode.X2/X4)`。
  - 该设置只影响**这一张子网**（`PathingService` 是 per-grid 的；`cm` 会随节点存档恢复），
    不动主网，不动 AE2 的寻路算法。
  - 代价：`PathingService` 是 AE2 内部类，不是公开 API；版本升级可能断。要用它，必须
    在 S2 里验：只影响子网、能持久化、主网仍是服务器配置、接口出问题时降级为「只做池位」。
  - 即使 X2，普通线 16、致密线 64；玩家用致密线仍能超过 16，池位会拦住「进池」，但拦不住
    AE 给频道。所以「16 硬上限」严格说只在「普通线 + X2」时成立；要绝对硬，只能改寻路
    （不做）。
- **不做什么**：
  - 不为了 16/128 去改 `PathingCalculation.tryUseChannel`；
  - 不伪造 `GridNode.maxChannels`；
  - 不把子网做成 ad-hoc 再假装 16（默认 ad-hoc 只有 8，X2 才是 16，且是全局配置）。

#### 3.3.3 方案对比（C1 的选项）

| 方案 | 做法 | 16 | 128 | 代价 |
|---|---|---|---|---|
| **A 池位预算（推荐 MVP）** | 子网控制器 + IFN 池位准入；AE 原生容量照旧 | 池容量 16；实际频道 8/32 看线缆 | 池容量 128；实际 32/128 看线缆+模式 | 16/128 不是 AE 硬上限；要跟玩家说清楚 |
| B 每子网频道模式 | A + `setForcedChannelMode(X2/X4)` | 普通线 16（致密线会超） | 致密线 128（X4） | 碰 AE2 内部类；S2 验；升级风险 |
| C 多子网口/多节点 | 2 个普通口 = 16；4 个致密口 = 128；每个口一张子网 | 真 16（两条独立 8） | 真 128（四条独立 32） | 方块要 2/4 个子网节点；布线复杂；两个子网口连到同一张网会合并，预算要另算 |
| D 改 AE2 寻路 | 自定义频道提供者 | 想要多少都行 | 想要多少都行 | 违反「不改寻路」；不做 |

**推荐**：v1 用 A（能落地、不碰内部）；S2 通过且你点头，再给 B 作为「严格模式」；
C 只在 B 失败、且你坚持硬上限时考虑。

#### 3.3.4 主网 1 频道与池头的频道账

- 池头：1 个主网频道 + 1 个租约。
- 每个连接器：1 个主网频道（`REQUIRE_CHANNEL`）；不另占租约。
- 一个池 9 个连接器 = 主网上 10 个频道（1 池头 + 9 连接器）+ 1 个租约。
- 过载连接器也是 1 个主网频道；128 是池位，不是主网频道。
- 主网频道由根网络/线缆决定；如果主网线缆不够，池头/连接器会 `MISSING_CHANNEL`，
  界面报「主网缺少频道」，不是池位问题。

### 3.4 五档状态复用（池成员）

| 状态 | 池成员的判据 | 池头/连接器上的表现 |
|---|---|---|
| 设备离线 | 不在连接器子网网格里；或连接器没有子网 | 成员列表灰；连接器 `NO_SUBNET` |
| 在线，但是缺少频道 | 在子网里，但 `node.meetsChannelRequirements() == false`（子网线缆不够 / 控制器冲突 / 没电） | 成员黄；连接器 `NO_POWER` / `SUBNET_CONFLICT` |
| 在线，但是缺少上行 | 有子网频道，但连接器在野（没有池绑定），或池控制器未加载 | 成员黄；连接器 `WILD` / `BOUND_OFFLINE` |
| 在线，但是上行被占用 | 池位已满（第 17/129 台）、同一连接器被两个池声称、池头冲突 | 成员红；连接器 `ONLINE` 但池头 `CONFLICT` |
| 在线 | 子网频道 + 池位 + 池绑定都满足 | 成员绿；可汇总 |

说明：这套五档是 `FactoryBus.DeviceState` 的同一套词，但判据是池自己的，**不要**直接复用
`FactoryBus.stateOf`（它算的是 1024 总线）。以后可以抽一个共享枚举，但 v1 先各算各的，
避免为了复用去改工厂总线。**[推]**

### 3.5 与 1024 工厂总线、路由器 1 频道/1 IP 的边界

| 维度 | 集成工厂总线 | 池 |
|---|---|---|
| 频道来源 | 集成工厂控制器，1024，内部总线 | 池头不供频道；连接器是子网控制器 |
| 地址 | `192.168.0.0/24`，工厂 DHCP | 池头在主网 `10.0.0.0/16` 的根租约；连接器/成员是别名 |
| 主网出口 | 工厂路由器：1 频道 / 1 IP | 池头：1 频道 / 1 IP；连接器：各 1 频道，无独立 IP |
| 隔离 | 工厂线缆只朝工厂设备/ AE 机器暴露 | 池连接器的主网口接 AE 线缆；工厂线缆对它返回 `NONE` |
| 资源汇总 | `FactoryBusStorage`（驱动器）+ 总线成员 | `PoolStorage`（子网存储）+ 合成/并行账 |
| 互操作 | 工厂路由器可以把总线存储挂到主网 | 池头可以把池存储挂到主网；两者可以在同一张主网并存 |

**要动的隔离口子**：

- `FactoryCableBlockEntity.isForbiddenNeighbor(...)` 增加 `PoolControllerBlock` / `PoolConnectorBlock`；
- `FactoryBus.of(...)` 的外部设备扫描排除这两个方块；
- `FactoryCableBlockEntity` 的 `getGridConnectableSides` 对池方块返回 `NONE`，不让自己和池的
  主网口/子网口连上；
- 池连接器的子网口也不接受工厂线缆（工厂线缆本身返回 `NONE`，所以 AE2 不会连；但
  `FactoryBus` 扫描要排除连接器，避免把连接器当工厂设备）。
- 这些是**代码改动**，本文只列清单，不在这一轮改。

## 4 池里有什么：成员、存储、并行、算力

### 4.1 成员发现：子网就是成员表

- 连接器的**子网网格**就是池成员的来源：子网里所有节点，按方块实体归并，
  一根线缆上的多个部件算一台；`GridFlags.MULTIBLOCK` 的多方块整体算 1 台 / 1 池位。
- 分类（按优先级，先认先算）：
  | 种类 | 认法 | 贡献 |
  |---|---|---|
  | ME 驱动器 / 存储元件 | 方块实体实现 `IChestOrDrive`，或 `CellStats.ofNeoEco` 认出的 NeoEco 驱动器 | 存储容量、已用、槽位；内容进子网存储 |
  | 合成 CPU | 子网 `ICraftingService.getCpus()` 返回的 `ICraftingCPU`；一个 CPU 集群算 1 台 | 合成存储（算力）、并行 |
  | 量子计算机 | 高级 AE 的量子计算机若注册为 `ICraftingCPU`（通常是），自动归入上一行；否则走可选适配器 | 合成存储、并行、量子任务数（有就显示） |
  | Neo Eco 子系统 | Neo Eco 主机带领的多方块；一个主机算 1 台 | 存储 / 合成 / 计算，按 Neo Eco 自己的能力接口取 |
  | 普通机器 | `IInWorldGridNodeHost` / `IStorageProvider` / 其他 AE 机器 | 频道 1；有存储的进存储，有合成的进合成；认不出就只显示名字 |
  | 外接存储 | 存储总线后面的容器 | 内容进子网存储；容量按 `CellStats` 能读多少读多少 |
- **「直接相连」的判定**：在连接器的子网网格里就算；不要求设备贴着连接器，经过子网线缆
  也算。子网之外的东西（主网、别的子网、工厂线缆）不算。
- 成员键：`PoolMemberKey(dimension, BlockPos, kind)`；多方块用集群边界最小点。
  **位置不是身份**：设备被拆走再放回去，算新成员（和 AE2 的机器一样）；不追旧账。
- 缓存：每 20 tick 扫一次子网节点表；子网节点增删（`IGridNodeListener` 的状态变化 /
  `Grid` 事件）时标脏，下一次 tick 重算。**不每 tick 全扫**。
- 成员排序：先按连接器槽位 0..8，再按到连接器距离，再按 `BlockPos`；池位准入用这个顺序，
  保证同一个池每次打开看到的「谁进了、谁满了」一致。

### 4.2 存储：一份合并的 `MEStorage`

- `PoolStorage implements MEStorage`，持有一组 `PoolConnectorRef`（池 UUID、连接器 UUID、
  维度、位置）；每次访问时通过 `PoolRegistry` 解析成加载中的连接器，再取
  `subnetGrid.getStorageService().getInventory()`。**不持有方块实体强引用**，避免区块卸载泄漏。
- `getAvailableStacks(KeyCounter out)`：按槽位顺序把每个连接器的子网库存并进去；
  同一键只出现一次，数量相加；顺序稳定。
- `insert` / `extract`：按槽位顺序遍历连接器；`Actionable.SIMULATE` 绝不改动；
  每个连接器的子网 `MEStorage` 自己处理模拟/执行。**不做跨连接器的原子事务**：
  一个 insert 可能在第一个连接器放一半、第二个放另一半；这是 AE2 存储的常规语义，
  不假装原子。
- `getDescription()`：`ifn.pool.storage` → 「池化存储」。
- 容量数字（界面用，不是内容）：
  - `CellStats.of(drive)` 汇总所有 `IChestOrDrive` 成员的 `totalBytes` / `usedBytes`；
  - `CellStats.ofNeoEco(be)` 认 NeoEco 驱动器（已有反射，复用）；
  - 认不出字节的存储单元只报数量（`CellStats.amount`），**不把未知当 0 字节**；
  - 界面写「12.4 MB / 48.0 MB」，下面小字「另有 n 个存储单元只计数量」。
- 挂载：
  - 池头 `IStorageProvider.mountInventories(storageMounts)`：
    ```java
    if (!hasRoot() || !getMainNode().isOnline()) return;
    storageMounts.mount(poolStorage(), 0);
    ```
  - 一个池只挂**一份**；连接器不各自往主网挂，避免同一份存储挂两次、优先级打架。
  - 成员增删、连接器上下线、池卡变化：`PoolStorage` 的哈希变 → 池头
    `IStorageProvider.requestUpdate(getMainNode())`；**不要**每 tick 请求。
  - 池头没有根服务器 / 没频道：`mountInventories` 直接 return，AE2 会把这一个挂载移除；
    池存储从主网消失，但子网里的东西一个不动。
- 主网终端：不需要新终端；主网自带的存储终端/合成终端看到的就是这份挂载。池头自己的界面
  只做「池」和「成员」，不做第二个存储终端。
- 池成员被拆/区块卸载：`PoolRegistry` 解析不到 → 该连接器整段从 `PoolStorage` 里跳过；
  界面「n 个连接器未加载」；不阻塞其他连接器。存储内容仍在磁盘/元件里，不丢。

### 4.3 并行与算力：从子网的合成服务读

- 每个连接器的子网有自己的 `ICraftingService`，池头不需要认识每一块合成存储：
  ```java
  record PoolCraftingStats(
      int cpuCount,
      long storageBytes,     // 合成存储总量（“算力”）
      long availableBytes,   // 当前可用
      int coProcessors,      // 并行
      long quantumTasks      // 高级 AE 有就填，没有就 0
  ) {}
  ```
- 取法：
  1. `subnetGrid.getCraftingService().getCpus()`；
  2. 对每个 CPU：
     - `getAvailableStorage()`、`getCoProcessors()` 是公开 API，直接加；
     - 总合成存储：如果实现是 `CraftingCPUCluster`，遍历 `getBlockEntities()` 里的
       `CraftingBlockEntity`，加 `getStorageBytes()`；这是 AE2 内部类，但方法是 public，
       列为兼容风险 R5；拿不到就退回 `getAvailableStorage()`，界面标「可用」而不是「总量」；
     - 高级 AE 量子计算机的 CPU 如果不是 `CraftingCPUCluster`，用公开的
       `getAvailableStorage()` / `getCoProcessors()`；总量拿不到就只报「可用」。
- **三个数字分开，不混**：
  - **存储** = ME 存储字节（`CellStats` 汇总）；
  - **算力** = 合成存储字节（合成存储器提供的那个）；
  - **并行** = 协处理器数。
  界面一行一个，单位都是 B / 个；不把「算力」写成「CPU 占用」。
- 去重：一个合成 CPU 多方块由多个 `CraftingBlockEntity` 组成，`getCpus()` 只给一个
  `ICraftingCPU`；按 CPU 算一次，**不要**再按方块算一遍。量子计算机同理。
- Neo Eco 子系统：主机 + 多方块算 1 台；如果 Neo Eco 的计算子系统不是 AE2 的
  `ICraftingCPU`，用它的能力接口/反射取（§6.3）；取不到就显示「—」，**不写 0**。
- 池位满 / 子网没频道：成员仍然在列表里，但状态是「缺频道」或「池满」；
  它的合成/存储**不汇总**，避免把不可用的资源算进池。

### 4.4 把并行/算力分享给 AE 网络：C3 的三种落法

AE2 的自动合成只认主网 `ICraftingService.getCpus()` 里的 CPU；这个集合只由
`CraftingBlockEntity` 集群组成。池头不是 `CraftingBlockEntity`，所以**不能**直接把自己的
并行/算力塞进主网的 CPU 列表。

| 方案 | 做法 | 玩家能得到什么 | 代价 |
|---|---|---|---|
| **A MVP：只挂存储** | 池头只实现 `IStorageProvider`；并行/算力在池面板、眼镜、LoomOS 里用 | 主网能存取池的存储；自动合成**不会**自动用池的并行/算力 | 不满足「并行/算力分享到 AE 网络」的字面 |
| **B 池 CPU 桥** | 新增一个 `PoolCpuBridgeBlockEntity extends CraftingBlockEntity` 的方块，放在主网；它 `getStorageBytes()` 报池的合成存储、`getAcceleratorThreads()` 报池的并行；AE2 把它当一台真的合成 CPU | 主网自动合成能选到「池 CPU」，用池的存储/并行加速；合成用的样板供应器/机器仍在主网 | 多一个方块；`CraftingCPUCluster.addBlockEntity` 对单块协处理器 >16 会抛异常，超过 16 并行要拆多个桥；和相邻 AE 合成方块可能并进同一个多方块；要处理池变化时的 `GridCraftingCpuChange` 刷新 |
| C 池侧合成执行器 | 池自己做合成调度，用池子网的样板/机器；主网通过一个自定义终端/请求器接入 | 池是一个独立的合成执行器 | 工作量大；不是 AE2 原生自动合成；v1 不做 |
| D 改 AE2 内部 | mixin `CraftingCPUCluster` 注入虚拟存储/协处理器 | 最像原生 | 版本脆弱；违反「能用成熟组件就别自研」；不做 |

**推荐**：v1 做 A；如果「AE 自动合成必须直接吃池的并行/算力」，再做 B，并把 B 单独写成
一个可选方块（不塞进池头方块，避免 `ControllerBlockEntity` / `CraftingBlockEntity` 的继承
打架）。B 的前提是池的存储已经挂到主网（A 已做），否则 CPU 有存储数字但拿不到东西。

**B 的边界要提前说清**：
- 池 CPU 桥只是把池的**合成存储 + 并行**借给主网；合成实际发生在主网的样板供应器/机器上，
  不是池子网里的机器。池子网里的合成 CPU 是「资源提供者」，不是「执行者」。
- 单块桥最多报 16 并行（AE2 的硬限制）；池有 128 并行就要 8 个桥，或者以后想别的办法。
- 桥在池成员变化时要刷新 CPU 列表；不能让 AE2 缓存旧数字。

### 4.5 成员增减、区块卸载、重启

| 事件 | 池头 | 连接器 | 成员 | 数据 |
|---|---|---|---|---|
| 设备接上子网 | 20 tick 内出现在成员列表 | 标脏 | 状态「在线」或「缺频道」 | 无 |
| 设备拆走 | 下一次刷新消失 | 标脏 | 从子网移除 | 存储元件里的东西还在 |
| 连接器区块卸载 | 该连接器的存储/成员从池视图去掉，标「未加载」 | 方块实体移除，绑定缓存留在 NBT | 不可见 | 不丢 |
| 池头区块卸载 | 池视图暂时没有头；连接器标「池控制器未加载」 | 子网继续跑 | 仍有子网频道，但不进池 | 不丢 |
| 世界重启 | 读 9 格卡 + SavedData 重建 | 读 NBT 绑定缓存，和 SavedData 校正 | 重新扫子网 | 不丢 |
| 池位满 | 多出来的成员标「池满」 | 仍在线 | 不进池汇总；子网频道看 AE | 无 |
| 池位腾出 | 下一轮自动补进（按稳定顺序） | — | 从「池满」变「在线」 | 无 |

- 池位腾出是自动的，不需要玩家重新插卡；但**顺序是排好的**，不是「谁先连谁进」——
  这样玩家拆一台不会导致另一台莫名其妙被踢。
- 重扫频率 20 tick；成员超过 64 台时只重算变化的部分（按成员键 diff），不整表重建。

### 4.6 「单台计算机」与 LoomOS 的接口（只留钩子）

池头对外暴露：
```java
record PoolResources(
    long storageUsed, long storageTotal,
    long craftingBytes, int parallel,
    int connectors, int members,
    DeviceAddress address
) {}
```
- 以后 LoomOS 要把它当「一台计算机」：`proc` 可以读 `parallel`/`craftingBytes` 做算力账，
  `net` 可以读 `address` 做共享地址，`vfs` 仍走工厂磁盘（池存储不是 LoomOS 的卷）。
- v1 **不**实现 LoomOS 集成，也不声称池已经是一台能跑 LoomOS 的机器；只把 `PoolResources`
  这个只读接口留给以后。**[推]**

---

## 5 连接器与池的生命周期

### 5.1 内存卡记录（连接器 → 卡）

1. 玩家手持**应用能源 2 的内存卡**（`ae2:memory_card`），shift 右键一个在野连接器。
2. AE2 的 `AEBaseEntityBlock.useItemOn` 识别 `IMemoryCard` + `isInAlternateUseMode`：
   先 `MemoryCardItem.clearCard(card)`，再 `be.exportSettings(SettingsFrom.MEMORY_CARD, builder, player)`。
   **顺序注意**：「已绑定就拒绝」必须在 `PoolConnectorBlock.useItemOn` 里、`super` 之前判
   （§2.3.3），不能只靠 `exportSettings`——否则玩家卡上的旧数据会先被清掉。
3. `PoolConnectorBlockEntity.exportSettings(...)`：
   - `poolId != null` → 拒绝导出，提示「已经并入池，先取出卡/解除」；
   - 否则写 `PoolLink(connectorId, dim, pos, player.getUUID(), 1)`，
     `AEComponents.EXPORTED_SETTINGS_SOURCE` = 方块名；
   - 不写升级、优先级、配置库存（连接器没有这些）。
4. 卡上出现 `ifn:pool_link`；tooltip 显示连接器名/位置/「在野」。
5. 卡是 stack 1；不会被复制成多张。用创造模式复制/NBT 复制出的副本，在绑定唯一性上
   会被 `PoolBindingsSavedData` 拦住（§5.3）。

**失败情形**：

| 情形 | 结果 |
|---|---|
| 连接器已经绑定某个池 | 拒绝导出；提示先解除 |
| 连接器正在被别的玩家/自动化占用 | 以服务端 `PoolBindingsSavedData` 为准；导出成功但插入时可能被拒 |
| 卡上已有旧 `PoolLink` | `clearCard` 先清掉旧组件；导出覆盖 |
| 卡不是应用能源 2 的内存卡（是 IFN 的 RAM 卡） | 不触发；提示「池连接卡要用应用能源 2 的内存卡」 |

### 5.2 插入九格（卡 → 池头，并入池）

1. 卡放进池头九格中的任意空格（GUI 或漏斗）。
2. `PoolLinkSlot` 过滤器先认 `ae2:memory_card` + `ifn:pool_link`；不认的卡在 `mayPlace` 就被挡。
3. `onChangeInventory`（服务端）执行 `PoolBindingService.adopt(controller, slot, card, player)`：
   - 池头必须在根服务器网络里且在线（`NO_ROOT` / `NO_CHANNEL` 拒绝，卡退回）；
   - 卡版本认不出 → 拒绝（不猜旧版）；
   - 连接器 UUID 必须存在（`PoolRegistry` 或 SavedData）；不存在 → 「连接器已丢失」；
   - 同一连接器已在本池另一格 → 「已经在本池里」；
   - 同一连接器已属于别的池 → 「连接器已被别的池使用」；
   - 九格已满（不应该发生，插入的就是空格）→ `POOL_FULL`；
   - 玩家不是池主 → 拒绝（除非以后加权限）；
   - 连接器当前未加载 → 允许「挂起绑定」：写 SavedData + 卡的槽位；连接器加载时校正；
     如果加载后发现连接器已经被别的池绑定，池头把这张卡标红，**不静默踢掉别的池**。
4. 成功：
   - `PoolBindingsSavedData` 写 `PoolRecord` + `ConnectorRecord`；
   - 连接器（如果加载）写 `PoolBinding` 缓存；标脏；
   - 池头请求存储刷新；
   - 动作栏「已并入池」；连接器状态从 `WILD` → `ONLINE`/`BOUND_OFFLINE`。
5. 卡**留在槽里**，它是成员凭证；拔出即解除（§5.2.1）。

**批量插入**：漏斗/自动化一次插多张，按槽位顺序逐张走同一套校验；任何一张失败只退那一张，
不影响前面成功的。**[推]**

#### 5.2.1 拔出卡 = 解除

- `PoolLinkSlot.onTake`（或库存变化）→ `PoolBindingService.release(controller, slot, player)`：
  - 删 SavedData 的 `ConnectorRecord`；
  - 连接器（加载时）清 `PoolBinding`，回 `WILD`；子网继续跑，池存储立刻少一段；
  - 池头请求存储刷新；
  - 卡回到玩家手里（或掉在脚边）。
- 解除**不删**连接器的子网、不删任何存储内容、不拆连接器。
- 解除时连接器未加载：只删 SavedData；连接器加载后按 SavedData 校正为 `WILD`。
- 解除时池头未加载：不可能（卡在池头里才能解除）；如果池头被拆，卡随方块掉落，
  `PoolBindingsSavedData` 在池头拆除时把池标记解散（§5.4）。

#### 5.2.2 重复、复制、偷卡

- 同一连接器在两格：第二张拒。
- 同一连接器在两个池：`PoolBindingsSavedData` 以连接器 UUID 为键，先到先得；后到的池拒。
- 卡副本（创造/NBT/命令）：副本的 `connectorId` 相同，绑定唯一性会拦住；**卡不是密钥**，
  但复制卡不能复制连接器。
- 卡被别的玩家捡到：插入需要池主权限；如果池主允许，另说。v1 不做「卡密码」。

### 5.3 ID、绑定唯一性、`PoolBindingsSavedData`

**ID**

| ID | 生成 | 存在哪 | 用途 |
|---|---|---|---|
| `poolId` | 池头第一次 `onLoad` 随机 UUID | 池头 NBT + SavedData | 池的身份 |
| `controllerId` | 池头第一次 `onLoad` 随机 UUID（可以和 `poolId` 分开，也可以复用；推荐分开） | 池头 NBT + SavedData | 区分「同一台控制器换池」 |
| `connectorId` | 连接器第一次 `onLoad` 随机 UUID | 连接器 NBT + `PoolLink` + SavedData | 连接器身份；**不用坐标** |
| `PoolLink.version` | 常量 1 | 卡组件 | 兼容 |

**`PoolBindingsSavedData`**（每个服务器一份，存主世界 `data/ifn_pools.dat`）：

```java
final class PoolBindingsSavedData extends SavedData {
    Map<UUID, PoolRecord> pools;          // poolId -> 池
    Map<UUID, ConnectorRecord> connectors;// connectorId -> 连接器绑定
    Map<UUID, HostRecord> hosts;          // hostId -> Neo Eco 主机绑定

    record PoolRecord(
        UUID poolId, UUID controllerId,
        ResourceKey<Level> dimension, BlockPos pos,
        UUID owner, boolean dissolved,
        Set<UUID> connectorIds, Set<UUID> hostIds
    ) {}

    record ConnectorRecord(
        UUID connectorId, ResourceKey<Level> dimension, BlockPos pos,
        UUID poolId, UUID controllerId, int slot, long boundAt
    ) {}

    record HostRecord(
        UUID hostId, ResourceKey<Level> dimension, BlockPos pos,
        UUID poolId, UUID controllerId, long boundAt
    ) {}
}
```

**三份状态的分工**（避免「到底谁说了算」）：

| 状态 | 权威 | 副本 | 校正 |
|---|---|---|---|
| 池头九格里的卡 | **权威**（池自己的成员表） | — | 槽位变化时写 SavedData |
| `PoolBindingsSavedData` | **唯一性权威**（跨池、跨区块） | — | 池头/连接器加载时读 |
| 连接器 NBT 的 `PoolBinding` | 缓存 | 从 SavedData/池头卡推 | 加载时校正；不一致报错，不静默改 |

- **加载顺序**：
  1. 池头先加载：读 9 格卡；对每张有效卡，若 SavedData 没有记录就补；若记录属于别的池，
     这张卡标红，不并；若连接器 UUID 在 SavedData 里属于本池但槽号不同，以卡所在槽为准。
  2. 连接器加载：读 SavedData；若没有记录、但 NBT 有 `poolId` → 说明池记录丢了/池被拆了，
     清成 `WILD`，提示「池已不存在」；若 SavedData 有记录 → 写缓存，校正槽号/池头位置。
  3. SavedData 丢了（存档修复/误删）：池头加载时从 9 格卡重建；连接器加载时如果池头还没
     加载，先按 NBT 缓存挂着，等池头加载后再校正；**不自动把连接器判成在野**，避免丢绑定。
- **池头拆除**：`PoolRecord.dissolved = true`，从 `pools` 移除；`connectors` 里属于它的记录
  删除；连接器下一轮刷新回 `WILD`（如果连接器未加载，加载时看到记录没了 → `WILD`）。
- **连接器拆除**：`ConnectorRecord` 保留但标「丢失」？更简单：池头刷新时解析不到连接器，
  把槽位标「连接器已丢失」，**不自动删卡**；玩家取卡时删记录。SavedData 里记录可以保留，
  等玩家取卡/重新记录时清理；不要因为区块没加载就删。
- **池头/连接器换位置**：位置只是显示与解析提示；身份是 UUID。池头搬家后 SavedData 的
  `dimension/pos` 更新；连接器搬家后 `PoolLink` 的位置是记录时的位置，解析以 UUID 为准，
  位置对不上只影响「找不到」的提示。

### 5.4 拆、卸载、重启、根服务器缺失

| 事件 | 池头 | 连接器 | 池 | 玩家看到 |
|---|---|---|---|---|
| 池头被拆 | 9 格卡 + 量子槽 + 方块掉落 | 下一轮变 `WILD`（子网继续） | SavedData 标记解散，记录删除 | 「池已解散，连接器回到在野」 |
| 连接器被拆 | 卡还在九格，标「连接器已丢失」 | 方块掉落；子网没了 | 该连接器从池视图移除 | 「连接器已丢失，取出这张卡」 |
| 池头区块卸载 | 池头不可用 | 保持缓存绑定，状态 `BOUND_OFFLINE` | 暂不可见 | 「池控制器未加载」 |
| 连接器区块卸载 | 该连接器从池视图去掉 | 方块实体移除，NBT 绑定保留 | 其余连接器正常 | 「n 个连接器未加载」 |
| 两边都卸载 | — | — | 不可见 | 同上 |
| 世界重启 | 读卡 + SavedData 重建 | 读 NBT + SavedData 校正 | 重建 | 自动恢复 |
| 根服务器缺失 | `NO_ROOT`，不挂存储 | 仍可子网运行；池绑定保留；`BOUND_OFFLINE` | 不运作 | 「主网没有根服务器」 |
| 根服务器回来 | 自动恢复 | 自动恢复 | 自动恢复 | 无需重新插卡 |
| 池头租约被回收 / 地址变 | 别名实时跟着变 | `sharedIp` 更新 | 存储短暂重建 | 「池地址已更新」 |
| DHCP 冲突（两台池头同地址） | `CONFLICT`，不挂存储 | 标红 | 不运作 | 「池地址冲突」 |
| 量子链接断开 | 连接器主网节点掉线 | `QUANTUM_OFFLINE` | 该连接器离线 | 「量子链接断开」 |

**「不静默」原则**：任何解除/失效都由玩家动作或明确的故障状态触发；故障恢复后自动回到
原状态，不需要重新插卡。**不因为区块没加载就删绑定**。

### 5.5 权限与安全

- 池头有 `owner`；只有池主能把卡插进九格、能绑主机卡、能拆池头（方块保护另说）。
- 连接器有 `owner`（放置者）；记录卡要求记录者是连接器主人，或连接器无主（自动化放置）。
- 卡是「钥匙」不是「密码」：拿到卡的人可以尝试插入别的池，但池主权限 + 连接器主人
  两道门会拦。**不加密卡**，也不做「卡绑定玩家」；v1 够用。
- 连接器的 2 格量子槽：只有连接器主人/池主能取放；量子链接跨维度，谁拿到一对量子
  谁就能连，所以要靠方块权限和「量子卡不放公共箱子」的常识。GuideME 写明。
- 以后接 AE2 的安全终端/团队权限，不在这版。

### 5.6 边界情形速查

| 情形 | 处理 |
|---|---|
| 9 格全满，第 10 个连接器 | 没有第 10 格；玩家换一个池头（另一个池） |
| 同一张卡插两次 | 第二次拒绝；卡退回 |
| 同一个连接器两个池都要 | SavedData 先到先得；后到的池拒绝 |
| 卡指向的连接器已被拆 | 槽位标「连接器已丢失」；取卡删记录 |
| 池头拆了，连接器还没加载 | 连接器加载时看 SavedData 记录已删 → `WILD` |
| 连接器拆了，池头还没加载 | 池头加载后解析不到 → 标「已丢失」，卡保留 |
| 池头在野（无根服务器）插卡 | 拒绝；卡退回；根服务器修好后再插 |
| 在野连接器被 DHCP 发地址 | 不会；DHCP 跳过池设备 |
| 池头地址冲突 | 池头 `CONFLICT`；不挂存储；连接器标红 |
| 子网超过池位 | 多出的成员「池满」；不进汇总；AE 频道看线缆 |
| 子网超过 AE 原生频道 | 多出的成员「缺频道」（子网真没频道）；池位可能还有空 |
| Neo Eco 主机卡插进不在主网的主机 | 拒绝/标「主机不在主网」；卡留在主机里，可取出 |
| 过载连接器没装闪电科技 | 方块可存在但无合成表；tooltip 写明需要闪电科技 |

## 6 附属模组：量子桥卡、过载连接器、Neo Eco 主机卡

三个附属都用**软依赖**：核心 jar 不 import 它们的类；只在 `ModList.get().isLoaded(...)`
为真时加载 `compat/` 下的适配器，适配器内部用反射或 `compileOnly` + 运行时类存在性检查。
没装附属时：方块/物品可以存在（避免删 ID），但没有合成表、GuideME 写「需要……」、
相关槽位不显示。**[推]**

### 6.1 量子桥卡：跨维度 / 远距离的「迷你量子链接」

#### 6.1.1 先纠正一个名字

需求里说「高级 AE 附属的量子桥卡」。仓库里能查到的实际物品是 **AE2WTLib**
（`.watsrc/de/mari_023/ae2wtlib`）的 `ae2wtlib:quantum_bridge_card`：
它是无线终端的升级卡，用法是「卡 + 一个纠缠量子放终端，另一个放网络上的量子桥」。
高级 AE（AdvancedAE）本身加的是**量子计算机**（合成 CPU 多方块），不是这张卡。
所以本设计按 **AE2WTLib 的量子桥卡**做；如果你指的是别的物品，请在 Q5 指出，
兼容层按**物品标签**而不是硬编码 ID。

#### 6.1.2 槽位与配对

- 连接器：2 格（0 = 量子桥卡，1 = 纠缠量子）。
- 池头：2 格（0 = 量子桥卡，1 = 纠缠量子），放在「量子」页；不占九格。
- 一对纠缠量子（`ae2:quantum_entangled_singularity`，组件
  `ae2:entangled_singularity_id`）必须来自同一对：两个物品的 ID 相同（AE2 用同一个
  `qe`，一边注册 `qe`、另一边查 `-qe`；我们按同样的符号规则做）。
- 链接状态：
  - 两边都没插 → 不显示「量子」页；
  - 缺一半 → `POOL_QUANTUM_UNPAIRED`；
  - 两边都插、ID 配对、区块加载 → 建连接，`QUANTUM_ACTIVE`；
  - 一边区块卸载 → 拆连接，`POOL_QUANTUM_OFFLINE`；加载后重建；
  - 取出任一半 → 拆连接，物品退回；**不消耗**量子（AE2 量子桥也不消耗）。

#### 6.1.3 连接怎么做：复用 AE2 量子桥的原语

- AE2 的 `QuantumCluster.updateStatus(...)` 用
  `GridHelper.createConnection(this.getNode(), sideB.getNode())` 把两张网并成一张；
  这是公开 API，且 AE2 自己就在跨维度用它。
- 我们的 `PoolQuantumLink` 做同样的事：
  ```java
  // 两边都 loaded、配对、active 时
  IGridConnection link = GridHelper.createConnection(
          connector.mainNetNode().getNode(),
          controller.getMainNode().getNode());
  ```
  - 连接建立后，连接器的主网节点**并进池头所在的主网**；连接器本地那根主网线缆上的
    所有设备也一起并进来（这是 AE2 量子桥的语义，不是只并连接器自己）。
  - 断开时 `link.destroy()`；区块卸载 / 方块拆除 / 取卡都要拆。
  - 不要用 `Locatables.quantumNetworkBridges()` 注册（那套只认 `QuantumCluster`）；
    自己维护 `PoolQuantumRegistry`（按链接 UUID / 量子 ID 索引），存
    `dimension + pos + connectorId + controllerId`；两边加载时查找。
- **代价与风险（C4）**：
  - 不是 AE2 的 3×3×3 量子桥多方块：没有量子环、没有 22 AE/t 的结构功耗、没有
    `ControllerValidator` 那套检查。我们会给连接器加一个量子链接的待机功耗（建议 22 AE/t，
    与 AE2 量子桥对齐），否则「跨维度白嫖」太便宜。
  - 持久化/区块卸载完全由我们管；AE2 的 `QuantumCluster` 有 `LevelEvent.Unload` 清理，
    我们也要在 `ServerLevel` 卸载时拆连接、加载时重建。**这是 S3 的核心。**
  - 两个节点合并后，主网的 `ChannelGate` 会对连接器的主网节点生效（它是池设备，放行）；
    主网频道由池头所在网络给，连接器的 1 频道算在主网账上。
  - 如果 S3 失败（跨维度 `GridConnection` 不稳定/存档丢连接），退路：
    - 要求两边各放一个**真的 AE2 量子网络桥**，我们的卡只做「授权/配对记录」；
    - 或者第一版只支持同维度远距离（不满足跨维度，明确写出来）。
- **玩家要看到的警告**：GuideME 写明「量子链接会把连接器这一侧的整张 AE 网络并进主网；
  如果你只想并连接器，请用一根短电缆只接连接器」。这是最容易被误解的行为。

#### 6.1.4 权限

- 量子卡/量子物品不是密钥；谁拿到一对谁就能连。连接器和池头的量子槽只有主人能取放；
  GuideME 提醒不要把量子放公共箱子。
- 一对量子同时只能连一对（连接器 ↔ 池头）；如果同一对出现在第三个地方，后建立的连接
  把前一个踢掉并报错（fail-closed，不静默双连）。

### 6.2 闪电科技：过载虚拟池连接器（128）

- 方块：`ifn:pool_connector_overload`；同一方块实体类，`PoolKind.OVERLOAD`，池位 128。
- 主网：仍然 1 频道；不因为过载多占主网频道。
- 子网：仍然是单方块控制器；**AE 原生一根致密线缆 32，要 128 需要**：
  - 每子网频道模式 X4（S2，内部 API）→ 致密线 128；或
  - 四条独立的致密子网分支（每口 32）→ 需要多个子网节点/口（方案 C）；或
  - 接受「池位 128，AE 实际只给 32」——多出来的成员会「缺频道」，池里能看见但用不了。
  推荐 S2 + X4 + 一条致密线；S2 不通过就明确告诉玩家「128 是池位，不是 AE 频道」。
- 合成：需要 AE2 闪电科技（mod id 待核实，工作区里 `.ae2lt` 是空目录；按 `ae2lt` 处理）。
  用 `neoforge:conditions` 的 `mod_loaded` 或数据包条件；没装时方块存在但无合成表，
  tooltip「需要 AE2 闪电科技」。
- 闪电资源：AE2LT 把闪电做成 ME 可存资源；需求说「其他属性不变」，所以**不额外收闪电**。
  如果 AE2LT 的过载设备本来要闪电，再单独议；不要自己发明一个消耗。
- 外观：普通连接器换暖橙/过载纹理；方块状态 `active/linked` 同普通。
- 128 池位满：第 129 台「池满」；和普通连接器同一套逻辑，只是 budget 不同。

### 6.3 Neo Eco：池化连接卡与主机成员

#### 6.3.1 它和连接器不是一条路

- 连接器：**自己建子网**，给 16/128 池位；设备挂在它的子网上。
- Neo Eco 主机卡：**不建子网、不额外给频道**；主机用它自己的 AE 连接（主机原本怎么连
  就怎么连），只是「被池认为是连接器」，把主机带领的多方块子系统并进池。
- 因此主机成员：
  - 不占连接器的 16/128 池位；
  - 不占额外的池 IP（共享池地址）；
  - 频道按主机原本的逻辑占（主机自己的 AE 节点 + 多方块）；
  - **一个主机 + 它带领的多方块结构 = 一台机器 / 一个成员**；
  - 主机必须在主网上（或通过量子链接并进主网），否则池头看不到它。

#### 6.3.2 卡的方向：卡带池 ID 进主机

需求原话是「将其插入 Neo Eco 子系统的主机后，将这个主机认为是连接器」。所以方向和
连接器卡相反：

1. 新物品 `ifn:pool_host_card`（空白）。
2. 右键池头（池主）→ 卡上写 `PoolHostLink(poolId, controllerId, dim, pos)`；
   卡 tooltip 显示池名/地址。
3. 把卡插进 Neo Eco 主机的卡槽/升级槽（具体槽位由 Neo Eco 的 API 决定；S4 验）。
4. 主机成为池的**主机成员**：
   - 池头成员列表出现「Neo Eco 主机」；
   - 主机共享池地址（`sharedIp`），不写自己的 `DeviceAddress`；
   - 主机把它的存储/合成/计算能力报给池（按 Neo Eco 的能力接口/反射）；
   - 池头不把它当子网连接器，不要求它接池头的线缆。
5. 取出卡 / 拆主机 → 主机退出池；池头移除成员；不删主机数据。

#### 6.3.3 主机槽位不存在怎么办

Neo Eco 的主机可能没有「卡槽」，或者槽位不接受外来物品。S4 先验：
- 有槽：插卡；
- 没槽：右键主机把卡「贴」上去（卡不消耗，相当于一个附件），再右键取下；
- 都不行：v1 不做主机卡，只做连接器；在 GuideME 写明「需要 Neo Eco 提供可插入的槽位」。
不要为了这个去 mixin Neo Eco 的界面/库存。

#### 6.3.4 能力读取

- 复用已有 `CellStats.ofNeoEco(be)` 的反射思路（`cn.dancingsnow.neoecoae` 包）；
- 存储：NeoEco 的存储子系统/驱动器；能读字节就读，读不到只报数量；
- 合成/计算：NeoEco 的合成/计算子系统如果是 AE2 的 `ICraftingCPU`，自动进 §4.3；
  如果是自己的 API，用反射取「并行/任务数」；取不到显示「—」，不写 0；
- 一个主机带领的多方块：按主机 BE 的 UUID/位置归并，**不要**把多方块每一块算一个成员；
- 频道：主机自己占多少频道就多少；池头只汇总，不改主机的频道。

### 6.4 附属边界总表

| 附属 | mod id（待核实） | 我们要用什么 | 怎么接 | 没装时 |
|---|---|---|---|---|
| 高级 AE（AdvancedAE） | `advanced_ae` | 量子计算机的合成 CPU 统计（若它是 `ICraftingCPU`，其实不用专门接）；量子桥卡**不是它** | 优先走 AE2 `ICraftingService` 公共 API；需要专属数据才加 `compat/advancedae` 反射 | 量子计算机不出现；普通合成 CPU 不受影响 |
| AE2 闪电科技 | `ae2lt` | 过载连接器的合成材料/纹理；不额外收闪电 | 配方条件 + 物品标签；不 import 类 | 过载连接器存在但无合成表 |
| Neo ECO AE Extension | `neoecoae` | 主机卡槽、子系统存储/合成/计算；驱动器已有反射 | `compat/neoeco` 反射/能力；S4 | 主机卡无槽可插 → 不启用 |
| AE2WTLib | `ae2wtlib` | `ae2wtlib:quantum_bridge_card` 物品 + 纠缠量子 | 物品标签/注册名检查；不 import 类 | 量子页不显示；连接器/池头仍可用 |
| GuideME / Jade | `guideme` / `jade` | 帮助页 / 提示 | 已有 | 帮助按钮/提示降级 |

**硬规则**：
- 核心代码里不出现 `import cn.dancingsnow...` / `import appeng...advancedae...` 之类的
  可选模组类；适配器类只在 `ModList.isLoaded` 后实例化；最坏用反射。
- 方块/物品/数据组件**总是注册**；配方/页面/槽位按条件启用。这样存档不会因为装/卸附属
  丢方块 ID。
- 附属的 API 变了，池的核心功能（普通连接器 + 存储）不受影响；适配器失败只让对应功能
  显示「不可用」，不崩游戏。

---

## 7 状态、界面、玩家词

### 7.1 池头界面（标准 176 宽）

```text
┌─ 池化控制器 ───────────────── ? ┐
│ [池]  [成员]  [量子]              │  ← 左侧模式，量子页只在有卡时出现
│ ┌─┐┌─┐┌─┐┌─┐┌─┐┌─┐┌─┐┌─┐┌─┐   │  ← 9 格一排，最上面
│ └─┘└─┘└─┘└─┘└─┘└─┘└─┘└─┘└─┘   │
│ 主网    已接入 · 10.0.0.12/16     │
│ 连接器  3 / 9                     │
│ 池成员  27                        │
│ 存储    12.4 MB / 48.0 MB         │
│ 并行    32                        │
│ 算力    8.0 MB                    │
│ 状态    运行中                    │
│ ── 成员 ───────────────────────  │
│ 驱动器 · 在线 · 频道 1            │
│ 合成 CPU · 在线 · 并行 8          │
│ 量子计算机 · 在线 · 算力 256M     │
│ [滚动条]                          │
│ [玩家背包]                        │
└───────────────────────────────────┘
```

- 9 格必须在内容区最上面；格与格 18px，整排 162px，左右各 7px 余量。
- 左侧模式切换用 AE2 的 `TabButton`/`IconButton`；`?` 用 AE2 的 GuideME 帮助按钮。
- 汇总只写玩家词；不写「权威」「频道提供者」「池位预算」「NBT」。
- 成员列表最多显示 128 行；超出显示「还有 n 台未显示」。每行 10px 高，滚动条用 AE2 的
  `Scrollbar`。
- 颜色：浅灰底、深色字；在线绿、缺频道/缺上行琥珀、池满/冲突红；不新增背景大图。

### 7.2 连接器界面（小界面）

```text
┌─ 虚拟池连接器 ─────────────── ? ┐
│ 主网    已连接 · 1 频道           │
│ 池      已并入 · 共享 10.0.0.12   │
│ 子网    7 / 16 池位               │
│ 成员    7                         │
│ 量子    未配对 / 已连接 / 对方未加载│
│ ┌─┐┌─┐                            │  ← 量子卡 + 纠缠量子（有附属才显示）
│ └─┘└─┘                            │
│ [玩家背包]                        │
└───────────────────────────────────┘
```

- 没有量子附属时，右键只出动作栏状态，不打开空界面。
- 界面上写「池位」不写「频道」；「线缆容量」放在子网 tooltip 里，避免两个数字打架。

### 7.3 玩家词表（界面/GuideME 必须用左边）

| 玩家词 | 不要写 |
|---|---|
| 池化控制器 | 池化控制机、Pool Controller |
| 虚拟池连接器 / 过载虚拟池连接器 | 连接器方块、provider |
| 池 / 池成员 | 池化集群、pool group |
| 共享地址 / 池地址 | NAT、别名 IP、租约 |
| 池位 / 已接 7 / 16 | 频道预算、channel budget |
| 子网 | 子网络（可以，但统一用「子网」） |
| 主网 | 根网络、父网（工厂里才用父网） |
| 已接入 / 在野 / 未加载 / 池满 | 在线但缺上行（这是五档的正式词，可用） |
| 合成存储 / 并行 / 算力 | CPU 占用、协处理器（GuideME 可解释一次） |

五档状态直接用现有 `ifn.state.*` 的五个词：设备离线 / 设备在线，但是缺少频道 /
设备在线，但是缺少上行 / 设备在线，但是上行被占用 / 设备在线。池头/连接器自己的
「在野」「池满」「未加载」是补充词，不替代五档。

### 7.4 Jade / 眼镜

**池化控制器**

| 行 | 值 |
|---|---|
| 主网 | 已接入 / 没有根服务器 / 缺少频道 |
| 地址 | `10.0.0.12/16` 或「未分配」 |
| 连接器 | 3 / 9 |
| 池成员 | 27 |
| 存储 | 12.4 MB / 48.0 MB |
| 并行 / 算力 | 32 / 8.0 MB |
| 状态 | 运行中 / 待机 / 部分不可用 / 故障 |

**虚拟池连接器**

| 行 | 值 |
|---|---|
| 主网 | 已连接 / 未连接 |
| 池 | 已并入（池头位置）/ 在野 |
| 共享地址 | 池地址 / 未分配 |
| 子网 | 7 / 16 池位 |
| 成员 | 7 |
| 量子 | 未配对 / 已连接 / 对方未加载 |

**池成员（驱动器 / 合成 CPU / 量子计算机 / Neo Eco 主机）**

| 行 | 值 |
|---|---|
| 所属池 | 池头位置 / 池名 |
| 共享地址 | 池地址 |
| 状态 | 五档 + 「池满」 |
| 频道 | 1（或主机自身频道） |
| 贡献 | 存储 / 并行 / 算力（按种类） |

- Jade 走现有 `IfnJadePlugin` 的 `Block` 通用 provider；池的字段加在 `ServerData` 里，
  客户端只读；不新增 Jade 插件类。
- 眼镜走现有 `NetworkGogglesOverlay` / `NetInfoBuilder`；池头/连接器加池字段，
  其他方块不受影响。
- 不显示内部拒因枚举名；`ChannelGate.Deny` 的玩家文案继续用现有 `ifn.jade.deny.*`。

### 7.5 GuideME

新增：

```text
assets/ifn/ae2guide/pool/index.md        池：一句话 + 三个方块 + 快速上手
assets/ifn/ae2guide/pool/controller.md   池化控制器：九格、主网、状态
assets/ifn/ae2guide/pool/connector.md    虚拟池连接器：在野、1 频道、子网、16 池位
assets/ifn/ae2guide/pool/quantum.md      量子桥卡：配对、跨维度、整张网并进主网
assets/ifn/ae2guide/pool/overload.md     过载连接器：128 池位、致密线、闪电科技
assets/ifn/ae2guide/pool/neoeco.md       Neo Eco 主机卡：卡带池 ID、不建子网、一主机一机器
```

- 页面里的「需要某附属」要写清楚；没装时页面仍可打开，只是内容标「需要……」。
- 不写内部开发词；「子网」「池位」要在第一页解释一次。
- `?` 按钮直接开对应页；连接器和池头各一页；索引页链到全部。

## 8 实现计划

### 8.1 分阶段

原则：**先 spike 后正式方块；先能跑通一条最小链路，再补界面和附属；完整模块再交测。**

| 阶段 | 做什么 | 通过标准 | 不通过就退到 |
|---|---|---|---|
| **P0 S1** 双子网节点 | 一个 `PoolConnectorBlockEntity extends ControllerBlockEntity` + 第二个 `mainNetNode`；主网口/子网口分面；子网控制器被 `ControllerValidator` 认；子网有频道；电力桥从主网取电 | 同一方块实体的两个节点分别在两张网；子网设备拿到频道；主网节点占 1 频道；拆方块两边都干净销毁 | 两个方块（连接器 + 子网核心）；或子网改 ad-hoc（8 频道） |
| **P0 S2** 每子网频道模式 | 子网网格创建时 `setForcedChannelMode(X2/X4)`；重载后 `cm` 恢复；主网仍是服务器配置 | 只影响子网；重载保持；主网 `getChannelMode()` 不变；失败能降级 | 只做池位预算（A 方案），16/128 不硬 |
| **P0 S3** 量子链接 | 连接器主网节点 ↔ 池头主网节点 `GridHelper.createConnection`；跨维度；区块卸载拆/重建；存档恢复 | 跨维度两网合并；卸载不崩；重载恢复；取卡拆连接 | 要求两边各放真的 AE2 量子桥；或只支持同维度 |
| **P0 S4** Neo Eco 主机 | 找到主机的卡槽/交互；插入 `pool_host_card`；读子系统能力 | 主机成为池成员；不额外占频道；取出恢复 | 不做主机卡，只做连接器；GuideME 写明 |
| **P0 S5** 合成统计 | `CraftingCPUCluster` 的 `getBlockEntities()` / `getStorageBytes()` 可读；高级 AE 量子计算机的 CPU 能识别 | 算力/并行数字与 AE 终端一致 | 只报 `ICraftingCPU.getAvailableStorage()` + 协处理器，标「可用」 |
| **P1** 方块与卡 | `PoolControllerBlock(Entity)`、`PoolConnectorBlock(Entity)`、9 格库存、`PoolLink` 组件、AE2 内存卡 shift 右键、插卡/退卡、状态机骨架 | 单机可放、可记录、可插九格、可退卡；不崩 | — |
| **P2** 主网/IP/五档 | 池头 1 频道/1 租约；`ChannelGate` 池设备分支；DHCP 跳过池设备；连接器在野；五档成员状态；Jade 基础行 | 池头有地址；在野连接器 1 频道无地址；插卡后连接器显示共享地址；DHCP 不给连接器发租约 | — |
| **P3** 存储池 | `PoolStorage`、`PoolRegistry`、`CellStats` 汇总、`IStorageProvider` 挂载、刷新与卸载 | 主网存储终端看到池存储；拆/卸载后消失；不丢内容 | — |
| **P4** 界面 | `PoolControllerMenu/Screen`、`PoolConnectorMenu/Screen`、左侧模式、9 格顶排、成员列表、`PoolStatusPayload`、GuideME、眼镜/Jade 池行 | 界面只出现玩家词；9 格在最上面；成员/存储/并行/算力都对；`?` 打开 GuideME | — |
| **P5** 生命周期 | `PoolBindingsSavedData`、重复/复制卡、池头/连接器拆除、区块卸载、重启、根服务器缺失、地址变化、量子断线 | §5.4 的表逐条过；没有「静默解除」 | — |
| **P6** 附属 | 过载连接器 128、量子桥卡、Neo Eco 主机卡、可选依赖适配器、条件配方/页面 | 没装附属核心可用；装了就多对应功能；卸载不丢方块 ID | 对应功能显示「不可用」 |
| **P7** 交测 | 单测 + 游戏测试 + 回归 + 性能；完整模块（方块/实体/菜单/屏幕/存储/生命周期/GuideME）一起交 | §8.6 验收全过；`node tools/regress.mjs --all` 全绿 | — |

### 8.2 文件 / 类清单

```text
src/main/java/com/covalent/ifn/
  pool/
    PoolConstants.java          SLOT_COUNT=9, NORMAL_BUDGET=16, OVERLOAD_BUDGET=128,
                                SCAN_INTERVAL=20, MAX_SYNC_MEMBERS=128
    PoolKind.java               NORMAL / OVERLOAD
    PoolControllerState.java    NO_GRID / NO_ROOT / NO_CHANNEL / CONFLICT / IDLE / RUNNING / DEGRADED
    PoolConnectorState.java     WILD / NO_MAIN_CABLE / NO_SUBNET / NO_POWER / SUBNET_CONFLICT /
                                BOUND_OFFLINE / QUANTUM_PENDING / ONLINE
    PoolDeviceState.java        OFFLINE / MISSING_CHANNEL / MISSING_UPLINK / UPLINK_OCCUPIED / ONLINE
    PoolLink.java               record + Codec + StreamCodec
    PoolBinding.java            record + Codec
    PoolHostLink.java           record + Codec + StreamCodec
    PoolMemberKey.java          record(dimension, pos, kind)
    PoolMember.java             record(key, name, kind, channels, needsChannel, state, ...)
    PoolCraftingStats.java      record(cpuCount, storageBytes, availableBytes, coProcessors, quantumTasks)
    PoolStorage.java            implements MEStorage
    PoolRegistry.java           server-side 加载表：connector/controller/host 的 UUID -> BE
    PoolBindingsSavedData.java  SavedData：pools / connectors / hosts
    PoolBindingService.java     adopt / release / reconcile
    PoolMemberScanner.java      子网节点 -> PoolMember 列表（20 tick 缓存）
    PoolQuantumLink.java        record + 状态
    PoolQuantumRegistry.java    量子链接注册表（按链接/量子 ID）
    IPoolController.java        池头接口：poolId, hasRoot, poolAddress, bindings, resources
    IPoolConnector.java         连接器接口：connectorId, kind, budget, subnetGrid, subnetInventory,
                                craftingStats, members
    IPoolActor.java             池设备标记：holdsPoolAddress()，给 DHCP/ChannelGate 用
  block/
    PoolControllerBlock.java
    PoolControllerBlockEntity.java
    PoolConnectorBlock.java
    PoolConnectorBlockEntity.java
  menu/
    PoolControllerMenu.java
    PoolConnectorMenu.java
  client/
    PoolControllerScreen.java
    PoolConnectorScreen.java
  net/
    PoolStatusPayload.java
    PoolActionPayload.java
  registry/
    IfnDataComponents.java      （新）
    IfnAttachments.java         （加 POOL_BINDING）
    IfnBlocks.java              （改 POOL_CONTROLLER，加两个连接器）
    IfnItems.java               （加方块物品、POOL_HOST_CARD）
    IfnBlockEntities.java       （加两个类型）
    IfnMenus.java               （加两个菜单）
  compat/neoeco/
    NeoEcoPoolAdapter.java      反射：主机卡槽、子系统存储/合成/计算
  compat/advancedae/
    AdvancedAEPoolAdapter.java  只在需要专属量子计算机数据时加；优先走 ICraftingService
  compat/ae2lt/
    OverloadCompat.java         配方条件/物品标签；不 import 类
```

### 8.3 注册清单（具体 ID）

| 类型 | ID | 说明 |
|---|---|---|
| 方块 | `ifn:pool_controller` | 现有 ID，升级为带方块实体 |
| 方块 | `ifn:pool_connector` | 普通连接器 |
| 方块 | `ifn:pool_connector_overload` | 过载连接器 |
| 方块（保留） | `ifn:pool_storage` / `ifn:pool_parallel` | 旧占位，不参与 v1 |
| 物品 | `ifn:pool_host_card` | Neo Eco 主机卡 |
| 方块实体 | `ifn:pool_controller` | `PoolControllerBlockEntity` |
| 方块实体 | `ifn:pool_connector` | `PoolConnectorBlockEntity`（两个方块共用） |
| 菜单 | `ifn:pool_controller` / `ifn:pool_connector` | `IfnMenus` |
| 数据组件 | `ifn:pool_link` / `ifn:pool_host_link` | `IfnDataComponents` |
| 附加数据 | `ifn:pool_binding` | `IfnAttachments` |
| 网络包 | `ifn:pool_status` / `ifn:pool_action` | `IfnMod.onRegisterPayloads` |
| 屏幕 | `PoolControllerScreen` / `PoolConnectorScreen` | `IfnScreens` 注册 |
| GuideME | `ae2guide/pool/*.md` | 见 §7.5 |
| 样式 | `screens/pool_controller.json` / `screens/pool_connector.json` | AE2 `ScreenStyle` |

### 8.4 NBT、SavedData、包

**池头 NBT**

```text
pool_id        UUID
controller_id  UUID
owner          UUID
created        long
inv            AEBaseInvBlockEntity 的 9 格
quantum        AEBaseInvBlockEntity 的 2 格（可选）
```

**连接器 NBT**

```text
connector_id    UUID
pool_id         UUID（可空，缓存）
controller_id   UUID（可空，缓存）
controller_dim  ResourceKey<Level>
controller_pos  BlockPos
controller_slot int
bound_at        long
quantum         AEBaseInvBlockEntity 的 2 格（可选）
main_net        mainNetNode 的 NBT（独立 tag）
proxy           继承的 ControllerBlockEntity 子网节点 NBT
```

**SavedData**

- 文件：主世界 `data/ifn_pools.dat`；`SavedData.Factory<PoolBindingsSavedData>`。
- 结构：`pools` / `connectors` / `hosts` 三个 ListTag；每条含 §5.3 的字段。
- 只存「绑定关系」，不存成员列表/存储内容/统计数字；那些从加载中的方块实体实时算。

**包**

- `PoolStatusPayload`：S→C；打开界面、绑定变化、成员变化、20 tick 哈希变化时发；
  最多 9 个连接器 + 128 个成员；超过只报 `hiddenMembers`。
- `PoolActionPayload`：C→S；`EJECT`（取卡）、`REFRESH`（手动刷新）、`UNBIND_HOST`
  （解除主机卡）；每个动作都校验玩家权限/距离。
- 槽位内容走原版 `AbstractContainerMenu` 同步；不要自己再发一份 9 格 NBT。

**ContainerData**

见 §2.1.3 的 16 个 int；`long` 拆高低 32 位。`ContainerData` 不放大字符串/列表。

### 8.5 tick 与事件顺序

- 池头 `serverTick`：每 20 tick 一次 `refreshPool()`：
  1. 查根服务器/频道/地址；
  2. 解析 9 格卡 -> 连接器；
  3. 汇总存储哈希 / 成员数 / 错误码；
  4. 哈希变才 `IStorageProvider.requestUpdate` + 发包。
- 连接器 `serverTick`：
  1. 每 tick 确保 `mainNetNode` 已创建/暴露面正确（只在状态变化时重设）；
  2. 每 5 tick 从主网取电注入子网；
  3. 每 20 tick 重算子网成员/池位/状态；
  4. 量子链接状态每 20 tick 检查一次（不要每 tick `createConnection`）。
- `onLoad`：生成 UUID；注册 `PoolRegistry`；从 NBT 读绑定缓存。
- `onReady`：创建 `mainNetNode`；设置暴露面；池头首次刷新。
- `setRemoved` / `onChunkUnloaded`：销毁 `mainNetNode`；从 `PoolRegistry` 注销；
  量子链接断开（只断自己这一侧）。
- `onChangeInventory`：池头 9 格 -> `PoolBindingService.adopt/release`；
  连接器量子格 -> 量子链接重建。
- `LevelEvent.Unload`：量子链接清理（如果 `ServerLevel` 卸载）。
- 不新增每 tick 全网格扫描；不新增全局 `ServerTickEvent` 遍历所有池。

### 8.6 测试与验收

**单元测试（不启动游戏）**

1. `PoolLink` / `PoolHostLink` / `PoolBinding` 的 Codec 往返；版本不认时拒绝。
2. `PoolBindingsSavedData`：adopt / release / duplicate / 跨池 / 未加载 / 重建。
3. `PoolStorage`：insert/extract 的 SIMULATE 不改动；槽位顺序；部分成功。
4. `PoolCraftingStats`：多个 CPU 的存储/并行相加；总量拿不到时退回可用。
5. 池位准入：16/17、128/129；稳定排序；腾位自动补。
6. `PoolMemberScanner`：多方块算 1；线缆多部件算 1；空子网 0。

**游戏测试（开发世界）**

1. 池头接在**没有根服务器**的网络 -> `NO_ROOT`，不挂存储；接上根服务器 -> 恢复。
2. 池头接在根网络 -> 拿到 1 个地址/1 个频道；0 张卡时 `IDLE`。
3. 在野连接器：主网 1 频道；DHCP **不**给它发地址；子网能跑；池头看不到它。
4. shift 右键连接器拿卡 -> tooltip 有连接器；插进池头九格 -> 连接器显示「已并入」、
   共享地址 = 池头地址；主网存储终端看到子网里的驱动器内容。
5. 9 张卡插满；第 10 个连接器没地方插；同一张卡插两次被拒；同一连接器两个池被拒。
6. 拔出卡 -> 连接器回在野；池存储少一段；驱动器内容不丢。
7. 子网接驱动器 / 合成 CPU / 量子计算机 -> 池面板的存储 / 并行 / 算力跟着动。
8. 子网接 16 台设备 -> 全进池；第 17 台 -> 「池满」；腾一台 -> 自动补进。
9. 过载连接器 128 / 129 同上；致密线 + X4 时 AE 真给 128 频道（如果 S2 通过）。
10. 拆池头 -> 9 张卡掉出；连接器下一轮回在野；拆连接器 -> 池头标「连接器已丢失」。
11. 区块卸载池头/连接器 -> 池视图标「未加载」；加载回来恢复；不丢绑定。
12. 世界重启 -> 卡、绑定、池视图恢复；不用重新插卡。
13. 量子卡 + 一对量子，跨维度 -> 连接器并进主网；卸载/加载 -> 断/恢复；取卡 -> 断开。
14. Neo Eco 主机卡（装 NeoEco 时）-> 主机成为池成员；不额外占频道；共享地址；
    取出卡 -> 退出池。
15. 工厂线缆隔离：池方块不被 `FactoryBus` 收进去；工厂线缆对池方块 `NONE`；
    池连接器/池头不在工厂成员表。
16. 界面/Jade/眼镜：只出现玩家词；`?` 打开 GuideME；9 格在最上面；没有内部枚举名。

**验收（交给李运昇）**

1. 按 §7.1 的图摆出池头 + 连接器 + 九格卡，主网终端能看到池存储。
2. 在野连接器占 1 频道、没有地址；插卡后共享地址出现。
3. 拆/装/重启/区块卸载/根服务器缺失，逐条符合 §5.4。
4. 16/17、128/129 的池位行为与界面一致；不静默丢设备。
5. 附属装上/卸下，核心功能不崩、方块 ID 不丢。

### 8.7 风险表

| # | 风险 | 概率/影响 | 缓解 | 失败退路 |
|---|---|---|---|---|
| R1 | 同一方块实体两个节点、两张网不成立（AE2 内部合并/寻路） | 中/高 | S1 先验；节点分面、无连接 | 两个方块；或 ad-hoc 子网 |
| R2 | `ControllerValidator` 不认非 `ControllerBlock` 方块实体的控制器节点 | 中/高 | S1 验单控制器子网 | 子网核心做成独立方块；或 ad-hoc |
| R3 | 每子网频道模式用内部 `PathingService`，升级断 | 中/中 | S2 验；接口失败降级 | 只做池位预算（A） |
| R4 | 从主网取电注入子网不成立 | 中/中 | S1 验；读 `IEnergyService` / `injectExternalPower` | 子网自己接能源接受器 |
| R5 | `CraftingCPUCluster` 内部方法/类型变化 | 中/中 | S5 验；只用 public 方法；失败退回公开 API | 只报「可用合成存储」 |
| R6 | 跨维度 `GridConnection` 卸载/存档丢连接 | 高/高 | S3 验；仿 `QuantumCluster` 的拆/建 | 要求真 AE2 量子桥；或只同维度 |
| R7 | Neo Eco 主机没有可插卡槽 / API 不稳 | 高/中 | S4 验；反射 + 失败降级 | 不做主机卡；只做连接器 |
| R8 | 池存储聚合性能 / 区块卸载引用泄漏 | 中/中 | 按键解析、不持 BE；20 tick 刷新；哈希 | 只挂可用连接器；不做全量 |
| R9 | 未加载时重复绑定/复制卡竞态 | 中/中 | `PoolBindingsSavedData` 唯一性；加载校正 | fail-closed，标红不并 |
| R10 | 16/128 与 AE 原生容量对不上，玩家觉得被骗 | 高/中 | UI 分「池位」「线缆容量」；GuideME 写清 | 拍板 A/B/C（Q1） |
| R11 | 工厂线缆隔离漏掉池方块 | 低/中 | 加 forbidden 邻居 + FactoryBus 排除 + 测试 | 回归测试兜底 |
| R12 | 成员列表包太大 | 低/低 | 上限 128 + 只变化时发 + 分页预留 | 只发前 64 + 计数 |

### 8.8 与现有代码的衔接清单

| 现有 | 要加/改 | 为什么 |
|---|---|---|
| `IfnBlocks.POOL_CONTROLLER` | 从 `machine(...)` 换成 `PoolControllerBlock` | 要方块实体/九格/主网节点 |
| `IfnBlocks` | 加 `POOL_CONNECTOR` / `POOL_CONNECTOR_OVERLOAD` | 新方块 |
| `IfnBlocks` | 保留 `POOL_STORAGE` / `POOL_PARALLEL` | 旧存档 ID；v1 不用 |
| `IfnBlockEntities` | 加池头/连接器两个类型 | 方块实体 |
| `IfnItems` | 加两个方块物品 + `POOL_HOST_CARD` | 物品 |
| `IfnAttachments` | 加 `POOL_BINDING`（或连接器 NBT） | 绑定缓存 |
| `IfnDataComponents`（新） | `POOL_LINK` / `POOL_HOST_LINK` | 卡 |
| `ChannelGate.reason` | 加 `IPoolActor` 分支 | 连接器 1 频道无独立 IP 的例外 |
| `ChannelGate.addressOwners` / `prune` | 跳过池别名 | 不把别名算成冲突/租约 |
| `DhcpBlockEntity.assignRound` | 跳过 `IPoolActor` 非持有者 | 不给在野连接器发地址 |
| `FactoryCableBlockEntity.isForbiddenNeighbor` | 加池头/连接器 | 工厂线缆隔离 |
| `FactoryBus.of` | 排除池头/连接器 | 工厂总线不收池设备 |
| `NetInfoBuilder` / `IfnJadePlugin` | 加池字段 | 眼镜/Jade |
| `IfnMenus` / `IfnScreens` / `IfnMod` | 菜单/屏幕/包 | 界面与同步 |
| `NetworkGogglesOverlay` | 池行 | 眼镜 |
| `docs/design-v0.1.md` §1.6 | **以后**补一句「池设备是共享地址的例外」 | 本文只写这份文档，不动它 |

**不改**：
- 不改 AE2 `PathingCalculation` / `IPathingService` 的算法；
- 不改 `ControllerBlockEntity` / `CraftingCPUCluster` / `QuantumCluster` 的源码；
- 不改工厂 1024 总线/路由器 1 频道 1 IP 的语义；
- 不改 LoomOS；
- 不新增自绘大面板/新终端。

### 8.9 性能预算

- 池头刷新 20 tick 一次；9 个连接器 × 子网成员最多 128（过载）——一次刷新最多
  9 × 128 个节点元数据，不做存储内容遍历（存储内容由 AE2 的 `IStorageService` 缓存）。
- 连接器子网扫描 20 tick；只在成员键集合变化时重建列表；不每 tick 遍历 `grid.getNodes()`。
- 池存储 `getAvailableStacks` 只在终端打开/请求时调用；不缓存内容副本（避免两份真相）。
- 包只在打开界面/变化时发；最多 128 成员；不每 tick 发。
- 池头 1 频道 + 连接器 9 频道 = 主网 10 频道；不要为了池去加主网线缆容量。

### 8.10 「完整模块再交测」

一个池模块交测时必须同时有：方块 + 方块实体 + 物品/数据组件 + 菜单 + 屏幕 + 存储挂载 +
生命周期（拆/卸载/重启）+ Jade/眼镜 + GuideME。**不接受**「方块能放但九格不能插」、
「能插卡但主网看不到存储」、「存储能看但拆了区块崩」这种半模块交测。**[定]**

---

## 9 必须由李运昇拍板的问题

下面五个问题会改变实现路径；括号里是我的建议。

### Q1 16 / 128 是「池位」还是「AE 硬频道」？

- **A（推荐）**：16/128 是池的准入池位；AE 原生频道照旧（普通 8 / 致密 32 / 受服务器
  频道模式影响）。不碰 AE2 内部；界面写「池位」，GuideME 解释「线缆容量另算」。
- **B**：在 A 之上，把每张子网的频道模式强制为 X2（普通 16）/ X4（过载 128），
  用 `PathingService#setForcedChannelMode`。16/128 在「普通线 + X2」「致密线 + X4」时
  接近硬上限；但这是 AE2 内部类，升级可能断。
- **C**：做 2 个（普通）/ 4 个（过载）独立子网口，每个口一条子网；16=2×8、128=4×32。
  真硬上限，但方块要多个节点/口，布线复杂。
- **要你答**：16/128 在玩家那里应该是「池能接多少台设备」（A），还是「AE 真给这么多频道」
  （B/C）？如果选 B，能接受依赖 AE2 内部类吗？

### Q2 共享 IP 的实现层与「在野连接器」的频道例外

- 我的方案：租约表只有池头一行；连接器/成员是别名，不领租约；DHCP 跳过它们；
  `ChannelGate` 对连接器**放行**（它占 1 个主网频道，但在野时没有自己的 IP）。
  这是对 `design-v0.1` §1.2「IP 是准入证」的显式例外。
- 另一种：给每个连接器也发一个租约（那就不是「共享 IP」，租约表会多 9 行）。
- **池头的 IP 什么时候发**：
  - **A（推荐）**：池头一接上根网络就由 DHCP 发；「插卡后才分配」指的是连接器拿到别名。
  - **B（字面）**：池头也要等第一张有效卡插入，才让 DHCP 发地址；之前它没频道、不运作。
- **要你答**：接受「连接器无独立租约、1 频道放行」这个例外吗？池头 IP 选 A 还是 B？

### Q3 连接器子网与主网的关系；量子链接要不要把整张本地网并进主网？

- 子网架构：
  - **A（推荐）**：连接器是单方块子网控制器，子网是真 AE 网；设备按原本逻辑吃频道。
  - **B**：子网不做控制器，做 ad-hoc（默认 8 频道；16 要服务器全局 X2）。实现简单，
    但 16/128 更虚。
- 量子链接：
  - AE2 量子桥的语义是**两张网并成一张**；连接器本地那根主网线缆上的设备也会并进主网。
  - **A（推荐）**：接受这个语义，GuideME 警告「只想并连接器就用一根短电缆」。
  - **B**：只并连接器自己，不并本地网——这不是 AE2 原生语义，要自己造节点连接，
    风险更高，不推荐。
- **要你答**：子网选 A 还是 B？量子链接接受「整张本地网并进主网」吗？

### Q4 并行 / 算力要不要被 AE 自动合成直接使用？

- **A（推荐 MVP）**：池只把**存储**挂进主网；并行/算力在池面板、眼镜、LoomOS 里用；
  AE 自动合成看不到它们。
- **B**：做「池 CPU 桥」——一个额外的 `CraftingBlockEntity` 方块，把池的合成存储/并行
  报成自己的；AE 自动合成能选到它。限制：单块最多 16 并行、合成用的是主网的样板/机器、
  多一个方块。
- **C**：池自己做合成执行器 + 自定义终端；工作量大，v1 不做。
- **要你答**：v1 只要 A，还是必须让 AE 自动合成直接吃池的并行/算力（B）？

### Q5 附属边界：量子卡到底是谁的？Neo Eco 卡往哪插？

- 量子桥卡：仓库里能查到的物品是 **AE2WTLib** 的 `ae2wtlib:quantum_bridge_card`，
  不是高级 AE；高级 AE 加的是量子计算机。按 AE2WTLib 做，还是你指的是另一件物品？
- Neo Eco 主机卡方向：
  - **A（推荐）**：卡先右键池头带池 ID，再插进主机；主机加入池。
  - **B**：先 shift 右键主机记录，再把卡插进池头九格（和连接器卡同方向）。
  - 需求原话更像 A（「插入主机后，主机被认为是连接器」），但这样池头九格不记录主机，
    需要另一套成员表。
- 三个附属都「总是注册方块/物品，配方/槽位按条件启用」；没装时核心可用。接受吗？
- **要你答**：量子卡按 AE2WTLib 吗？Neo Eco 卡选 A 还是 B？

### 9.1 不急但最好一起定的

| 问题 | 我的建议 |
|---|---|
| 池头中文名：`ME 池化控制器` vs `池化控制器` | 用「ME 池化控制器」，和现有 `ME 集成工厂…` 的命名风格一致 |
| 旧 `pool_storage` / `pool_parallel` | 保留 ID，标「旧版占位」，不合成、不写 GuideME |
| 池头放置者离线/自动化放置，owner 为空 | 第一个打开界面的玩家认领；认领后不可改（v1） |
| 池头量子槽只允许 1 对量子 | 是；一个池头只带 1 个量子连接器，其余连接器走线缆 |
| 池位排序 | 距离 → 坐标；稳定，不按接入先后 |
| 过载连接器要不要闪电消耗 | 不要；「其他属性不变」，只改池位 |
| 连接器子网口数量 | 正面主网，其余五面子网；不做多口（C 方案另议） |
| 池头是否要独立存储终端 | 不要；主网终端看挂载，池头界面只看池 |

---

## 附录 A：AE2 源码依据（为什么 C1–C4 不是拍脑袋）

| 事实 | 出处 |
|---|---|
| 普通节点 8、致密 32，再乘频道模式 | `.ae2src/appeng/me/GridNode.java` `getMaxChannels()`（约 507–517 行） |
| 无控制器子网按 `ChannelMode` 封顶；超了整张网 0 频道 | `.ae2src/appeng/me/service/PathingService.java` `calculateAdHocChannels()`（约 174–201 行） |
| DEFAULT 8 / X2 16 / X3 24 / X4 32；致密 ×factor | `.ae2src/appeng/api/networking/pathing/ChannelMode.java` |
| 频道模式可按网格强制/持久化（内部 API） | `PathingService#setForcedChannelMode` / `saveNodeData`（`"cm"`） |
| 控制器是 `CANNOT_CARRY` 的寻路源；单控制器子网合法 | `.ae2src/appeng/blockentity/networking/ControllerBlockEntity.java`；`.ae2src/appeng/me/pathfinding/ControllerValidator.java` |
| 合成 CPU 只从 `CraftingBlockEntity` 集群来，没有外部注册口 | `.ae2src/appeng/me/service/CraftingService.java` `updateCPUClusters()`；`CraftingCPUCluster` 是 `final` |
| 量子桥用 `GridHelper.createConnection(a,b)` 合并两张网 | `.ae2src/appeng/me/cluster/implementations/QuantumCluster.java` `updateStatus()`（约 98 行） |
| 内存卡 shift 右键走 `AEBaseEntityBlock.useItemOn` + `exportSettings` | `.ae2src/appeng/block/AEBaseEntityBlock.java`；`.ae2src/appeng/blockentity/AEBaseBlockEntity.java` |
| 网格存储聚合有 `IStorageService.getInventory()`；挂载用 `IStorageProvider` | `.ae2src/appeng/api/networking/storage/IStorageService.java`；`.ae2src/appeng/api/storage/IStorageProvider.java` |

## 附录 B：现有项目依据

| 事实 | 出处 |
|---|---|
| 工厂总线 1024 频道，控制器不占频道 | `src/main/java/com/covalent/ifn/factory/FactoryBus.java` |
| 工厂线缆隔离的禁止邻居清单 | `src/main/java/com/covalent/ifn/block/FactoryCableBlockEntity.java` `isForbiddenNeighbor` |
| IP 准入、五档、租约 | `factory/ChannelGate.java`；`net/LeaseTable.java`；`net/DeviceAddress.java` |
| 根服务器租约表 | `block/RootControllerUnitBlockEntity.java` |
| DHCP 当前会给网格里每个无地址设备发地址 | `block/DhcpBlockEntity.java` `assignRound()` |
| 驱动器容量 / NeoEco 反射 | `storage/CellStats.java` |
| AE 风格 9 格/自定义仪表盘的现有做法 | `menu/MemorySlotMenu.java`；`client/MemorySlotScreen.java` |
| 工厂路由器 1 频道/1 IP + `IStorageProvider` | `block/FactoryRouterBlockEntity.java` |

## 附录 C：这份文档没有决定的事

- 真正的跨维度数据同步（量子链接只并网，不同步存储内容；存储靠区块加载访问）。
- 池的调度算法（并行怎么分配给 LoomOS job / AE 合成）。
- 池 CPU 桥的具体方块与配方（Q4 选 B 才做）。
- AE2 安全终端/团队权限的集成。
- 池头的所有权转移/多人服务器权限模型。
- 过载连接器是否消耗闪电（当前按「不消耗」写）。
- 旧 `pool_storage` / `pool_parallel` 的未来用途。

## 附录 D：版本与变更

- v1（2026-11-30）：首版；按李运昇 2026-11-30 的原话整理；C1–C4 四个冲突与 Q1–Q5 五个
  待拍板项。
- 拍板后：在本文件追加「决定记录」，并同步到 `docs/design-v0.1.md` §1.6（共享地址例外）
  和 `docs/factory-bus-v1.md`（工厂隔离清单）——**这两处现在不改**，等实现时一起动。
