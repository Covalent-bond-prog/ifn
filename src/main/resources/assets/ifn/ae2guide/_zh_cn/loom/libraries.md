---
navigation:
  title: LoomScript 命名空间与函数拓展库
  icon: ifn:program_data
  parent: ifn:index.md
  position: 22
item_ids:
  - minecraft:potion
---

# LoomScript 命名空间与函数拓展库

独立作业可用 `import "/data/tools.ls" as tools;` 加载自己写的库，之后通过 `tools.函数名(...)` 调用库的顶层函数。同一文件在同一个作业中只初始化一次。跨厂调用用 `import "std/net" as net;`，完整接口和可运行示例见[双厂通信](network.md)。独立作业引入 `std/sequence` 时，投料取自主网 ME，成品回到主网 ME；订单回调使用各自的订单缓冲。

## 工厂端口调度

独立作业可引入 `std/transfer`。例如，水电解机和净化工厂都拿到厂内地址后，可以从电解机的氧气输出面抽气，送至净化工厂的化学品输入面。面名是世界方向，须与机器的面配置一致。

```js
import "std/transfer" as tx;
let separator = bind("ip:192.168.0.20").one();
let purifier = bind("ip:192.168.0.21").one();
let moved = tx.chemical(separator.output.side("east"), purifier.input.side("up"), "mekanism:oxygen", 1000);
```

| 函数 | 数量单位 |
| --- | --- |
| `tx.item(来源, 目的, 注册名, 数量)` | 个 |
| `tx.fluid(来源, 目的, 注册名, 数量)` | mB |
| `tx.chemical(来源, 目的, 注册名, 数量)` | mB，使用 Applied Mekanistics 的存储适配 |
| `tx.energy(来源, 目的, 数量)` | FE，两个端点均须为设备面 |

四个函数的数量均可填 1 到 9223372036854775807。填最大值表示这一次尽量多搬，返回值仍是实际搬运量。同一工厂的所有 `tx` 作业共享内存卡当刻的物品、流体和化学品带宽。每档每刻可搬 1 件物品或 1000 mB，混合搬运按实际用量累计。四张 256K 卡合计每刻可搬 1024 件物品，或 1024000 mB。空转和目的端拒收的数量不扣带宽。

能量按两端当次可供、可收的 FE 交付，使用能源仓时还受仓的剩余吞吐限制。龙之研究的 OP 端口可直接协商 64 位数量；只提供标准 NeoForge FE 接口的设备按该接口可表达的单次数量响应。

返回值是本次实际搬运量。来源为空或目的已满会返回 0，脚本可以继续调度其他设备。物品、流体和化学品可以用 `me` 表示主网库存。也可以用 `bind("pos:-38,-58,157").one()` 按世界坐标选择本厂已经分配地址的工位。

## 在 Shell 里查询

每次 `print` 后写一次内建调用。例如输入 `print math.max(3, 8)`，得到 `8`。这些调用在交互终端执行。订单函数中可直接打印订单字段或文字；工序通过 import 使用下方两个库。

| 函数 | 参数和结果 |
| --- | --- |
| `math.min(a,b)`、`math.max(a,b)`、`math.abs(n)` | 比较有符号整数或取绝对值。 |
| `item.classOf("ae2:silicon")`、`item.tags("ae2:silicon")` | 查已注册物品的实现类和排序后的标签。标签可帮助识别材料类别。 |
| `resource.kind("minecraft:water")` | 查注册资源类型；物品与流体共用 ID 时优先物品。 |
| `vm.alloc("buf", 32)`、`vm.address("buf")`、`vm.free("buf")` | 在当前虚拟机会话分配 32 字节，查询字节地址，用完释放。内核与系统服务保留前 640 字节。 |
| `time.tick()`、`time.day()`、`time.date()` | 返回世界游戏刻、游戏日序号、宿主机的 UTC 日期。 |
| `log.tail(8)` | 读取最近八条会话日志，条数范围为 0 到 32。 |

调用的基本开销为 4 CU，每个参数 1 CU。运算与地址查询额外花 2 CU；分配内存、释放、实现类和日期额外花 8 CU；物品标签和日志额外花 16 CU。例如 `math.max(3,8)` 一共用 8 CU。积累够算力后才会返回结果。

## 样板供应函数库

在脚本顶部写 `import "std/pattern_provider" as pp`。回调签名形如 `fn make(o: pp.Order) -> Int`。在 `step publish` 中声明以下内容。

| 写法 | 含义 |
| --- | --- |
| `pp.requires(make, "minecraft:sand", 1)` | 声明每次调用消耗的外部原料，使 ME 或 Neo ECO 规划器看得到依赖。 |
| `pp.provide("minecraft:glass", false, make)` | 将这个具体物品 ID 注册为可下单的单件目标。布尔参数控制组件匹配。 |
| `pp.provide(pp.held("minecraft:potion"), true, make)` | 发布时从主手同 ID 物品读取实际组件，例如药水类型，并精确匹配。取样不消耗物品。 |
| `o.input`、`o.output` | 本单的投料与交货缓冲。产物进入缓冲并成功返回后，ME 才能收货。 |

宽松匹配允许工序按 ID 收取；ME 订单仍需要对应堆栈键的成品。若出现组件不符，请核对命名、药水等数据。工厂绑定设备消耗 4 CU，打印 2 CU，返回 1 CU；常规机器每次查询或搬运按 8 CU 加所访问的槽数计费。

## 序列装配库

在样板供应库下再写 `import "std/sequence" as sq`。用 `let m = bind("type:ifn:sequence_basic").one()` 绑定机器后，可在函数体内调用：

| 写法 | 用途 |
| --- | --- |
| `let n = sq.faces(m)` | 取得可用逻辑面数。 |
| `let f = sq.physical(m, "east")` | 将东面换算为已配置的逻辑面编号，供后续步骤使用。 |
| `sq.put(m, "alpha", "ae2:printed_silicon")` | 从订单原料送入指定逻辑面，每次一件。可用整数面号或前面取得的编号。 |
| `sq.take(m, "beta", "ifn:memory_card_1k")` | 从指定面等待并收取实物，存入本单输出。 |

`inspect` 还能查询设备暴露的流体、FE、化学品等能力。ME 库存按其原始资源键显示；上面的物品工序按堆栈转移，包裹作为完整物品搬运。

序列库还接受第四个整数参数（1–64）。例如 `sq.put(m, "alpha", "ae2:printed_silicon", 4)` 一次请求投入四块硅板，`sq.take(m, "beta", "ifn:memory_card_1k", 2)` 依次取回两张单件成品。省略数量即为一。ME 每次样板派单仍订一件目标；批量工序可将中间件留在机器供后续订单取用，或用 `recover` 取回该单多出的缓冲实物。
