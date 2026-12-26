# LoomOS 规格 v1

当前游戏中的独立作业、类、虚拟地址、网络库和路由命令，见[LS 实机语法表](../src/main/resources/assets/ifn/ae2guide/loom/language.md)、[LoomOS 命令](../src/main/resources/assets/ifn/ae2guide/loom/os.md)及[双厂通信](../src/main/resources/assets/ifn/ae2guide/loom/network.md)。文件系统的实际命令与旧盘兼容性见[1.0.2 使用手册](loomvm/production.md#文件和目录)。以下保留该版本设计稿的范围和示例。

> 适用：IFN 0.9+ 的 ME 集成工厂控制器。本文是实现契约。
> 标记：**[沿用 v0.1]** 来自 `docs/design-v0.1.md`；**[设计]** 本文新增；**[开放]** 待李运昇拍板。冲突以 v0.1 为准；v0.1 没写的默认值均为 [设计]（正文只在关键判断处逐条标注）。

## 0 定位

LoomOS 是跑在 **ME 集成工厂控制器**里的操作系统：POST → 挂载 → 内核 → 六个服务 → `/os/rc.loom` → 登录（[沿用 v0.1] §3.4）。它不是通用 OS，也不接管 AE2 的合成与寻路；它管的是这台工厂的账、文件、job、shell 和权限。硬件结构见 `factory-v1.md`。

| 事实 | 结论 |
|---|---|
| 宿主 | 控制器主面板的方块实体；面板被拆/区块卸载 = 机器停机 |
| 机器身份 | 主面板方块实体里的 UUID；拆下时写进掉落物 data component，拆了重放还是同一台 [沿用 v0.1] §3.2 |
| 磁盘 | 卷是物品里的镜像，插在控制器驱动器槽；卷跨存档不存在（`NO VOLUME`） |
| 所有权 | 在 `machine.json`，不在盘上；偷盘不等于接管工厂 [沿用 v0.1] §3.2 |
| 范围 | 六本账、文件系统、内存、job、shell、权限、路由器/DHCP 配置 |
| 不做 | 通用网络协议栈、AE2 合成树、逐设备限流、独立的路由器方块 GUI |

## 1 启动链

### 1.1 六个阶段

| 阶段 | 做什么 | 失败 |
|---|---|---|
| POST | 八项自检，逐行打印仪表盘；任何 FAIL 按 §1.3 处理 | 停机或降级 |
| 挂载 | 读 `machine.json`，按槽挂 A:/B:，校验镜像头与 `/os` | A: 缺失停机；B: 缺失只读启动 |
| 内核 | 读 `/os/kernel` 清单，校验 ABI 与服务表；内核本体在模组 jar 里 | 进 ROM rescue shell |
| 服务 | 按 vfs→proc→io→power→net→sched 启动，逐个自检 | 关键服务失败=蓝屏 |
| rc | 用 shell 批处理执行 `/os/rc.loom`，root 身份，超时 600 tick | 进 rescue shell，不 halt |
| 登录 | 面板终端显示登录提示；所有者 root，其他人 guest | 无 |

`/os/kernel` 是**清单**不是可执行代码：`{"abi":1,"services":[...],"libs":{...}}`；内核本体随模组 jar 走。这样 `reinstall` 能修 `/os`，内核仍跟模组升级 [设计]。rescue shell 是内核内置的只读 shell，只带 `ls`/`cat`/`reinstall` 三个命令；它由内核在 A: 存在但 `/os` 校验失败时启动。A: 整个不在 = 没有 boot volume，内核不启动，面板提示插盘 [设计]。

### 1.2 POST 八行

```text
LoomOS 0.3 "Weft"   POST
  controller    4x2x2            OK
  energy hatch  pool 120k FE/t
  router        L6               16 slots
  memory card   2K               free 1.4K
  A: boot       8K               /os 412
  B: data       64K              /snap 12
  net           10.1.0.2/16      OK
  channels      37 / 256
```

| 行 | 读什么 | OK 判据 | 失败动作 |
|---|---|---|---|
| controller | 16 格结构、主面板 UUID、地板 | 结构合法、UUID 可读 | FAIL → 停机，聊天栏报具体格 |
| energy hatch | 输入口、FE 缓冲、输出口 | 有输入口且缓冲>0 | `ABSENT` → 停 power 服务，其余启动 |
| router | 路由器档位、转发表容量 | L3/L6/L9/max，槽数 8/16/32/128 | FAIL → 结构不合法，停机 |
| memory card | 内存卡容量、空闲 | ≥2K 且内核可放 | FAIL → 停机（没有内存跑不了内核） |
| A: boot | 槽 0 镜像、`/os` 存在 | 镜像头合法、`/os/kernel` 可读 | `NO VOLUME` → 停机；`/os` 坏 → rescue |
| B: data | 槽 1 镜像 | 镜像头合法 | `ABSENT` → `/data` 只读，快照停用 |
| net | 本机 IP、租约、网关 | 有地址且租约有效 | `UNASSIGNED` → 启动，父网不可达 |
| channels | 已用频道/256 | ≤256 | `FULL` → 启动，新设备接不上 |

数字是示例，不是常量；只有 256 频道、八行格式、`ETA>30s` 触发线是硬约束。POST 本身在 8 tick 内出完；从 POST 到登录总预算 1200 tick（其中 rc 最多 600），超时进 rescue [设计]。

### 1.3 失败矩阵

- 结构/内存卡/A: 盘缺失或镜像坏：**halt**，面板停在 POST 最后一行，不产生 job；A: 在但 `/os` 坏：**rescue shell**，可 `reinstall`，`/data` 不动。
- B: 盘、能源、网络失败：**降级启动**，对应服务标红，shell 可用；`dmesg` 有原因。
- `/os` 损坏但内核在：**rescue shell**，可 `reinstall`；`/data` 不动。
- 服务启动失败：vfs/proc/sched 失败=蓝屏；io/power/net 失败=降级，对应账本停扣。

## 2 六本账

六个服务各管一本账；**账与账之间不许互借**——磁盘满不能拿内存抵，没电不能拿 IO 抵。每本账的"变负"= 透支/欠账，由所属服务拒绝或降级，不静默截断。

| 账 | 单位 | 来源 | 怎么扣 | 变负/扣不动的后果 |
|---|---|---|---|---|
| 盘容量+磨损 | 512B 扇区 | 磁盘物品档位（8K/64K/256K/1M）[设计] | 每次写扇区 +1；元数据、快照 COW 另计 | `ENOSPC`；磨损到顶只读，最终 `NO VOLUME` |
| 卡容量 | 字节 | 内存卡档位（2K/8K/32K/128K）[设计] | job 启动时一次性划 code+max_stack+heap；分配时扣 | `ENOMEM` / `STACK_OVERFLOW`，只崩该 job |
| IO 池 | IO 单元/秒 | `machine.json` 的 `pools.io_rate`，默认 256 [设计] | 每个设备事务 1 单元 + 每 KiB 1 单元；排队计入 backlog | 积压；`ETA>30s` 持续 5s → 蓝屏 |
| 能量池 | FE/t | 能源仓输入口 + 缓冲 | 在线设备待机功耗 + 每次操作功耗 | 先甩非关键设备，再停 job；`E_NO_POWER` |
| 256 频道+IP | 频道/租约 | 工厂总线 256；DHCP 池 256 | 有 IP 的设备 1 频道 + 1 租约；路由器上行 1 频道/1 IP | 第 257 台接不上；地址冲突双方下线 |
| job 份额 | 权重 1..100 | `run --share`，默认 10 | 按 `used/share` 记欠账；让出点结算 | 欠账高的等；有人饿死，但不崩 |

### 2.1 盘容量与磨损（vfs）

`free = capacity - used - reserved`；`reserved` 是 5% 系统保留（崩溃转储、日志、journal），普通 job 不能动。写一次 512B 扇区扣 1 扇区；目录项、inode、位图更新另扣；快照的 COW 写同样扣。写入超过 `free` → 语句级 `ENOSPC`，不部分写入。磨损按扇区写计数，擦除块 64 扇区，轮转磨损；90% 黄字、100% 只读、120% 报废（镜像不可读）。`df` 显示容量、已用、保留、磨损百分比。

### 2.2 卡容量（proc）

`partition = code + max_stack + heap_reserve`，其中 `heap_reserve = max(128B, partition × 25%)`。job 启动时一次性从空闲区划走，运行中堆只在这个分区里长；不向系统再要内存。`ps` 与 POST 显示卡总量、内核/服务占用、空闲、碎片；2K 卡的内核 384B + 服务 256B，剩 1.4K，正好是 POST 那行。申请不到分区 → job 进 `WAIT_MEM` 排队，不崩别的 job；分区内堆耗尽 → 程序级 `ENOMEM`。

### 2.3 IO 池（io）

池速率 `pool_rate` 默认 256 单元/秒（可在 `machine.json` 调，[设计]；v0.1 只定了"两池共享"，数值未定）。每个 `io`/`supply` 事务按"1 单元 + 每 KiB 1 单元"扣，`craft` 按每次轮询 1 单元扣；`wait` 不扣 IO。`backlog / pool_rate = ETA`；10s 黄字预警，ETA>30s 持续 5s → 蓝屏 [沿用 v0.1]。`bw -w 30s` 显示各 IP 的 avg/peak/占池比与池的 backlog/ETA。

### 2.4 能量池（power）

`draw = Σ(在线设备待机) + Σ(操作功耗)`；能源仓输入口每 tick 注入 FE，缓冲有上限。`draw > input + buffer` 时按顺序甩负载：①非关键设备（照明、装饰、非 job 占用）②低 share 的 job ③全部 job；被甩的设备离线，job 语句 `E_NO_POWER`。能量回到正数后按相反顺序恢复；恢复不自动重跑失败的 step，等 `retry`。能量为负不会蓝屏，只会停机——这是 v0.1 的分级。

### 2.5 256 频道 + IP 租约（net）

`channels_used = 有 IP 的设备数 + 路由器上行 1`；上限 256。每个有 IP 的设备同时占 1 条租约，DHCP 池 256；路由器对父网恒占 1 频道、1 IP，内部设备靠转发表 K 槽出去（K=路由器档位）。第 257 台：`E_NO_CHANNEL`，不崩，不静默挤掉别人。同子网重复 IP：双方一起下线，红字报错 [沿用 v0.1]。路由器/DHCP 掉线：已有租约继续用，新设备只能手动配 [沿用 v0.1]。

### 2.6 job 份额（sched）

`--share` 是相对权重，不是配额；`used/share` 高于平均的 job 欠账，在让出点被推迟。欠账不会让 job 崩溃，只会让它等；最坏情况是低 share 的 job 长期排不上（饿死），`ps` 的 `DEBT` 能看到。份额账不跨重启保存，重启后从 0 开始。

## 3 文件系统

### 3.1 宿主目录（v0.1 原文）

```text
<world>/factory/
  machines/<machine-uuid>/
      machine.json        # 名字、所有者、挂载表、job 表、配置
      snap/               # 快照（COW extents 与元数据）
      crash/              # 崩溃转储
  disks/<disk-uuid>.img   # 卷本身
```

| 路径 | 内容 | 谁写 |
|---|---|---|
| `machine.json` | 机器元数据；原子写；上限 64 KiB | 服务/管理界面 |
| `snap/<snap-id>/` | 快照的块映射与 COW 数据；逻辑大小计入卷配额 | vfs |
| `crash/<tick>-<kind>.json` | 崩溃转储；系统保留 5% 空间 | 内核 |
| `disks/<uuid>.img` | 卷镜像；一个磁盘物品一个文件 | vfs |

`machine.json` 里放 `jobs` 数组（≤64 条），不另开 jobs 文件，保持 v0.1 的目录形状。示例：

```json
{"version":1,"uuid":"...","name":"Smeltery","owner":"<player-uuid>",
 "mounts":[{"slot":0,"letter":"A:","disk":"...","at":"/"}],
 "jobs":[{"id":7,"path":"/jobs/feeder.loom","step":"main","share":10,"on_boot":"rerun"}],
 "config":{"allow_guest_run":false,"pools":{"io_rate":256}}}
```

### 3.2 卷、盘符、挂载

- 槽 0 = `A:`，槽 1 = `B:` [沿用 v0.1]；默认 `A:` 挂 `/`，`B:` 挂 `/data`；`/os` 在 A:。`/tmp` 是 A: 上的目录，guest 写配额 64 KiB，开机清空 [设计]。
- 镜像头：512B superblock（magic `IFNVOL1`、版本、扇区数、空闲数、根 inode、磨损计数、UUID、标签、校验和）；inode 表；空闲位图；journal（仅 ≥64K 的卷）；数据簇（4 扇区=2 KiB）。8K 小卷不做 journal，元数据双写+校验 [设计]。
- 卷跨存档不存在：镜像 UUID 对不上、文件缺失 → `NO VOLUME`，挂载点空，`ls` 报错。
- 热拔：写操作立即 `E_NO_VOLUME`；已打开的文件句柄失效；不崩内核。
- 孤儿盘：主面板丢了=新机器，旧盘用 `mount <盘符> <盘UUID>` 挂回（v0.1 §2.1.1 原文）；`umount` 是扩展 [设计]。

### 3.3 原子写、配额、快照、磨损

**原子写**：写同目录 `.name.tmp.<pid>`，写完 fsync，再 rename 覆盖目标；rename 是元数据事务，journal 保证掉电可重放。崩溃遗留的 `.tmp` 在挂载时清理。`>` 默认不覆盖（已存在即 `E_EXIST`），`>>` 追加 [设计]。

**配额**：卷硬上限=容量；单 job 写配额 `min(卷容量×25%, 1 MiB)`，超了 `ENOSPC`；系统保留 5% 只给 crash/journal/日志；快照最多 8 张，最旧的先淘汰（崩溃转储引用的那张不淘汰）。

**快照**：块级 COW，写时复制、引用计数；快照的逻辑字节计入卷配额，不能白拿空间。触发：开机且上次非正常关机、`reinstall` 前、库/系统升级前、手动 `snap take <name>`；`snap restore` 只回滚目标卷，需 root。恢复中途掉电由 journal 回滚。

**磨损**：每写一个 512B 扇区计数 +1；擦除块 64 扇区，轮转使用；`df` 显示百分比。阈值 90% 黄字、100% 只读、120% 报废。只读后仍可读、可 `export`；报废后 `NO VOLUME`，只能换盘。

**export**：把文件打成 base64 文本 blob 打到终端（≤16 KiB），用于跨存档分享；不生成二进制附件 [沿用 v0.1 的"文本 blob"]。

## 4 内存模型

### 4.1 一张卡，动态分区

整机共享一张内存卡 [沿用 v0.1]；档位 2K/8K/32K/128K。内核固定 384B，六个服务固定 256B，其余是 job 空闲池。job 启动时 `proc` 用 first-fit 找连续分区，8 字节对齐，最小 512B；没有合适分区就 `WAIT_MEM` 排队，等别的 job 结束。v1 不做运行中压缩，碎片导致"总空闲够但没有连续块"时只能继续 `WAIT_MEM`，不报 `ENOMEM`；代价是长跑 job 可能一直等，建议 v1.1 加"重启低优先级 job 来合并"的策略 [设计]。

### 4.2 分区布局

```text
低地址
+------------------+
| code（定长）      |  字节码 + 常量池 + 字符串字面量，只读
+------------------+
| stack ↑          | 向上增长，上限 max_stack
|   ......         |
| heap ↓           | 向下增长；String/struct/DeviceSet/Buf
+------------------+
| heap 预留        |  max(128B, 分区×25%)
高地址
```

代码段定长来自编译器；`max_stack` 来自编译器；堆预留计入分区大小，但只在实际分配时记账。栈指针和堆指针相撞 → 程序级 `STACK_OVERFLOW`（v0.1 统一用这个码），转储里带 `cause=stack|heap` 区分是谁撞的。栈/堆各自还有硬上限：栈帧超过 `max_stack` 也算 `STACK_OVERFLOW`；堆超过预留算 `ENOMEM`。

### 4.3 分配与释放

job 启动时划整个分区，结束/被杀时整块归还；`Buf` 的 `free` 只在 job 内复用，不还给系统。内存卡热拔 → 系统立即 halt（内核也在卡上），没有转储；下次开机 POST 会报 `memory card ABSENT`。

## 5 启动与故障恢复

### 5.1 世界保存/宕机：不续跑

世界保存、服务器停止、区块卸载 → OS 停机，**不续跑** [沿用 v0.1]：运行中的 job 标 `interrupted`，栈和堆丢弃，只保留 job 表。下次开机从 POST 重来，按 `on_boot` 策略处理：

| on_boot | 行为 | 默认用于 |
|---|---|---|
| `rerun` | 从 step 开头重新跑 | `rc` 启动的常驻 job、`run --persist` |
| `hold` | 标 `interrupted`，等人工 `run` | 交互式 `run` 的一次性 job |
| `drop` | 从表里删掉 | 明确一次性的临时 job |

`run` 默认 `hold`，`rc` 里的 `run` 默认 `rerun`；`--persist` 显式改 `rerun`。因为不从中断语句续跑，step 必须幂等（`loom-v1.md` §7.4）。区块卸载算停机；要不要给工厂加 chunk anchor 是开放问题（§10）。

### 5.2 crash/ 转储

程序级/系统级故障写 `crash/<tick>-<kind>.json`，字段：版本、kind、tick、machine、job、step、pc、module、错误码、LoomScript 栈帧、最后 32 条语句、六本账快照、dmesg 尾部 64 行。保留最近 16 份，超了删最旧；系统保留 5% 空间，写不下时先删旧转储再写，绝不因为转储失败掩盖原错误。世界崩溃（服务器 kill）只能尽力写，写不下就只留在 `dmesg` 环形缓冲里。

### 5.3 蓝屏

触发：`ETA = backlog / pool_rate > 30s` 持续 5s（10s 黄字预警）[沿用 v0.1]。蓝屏时所有 job 停、六个服务停、终端保留一个最小 `reboot` 通道；画面 = 最后一次 `bw` 快照 + 错误码 + tick。`reboot` 重新 POST；`reboot --safe` 跳过 `/os/rc.loom` 和非核心服务，只起 vfs/proc/sched + rescue shell [设计]。蓝屏不会自动重启（建议，见 §10）。

### 5.4 失败分级

| 级别 | 触发 | 影响 | 恢复 |
|---|---|---|---|
| 语句 | `fail`、`wait` 超时、设备离线、没物品/样板、端口满、没频道、没电、没权限、`ENOSPC` | 当前 step 本次尝试失败，按 retry 重试或挂起 | 重试/人工 |
| 程序 | 爆栈、堆耗尽、越界、除零、空引用、重复 free、模块哈希不符 | 该程序实例崩溃，job `failed` | 改脚本重跑 |
| 系统 | IO 积压过久、内核错误、内存卡被拔 | 全厂停 | `reboot`/换卡 |

## 6 Shell

### 6.1 模型

shell 是 LoomScript 的 REPL：**每一行 = 一条 LoomScript 语句**（[沿用 v0.1]），文件/系统命令是外壳内建，先按首 token 识别，再交给 LoomScript 编译器。每行在 shell 身份下作为一个子 job `line:<n>` 执行，行超时 6000 tick，`Ctrl+C` 取消当前行（kill 这个子 job、释放设备预留，shell 本身不退）。v0 不支持多行块；`if`/`for` 要写成一行（`if (x) { print x; }`），脚本用 `nano` 写文件再 `run` [设计]。提示符 `root@factory:/#` 或 `guest@factory:/$`。

### 6.2 文件命令

| 命令 | 语义 | 限制/错误 |
|---|---|---|
| `cd [path]` | 切换目录；无参回 `/` | 不存在 `E_NOENT`；不能穿出卷根 |
| `ls [-l] [path]` | 列目录 | 无 `-R`；不递归 |
| `pwd` | 打印当前路径 | — |
| `df [-h] [path]` | 容量/已用/保留/磨损百分比 [设计] | — |
| `mkdir <path>` | 建一级目录 | 父目录必须存在；已存在 `E_EXIST` |
| `rmdir <path>` | 删空目录 [设计] | 非空 `E_NOTEMPTY`；不递归 |
| `rm <path>` | 删文件 | **不递归**；目录 `E_ISDIR`；`-r` 不支持 |
| `cp <src> <dst>` | 复制文件 | 目标存在 `E_EXIST`；目录 `E_ISDIR` |
| `mv <src> <dst>` | 移动/改名 | 同上；跨卷是复制+删，非原子 |
| `cat <path>` | 打印文本 | 二进制拒；>64 KiB 分段 |
| `echo <text> [> file] [>> file]` | 打印或写文件 | `>` 不覆盖；`>>` 追加 [设计] |
| `nano <path>` | 全屏编辑 | 80×24；Ctrl+S 原子保存，Ctrl+X 退出；≤16 KiB |

没有管道、通配符、命令替换、环境变量；路径 `"..."` 可含空格。所有写操作走 tmp+rename；`rm` 只删文件，目录用 `rmdir`（只删空目录）。

### 6.3 系统命令

| 命令 | 语义 |
|---|---|
| `run <path>[#step] [--share N] [--param k=v] [--detach] [--persist] [--recompile] [--yes]` | 编译/检查/入队；默认 attached 输出；`--detach` 打印 job id；`--recompile` 见 `loom-v1.md` §6.3 |
| `record [start <path>] [stop]` | 把后续 shell 行录成 `.loom` 脚本；`record` 单独看状态 |
| `deps <path>` | 打印 import 图、每个模块哈希、加载状态，不执行 |
| `router [show\|set <port> <ip>\|clear <port>\|lan <cidr>]` | 改 `/os/etc/router.json`，`netd` 校验后应用 [设计] |
| `bw [-w 30s]` | 各 IP 的 avg/peak/占池比、池 backlog/ETA |
| `ps [-a]` | job id/state/owner/share/debt/step/mem/wait 原因；`-a` 含已结束 |
| `top` | 每秒刷新的实时视图，`q` 退出 |
| `dmesg [-n N] [-f]` | 内核环形缓冲；`-f` 跟随，Ctrl+C 停 |
| `reboot [--safe]` | 停 job、刷盘、重新 POST；`--safe` 跳过 rc |
| `reinstall [--yes] [--full]` | 从模组 ROM 恢复 `/os`；先快照；默认保留 `/os/etc`（路由/DHCP 配置）；`/data` 不动；需 root |
| `mount <盘符> <盘UUID>` | 挂孤儿盘（v0.1 §2.1.1 原文） |
| `umount <盘符>` | 卸载；有打开文件时拒绝 [设计] |
| `snap [list\|take <name>\|restore <name>]` | 快照管理；restore 需 root [设计] |
| `export <path>` | base64 文本 blob 打到终端，≤16 KiB [设计] |

### 6.4 输出与错误

每条命令成功打印结果或 `ok`，失败打印 `E_*: 原因` 并写 `dmesg`；没有 `$?`/管道退出码。`print` 进当前 job 的 8 KiB 环形缓冲；attached shell 实时显示。`dmesg` 保留最近 1024 行，按 `debug/info/warn/error` 分级。

**nano**：当前终端使用 AE2 面板、多行编辑、高亮和 Tab 补全，方向键移动，`Ctrl+S` 保存，`Ctrl+X` 退出。详见 [运行时补充](loom-runtime-extension-v1.md)。编辑 `/os` 需要 root；guest 只能编辑 `/tmp`。

## 7 权限

### 7.1 身份

| 身份 | 谁 | 能力 |
|---|---|---|
| root | `machine.json.owner` 的玩家 | 读写全卷、`run`、`reboot`、`reinstall`、`mount`、`snap`、改路由器/DHCP 配置 |
| guest | 其他玩家 | 读 `/os`、读写 `/tmp/<player>`（64 KiB）、在 `allow_guest_run` 时 `run`；不能写 `/os`、`/data`、不能管理命令 |
| system | 内核/六个服务/`rc` | 不受用户权限限制；`rc` 以 root 跑 |

root 绑 `machine.json` 的所有者，不是"第一个开 shell 的人"（v0.1 §5 标 [推]，本文按此实现并细化 [设计]）。所有者离线不影响身份；别人拿不到 root。所有权转移走管理界面"Transfer ownership"，需当前所有者确认，原子写 `machine.json`，并停掉旧所有者名下的 job [设计]。

### 7.2 以调用者权限执行

`run` 以**调用者**身份执行，不因脚本文件属于 root 而提权；`import` 的库同样继承调用者身份（`loom-v1.md` §6.5）。`run` 一个不属于自己的脚本时，shell 打印所有者并要求确认（`--yes` 跳过）[设计]。没有 setuid、没有 sudo、没有"系统 job"给用户提权的口子；`rc` 是唯一 root 批处理，且只能由开机流程启动。

## 8 与硬件的绑定

### 8.1 面板交互

| 操作 | 已成形 | 未成形 |
|---|---|---|
| 右键主/副面板 | 打开终端 | 触发多方块校验并报具体格（现行为，保留） |
| 潜行右键主面板 | 打开管理界面 | 同校验 |
| 潜行右键副面板 | 打开管理界面 | 同校验 |

这是对 README 当前"右键面板=校验"的行为改变：v0/v0.5 沿用 `factory-v1.md` §4，右键只做校验并报状态，已成形时用潜行右键主面板打开终端（临时入口）；v1 起成形后右键改为终端，潜行右键改为管理界面，校验只在未成形时发生 [设计]，需要李运昇拍板（§10）。终端是 80×24 字符、2000 行回滚、16 色、输入行、Tab 补全；`nano` 占满整屏。管理界面分页：Status（POST）、Disks（挂载/孤儿盘）、Router（转发表）、Pools（IO/能量）、Jobs（ps）、Owner（转移）。

### 8.2 路由器与 DHCP 配置

**不另开方块 GUI**：路由器的配置口就是控制器面板打开的 LoomOS 终端/管理界面。权威配置是 `/os/etc/router.json`：

```json
{"version":1,"lan":"10.1.0.0/16","slots":[
  {"port":1,"device":"10.1.0.7"},
  {"port":2,"device":"10.1.0.8"}
]}
```

`net` 服务的 `netd` 每 20 tick 检查文件哈希；变了就校验：`lan` 是空（自动领 /16）或合法且不与父网重叠；端口 1..K（K=路由器档位 8/16/32/128）、设备在线且租约有效、无重复、无未知 IP；全过才原子应用，否则保留上一份好配置并在 `dmesg` 报错。父网按 `10.0.0.5:1..K` 访问，槽号=port；一槽一台内部设备，父网看到合并库存 [沿用 v0.1] §2.5。管理界面的 Router 页与终端 `router` 命令都读写同一个文件，不维护第二份状态。

`router` 命令是文件的前端：`router show`、`router set <port> <ip>`、`router clear <port>`、`router lan <cidr>`；它只原子改 `/os/etc/router.json`，不直接动转发表，`netd` 仍是唯一应用者 [设计]。

DHCP 同理由 `/os/etc/dhcp.json` 配：`mode: ae-only|all`、池范围；`netd` 应用，默认 `ae-only` [沿用 v0.1]。路由器/DHCP 掉线时已有租约继续用，新设备手动配 IP。

### 8.3 磁盘、内存、能源、拆机

- 磁盘/内存卡是物品，插控制器对应槽；热拔按 §3.2/§4.3 处理。
- 能源从输入口进、输出口给总线，电被两个口夹住 [沿用 v0.1] §2.1.1；能量账由 power 服务读输入口。
- 拆任意一块 → 多方块解体、机器离线，`machines/<uuid>/` 保留；原样拼回=同一台机器；主面板丢失=新机器（剩下的副面板顶上成为新 master，生成新 UUID），旧盘孤儿，用 `mount` 挂回 [沿用 v0.1] §2.1.1。
- 机器身份挂主面板方块实体（拆下时写进掉落物 data component）；副面板不带 UUID，放第二块时认领相邻 master（README 当前实现）。

## 9 实现分期

| 阶段 | 范围 | 验收 |
|---|---|---|
| v0 最小可跑 | 内核骨架；POST 八行；挂 A:/B:（只读）；`/os` 从模组资源只读挂载；shell 三个命令 `ls` `cat` `pwd`；无 LoomScript、无 job、无写入 | 开发世界拼出控制器、插 A/B 盘，潜行右键主面板打开终端看到八行；`ls /os`、`cat /os/rc.loom`、`pwd` 正确；拔 A 盘报 `NO VOLUME`；不崩服务端 |
| v0.5 | LoomScript v0 解释器 + `run`；`/data` 可写；文件命令 `mkdir`/`rm`/`cp`/`mv`/`echo`/`nano`；`dmesg`/`ps`；单 job；`/os/rc.loom` 批处理；job 表落 `machine.json` | 8.1/8.2 脚本能跑；重启后 `hold` job 不自动跑、`rerun` job 从 step 重来；写满 `/data` 报 `ENOSPC` |
| v1 | 六服务完整；sched 份额 + 协作抢占；proc 内存分区；vfs 配额/COW 快照/磨损；crash 转储；蓝屏；router/DHCP 配置；权限；能量/IO/网络账 | 2 KiB 卡跑两个 job；IO 积压触发蓝屏可 `reboot`；guest 不能写 `/os`；路由器槽改动 20 tick 内生效 |
| v1.1 | 管理界面；`export`；`--safe`；自动恢复策略；性能与碎片整理 | 全量回归；蓝屏恢复路径演练；快照回滚不丢 `/data` |

## 10 开放问题与建议

| 问题 | 建议 | 代价 |
|---|---|---|
| 区块卸载/加载 | v1 停机不续跑；后续加可选 chunk anchor | 工厂离开视野就停，玩家要守着；anchor 增加常加载开销 |
| 蓝屏恢复 | 手动 `reboot` 默认；看门狗默认关，可选 60s 后 `--safe` 自动重启 | 手动恢复慢；自动可能陷入崩溃循环、掩盖原错误 |
| 面板右键改成终端 | 成形后右键=终端，校验只在未成形；潜行右键=管理 | 改变现有习惯；需要教程/提示 |
| IO/能量数值 | 先用 `pools.io_rate=256`、待机/操作功耗表占位，进游戏平衡 | 数值不对会要么太松要么全厂卡；要一轮实测 |
| 所有权转移 | 管理界面确认后原子写，停旧 owner 的 job | 误操作会把工厂交给别人；需要二次确认 |
| 库更新 | 见 `loom-v1.md` §6.6：默认拒绝 + 显式 `run --recompile` | 升级多一步确认；换来运行代码可审计 |

最需要拍板：**区块卸载策略（§10 第 1 条）**、**蓝屏恢复策略（§10 第 2 条）**、**面板右键行为（§8.1）**。前两条定"工厂能不能无人值守"，第三条定玩家每天怎么用这台机器。
