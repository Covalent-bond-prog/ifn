# LoomScript 交互内核、资源与算力

当前游戏中的独立作业、类、虚拟地址、网络库和路由命令，见[LS 实机语法表](../src/main/resources/assets/ifn/ae2guide/loom/language.md)、[LoomOS 命令](../src/main/resources/assets/ifn/ae2guide/loom/os.md)及[双厂通信](../src/main/resources/assets/ifn/ae2guide/loom/network.md)。以下保留该版本设计稿的范围和示例。

适用构建为 Minecraft 1.21.1、NeoForge 21.1.250、AE2 19.2.18 的 IFN 0.1.0。当前入口是成型集成工厂的 LoomShell。完整的 [LoomScript 语言语法与基本 IO 表](loom-v1.md)、[LoomOS 命令表](loomos-v1.md) 描述目标规格；下文列出本版实际入口。脚本样板发布协议见 [样板供应函数库](loom-pattern-provider-v1.md)。

## 当前可操作的命令

| 输入 | 作用 |
| --- | --- |
| `help`、`ls /os`、`cat /os/kernel` | 列出命令、目录与文件内容。 |
| `nano /data/refill.loom` | 所有者编辑 B 盘文本。Tab 补全命令、已知路径、关键字与内建名，Ctrl+S 保存，Ctrl+X 退出。关键字、内建函数、字符串、数字、注释使用不同颜色。 |
| `compute` | 显示供给次序、当前选中的算力档位及实测字节与并行数。 |
| `print math.max(3, 8)` | 在当前会话解析一次内建调用，扣足 CU 后输出 8。等待算力时可用 `cancel`。 |
| `devices`、`inspect <ip> <side>` | 列工厂总线成员，按 IP 与方块面查询实际能力。 |
| `resources [filter]` | 用原始 AEKey 类型、注册 ID、显示名及该类型的数量格式浏览主网库存，每次最多 32 行。 |
| `plan minecraft:glass 4` | 预览合成计划及缺料。终端显示实际使用的后端，可用 `cancel` 取消。 |
| `run <路径> publish`、`unpublish <路径>` | 编译并发布物品工序，或从 ME 移除指定脚本的供应入口。 |
| `orders`、`recover <UUID>`、`deliver <UUID>` | 查看当前订单与缓冲、取回工厂持有的物品，或从主手补交缺少的成品。 |
| `dmesg` | 显示当前会话最近 12 条日志。 |

| 内建调用 | 返回 |
| --- | --- |
| `math.min(a,b)`、`math.max(a,b)`、`math.abs(n)` | 有符号整数运算，越界给出错误。 |
| `item.classOf(id)`、`item.tags(id)` | 注册物品的 Java 实现类、已排序的物品标签。用标签可识别不同模组的同类原料。 |
| `resource.kind(id)` | 物品、PackagedAuto 包裹或流体；ID 同时注册为物品和流体时优先物品。设备其余资源通过 `inspect` 查询。 |
| `vm.alloc("buf",16)`、`vm.address("buf")`、`vm.free("buf")` | 以插入的内存卡容量为上限，分配与查询会话私有的 VM 字节地址，随后可释放。前 640 字节预留给内核。 |
| `time.tick()`、`time.day()`、`time.date()` | 当前世界累计游戏刻、世界日序号、宿主系统 UTC 日期（YYYY-MM-DD）。 |
| `log.tail(n)` | 当前终端会话最近 n 条日志，范围 0 至 32。 |

交互命令支持单次内建调用。样板脚本已有独立编译入口和持久化后台执行器。通用 LoomScript 程序、跨会话虚拟内存和持久日志属于后续实现。

## 文件系统

工厂驱动器槽 0 为 A 启动盘，槽 1 为 B 数据盘。系统 ROM 随 jar 分发，通过启动盘挂载；首次改动系统文件时在本盘写入覆盖内容。B 盘缺失时访问 `/data` 提示 `NO VOLUME B:`。

```text
/                            A:
├── os/
│   ├── kernel               内核清单
│   ├── rc.loom              启动脚本源码
│   ├── etc/
│   │   ├── compute.json
│   │   ├── dhcp.json
│   │   └── router.json
│   ├── lib/stock.loom
│   ├── lib/glass.loom       可发布的熔炉工序
│   └── help/start.txt
├── tmp/
├── jobs/
└── data/                    B: 的根目录
```

卷保留旧 IFNV 头，写入内容有 CRC32 校验、容量检查和同盘替换。机器归属独立存放在存档 `factory/machines/<uuid>/machine.json`。保存时复查会话、目标盘身份与文件原文，换盘或其他终端先写会报错。启动与服务配置文件已经随包提供，完整开机服务和开机脚本执行仍属于 LoomOS 规格。

## 指令费用与选源

`/os/etc/compute.json` 的出厂值如下。所有者可在终端调整优先级并保存。

```json
{"network":"main","priority":["pool","neoeco","quantum","ae2"],"fallback":true}
```

按次序取第一个有可用硬件的来源，同档多台可合计。关闭 fallback 时只尝试列表第一项。每个集群每 tick 的 IFN 配额为 `min(65536, ceil(可用字节/1024) × min(64, 1+并行数))` CU；零可用字节提供零 CU。数值是 IFN 的游戏平衡参数。两台工厂在同一刻向同一集群借算力，共享这份配额。AE2 与附属仍负责自己的存储和合成占用，IFN 只读硬件指标，并未向附属申请排他租约。

已实现的内建调用费用为 4 CU 调用开销、每个实参 1 CU，再加下表的执行费用。配额不足的调用保留余量继续等待，执行完成只产生一次结果。

| 操作 | 执行费用 |
| --- | ---: |
| 数值、世界日/刻、资源类型、地址查询 | 2 CU |
| 分配、释放、物品实现类、UTC 日期 | 8 CU |
| 标签列表、日志尾部 | 16 CU |

下表为完整字节码 VM 的拟定定价，供后续实现。进入字节码 VM 后，调用开销与参数装载各计一次，沿用同一套内建执行费。

| 机器步骤 | 拟定费用 |
| --- | ---: |
| 装入字面量、局部读写、跳转、返回 | 1 CU / 条 |
| 整数四则、比较、条件分支 | 2 CU / 条 |
| 进入函数、建立栈帧 | 4 CU / 次 |
| 查询端口、尝试投料或回收 | 8 CU / 次，加 1 CU / 每个触及的槽或罐 |
| 挂起等待、收到唤醒 | 挂起期间 0 CU，唤醒 1 CU 后重新计算条件 |

例如脚本中执行 `math.max(3,8)`，两次常量装载 2 CU、进入内建 4 CU、执行 2 CU，合计 8 CU。事务涉及的物品数量、IO 带宽与 FE 仍归各自资源账管理。

## 资源适配

| 类型 | 当前观察入口 | 计量与边界 |
| --- | --- | --- |
| 原生物品、包裹堆栈 | 方块面的 NeoForge ItemHandler、ME 库存 | 以件和槽显示。PackagedAuto 包裹保留完整堆栈，查询不会拆包。 |
| 流体 | FluidHandler 或对应 AEKey | 方块储罐显示 mB，ME 使用键自身的格式。 |
| 能量 | EnergyStorage、已注册到 ME 的附属资源键 | 方块面显示 FE，其他能源保留本模组单位。 |
| Mekanism 化学品 | 可选化学罐能力、Applied Mekanistics 的 ME 键 | 保留化学品 ID 与原始数量。 |
| Botania 魔力 | 可选 ManaReceiver 查询 | 读取原生 mana。该整合环境未安装 Botania，此分支未实机验证。 |

物品工序已支持外部物品能力上的投料、回收与设备间转移，保留物品组件。流体、能量、化学品和魔力的写入，以及包裹拆装仍需各自的事务实现。

## 池与规划器核对

沿工厂上行节点查主网。池内成员必须已连接、已准入并具有活动锚点，同一多方块集群按硬件身份去重。AdvancedAE 取量子集群可用存储与协处理并行，Neo ECO 取逻辑网络代表与池化并行；原版合成 CPU 忙时供给为零。

本地隔离服务端测试使用 Neo ECO 21.2.9、AdvancedAE 1.6.12。成型量子核心经池提供 268,435,456 字节与 8 并行，解绑后来源消失。一个带两颗计算盘的 Neo ECO 系统提供 2,147,483,648 字节与 1152 并行，经量子连接器进入池后只计一次。多主机负载与专用池主机卡尚待验证和实现。

`plan` 保留玩家和工厂路由器的行动源。Neo ECO 的 fast planner 开启且该操作来源在所规划的网上有资格时，调用其原生 `ECOPlanningService.begin(...)`，选项由该网的 `ECOPlannerOptions.from(settings)` 提供。其他合格的 AE2 网络走原版规划。实机对四颗钻石的缺料计划，Neo ECO 返回缺四颗；对本次脚本样板的四块玻璃，它展开样板并报告缺四份沙。借到池中 CU 只决定 LoomScript 指令怎样计费；经池准入的 LoomScript 样板由控制器代为注册到主网；普通远端供应器仍沿用原有规则。

已验证配置禁用回退、允许回退及同 tick 耗尽共享配额后再次申请得到 0 CU。已验证成型工厂 A 盘 ROM、B 盘编辑后读回、旧 1K 卷写满后保留原内容、VM 分配与地址查询。客户端实机通过面板输入命令，在编辑器用 Tab 将 time.t 补成 time.tick，保存到 B 盘后通过 cat 读回，已复核高亮与面板边界。物品工序已跑通 AE2 下单、后台执行和回货；实测见 [样板供应函数库](loom-pattern-provider-v1.md)。通用后台调度和其他资源搬运仍属后续阶段。
