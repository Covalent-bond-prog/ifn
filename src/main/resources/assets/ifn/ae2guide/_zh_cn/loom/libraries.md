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

`math.max` 中的 `math` 是命名空间，`max` 是其中一个函数。Shell 可以直接求 `print math.max(3, 8)` 的值。脚本使用扩展库时，要先用 `import` 写明库名，并用 `as` 给它取一个文件内使用的名字。例如 `import "std/sequence" as sq` 以后，`sq.faces(m)` 就表示查询装配器 `m` 的逻辑面数量。

独立作业可用 `import "/data/tools.ls" as tools;` 加载自己写的库，之后通过 `tools.函数名(...)` 调用库的顶层函数。同一文件在同一个作业中只初始化一次。跨厂调用用 `import "std/net" as net;`，完整接口和可运行示例见[双厂通信](network.md)。独立作业引入 `std/sequence` 时，投料取自主网 ME，成品回到主网 ME；订单回调使用各自的订单缓冲。

普通脚本的 `io`、`supply`、`craft` 和订单的 `pp.requires` 同样接受正的 64 位数量。搬运中的超时从最后一次成功搬动物品起算；`craft` 的超时包含 AE 合成规划与等待交付的总时长。大额订单在恢复或拆除路由器时，同一种缓冲物料超过 36 组会装进只读取出的 ME订单回收元件。将元件放入 ME 驱动器即可取回。

## K0 标准库

用 `ls /os/lib/std` 查看十一个只读 LS 标准库。要查询 ME，可写 `import "std/ae2" as ae;`。JS 可以用 `mpm.call("std/time.tick")` 调用同一套服务，结果是文本。JS 支持 `sleep(200)` 和 `trim()`、`includes()`、`slice()` 等字符串方法。原生 LS 可以用 `for … of` 遍历 `bindAll` 返回的设备集合。

| 模块 | 用法 |
| --- | --- |
| `std/ae2` | `count`、`has` 查询库存，`orders` 查看订单。使用 `craft(id,n)` 后反复调用 `poll()` 提交并跟踪交付。LS 语句 `craft "minecraft:glass" x 1 timeout 1200` 会自动完成这两步。 |
| `std/device` | `bind` 返回唯一 IP，`bindAll` 每行返回一个 IP。用 `at`、`size`、`online`、`cap`、`count`、`free` 和 `capacity` 查询设备及端口。 |
| `std/lines` | `endOfLine` 和 `nextLine` 扫描 UTF-8 文本。`put`、`prefix`、`row` 写入缓冲区，`flush` 送出剩余内容。 |
| `std/fs` | `read`、`exists`、`list`、`isDir` 查询文件和目录。`entries` 每行列出一个名称，目录末尾有斜杠。`size` 返回文件的 UTF-8 字节数。`mkdir`、`write`、`copy`、`move` 和 `remove` 需要 root |
| `std/time`、`std/env` | `tick` 和 `day` 读取世界时间，`get` 获取变量。 |
| `std/process`、`std/net` | `argc`、`argv` 和 `cwd` 读取启动参数与目录。`stdin()` 读取管道文本，`write(text)` 原样输出。`resolve(path)` 解析相对路径。本机用 `send(pid,text)`。具名邮箱用 `listen(name)` 和 `send(host,name,text)`。`receive()` 取一条消息，`sender()` 查看发送者。 |
| `std/solver` | `next()` 领取[模拟车间](../factory/workshops.md)任务票。`size(t)` 和 `target(t,i)` 读取行数和目标。`greedy(t)` 或 `coordinateDescent(t)` 生成解，`commit(t,solution)` 送验。普通作业需 root 权限，用 `read(t,"detail")` 查收益。 |
| `std/sequence`、`std/transfer` | 给序列机供料或取回产物，按下文方法搬运物品、流体、化学品和 FE。 |

`std/fs` 接受绝对路径。`read` 保留 BOM 和原换行，`write` 写入提供的完整文本。追加内容可在 LoomShell 使用 `>>`。无效编码会触发 `E_ENCODING`。`mkdir` 会补齐上级目录。`copy(src,dst)` 和 `move(src,dst)` 只处理文件，目标必须是完整的新文件名。`remove` 只删除文件或空目录。修改需要 root，`/os`、`.exl` 和 `.lvm` 受保护。下面的程序可重复运行，输出 `2`。

~~~ls
import "std/fs" as files;
files.mkdir("/home/reports/shift");
files.write("/home/reports/shift/status.txt", "OK");
print files.size("/home/reports/shift/status.txt");
~~~

SFM 程序操作真实容器。用 `devices` 查询实际地址，替换示例中的两个 IP，并保存为 `/home/line.sfm`。

~~~text
EVERY 20 TICKS DO
    INPUT RETAIN 3 minecraft:copper_ingot FROM "192.168.0.7" BOTTOM SIDE SLOTS 0
    OUTPUT 1 TO "192.168.0.8" TOP SIDE
END
~~~

### 按 UTF-8 字节处理文本行

把下面的程序保存为 `/home/number.ls`，运行 `cat /os/lib/hello.ls | run /home/number.ls`。每行前会出现从 1 开始的行号和一个制表符。

~~~ls
import "std/process" as proc;
import "std/lines" as lines;

let data = proc.stdin();
let pos = 0;
let n = 1;
while (pos < text.size(data)) {
    let end = lines.endOfLine(data, pos);
    lines.prefix(n, 9);
    lines.row(data, pos, end);
    pos = lines.nextLine(data, end);
    n += 1;
}
return lines.flush();
~~~

`pos` 和 `end` 都是从 0 开始的 UTF-8 字节偏移。`endOfLine(data,pos)` 找到 CR、LF 或文本末尾，`nextLine(data,end)` 会跳过整个 CRLF。外层循环用 `pos < text.size(data)` 判断是否还有数据，因此也能处理没有换行符的末行。

`prefix(n,9)` 输出十进制数字和制表符，`row(data,pos,end)` 取出从 `pos` 开始、到 `end` 之前的字节并补一个 LF。`put(b)` 可逐字节写入。三者共用按需分配的 256 字节缓冲区，自动在 UTF-8 字符边界送出数据。请在返回前调用 `flush()`，否则最后一段可能留在缓冲区。若要原样复制文本，可直接使用 `proc.write(proc.stdin())`。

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

在样板供应库下再写 `import "std/sequence" as sq`。先在本厂执行 `devices` 查装配器的 IP，把 `let m = bind("ip:192.168.0.7").one()` 中的示例地址替换为它的地址。绑定后，可在函数体内调用：

| 写法 | 用途 |
| --- | --- |
| `let n = sq.faces(m)` | 取得可用逻辑面数。 |
| `let f = sq.physical(m, "east")` | 将东面换算为已配置的逻辑面编号，供后续步骤使用。 |
| `sq.put(m, "alpha", "ae2:printed_silicon")` | 从订单原料送入指定逻辑面，每次一件。可用整数面号或前面取得的编号。 |
| `sq.take(m, "beta", "ifn:memory_card_1k")` | 从指定面等待并收取实物，存入本单输出。 |

`inspect` 还能查询设备暴露的流体、FE、化学品等能力。ME 库存按其原始资源键显示；上面的物品工序按堆栈转移，包裹作为完整物品搬运。

序列库接受第四个数量参数，范围是 1 至 9223372036854775807。单次 put 的总量必须能放进装配器当前步骤；机器在第一步按请求总量确定自动并行倍率，内存卡可以分多刻送完。例如 `sq.put(m, "alpha", "ae2:printed_silicon", 4)` 一次请求投入四块硅板，`sq.take(m, "beta", "ifn:memory_card_1k", 2)` 依次取回两张单件成品。省略数量即为一。ME 每次样板派单仍订一件目标；批量工序可将中间件留在机器供后续订单取用，或用 `recover` 取回该单多出的缓冲实物。

## 工厂端口调度

独立作业可引入 `std/transfer`。例如，水电解机和净化工厂都拿到厂内地址后，可以从电解机的氧气输出面抽气，送至净化工厂的化学品输入面。先从 `devices` 查两台机器的地址，替换示例里的两个 IP；再从机器面配置查实际输出面与输入面，替换 `east` 和 `up`。

<ifn:CodeBlock label="LoomScript">

```js
import "std/transfer" as tx;
let separator = bind("ip:192.168.0.20").one();
let purifier = bind("ip:192.168.0.21").one();
let moved = tx.chemical(separator.output.side("east"), purifier.input.side("up"), "mekanism:oxygen", 1000);
```

</ifn:CodeBlock>

| 函数 | 数量单位 |
| --- | --- |
| `tx.item(来源, 目的, 注册名, 数量)` | 个 |
| `tx.fluid(来源, 目的, 注册名, 数量)` | mB |
| `tx.chemical(来源, 目的, 注册名, 数量)` | mB，使用 Applied Mekanistics 的存储适配 |
| `tx.energy(来源, 目的, 数量)` | FE，两个端点均须为设备面 |

四个函数的数量均可填 1 到 9223372036854775807。填最大值表示这一次尽量多搬，返回值仍是实际搬运量。普通脚本 IO、序列库、样板订单与同厂的 `tx` 作业共享内存卡当刻的物品、流体和化学品带宽。每 1K 已装内存每刻可搬 1 件物品或 1000 mB，混合搬运按实际用量累计。四张 256K 卡合计每刻可搬 1024 件物品，或 1024000 mB。空转和目的端拒收的数量不扣带宽。

能量按两端当次可供、可收的 FE 交付，使用能源仓时还受仓的剩余吞吐限制。龙之研究的 OP 端口可直接协商 64 位数量；只提供标准 NeoForge FE 接口的设备按该接口可表达的单次数量响应。

返回值是本次实际搬运量。来源为空或目的已满会返回 0，脚本可以继续调度其他设备。物品、流体和化学品可以用 `me` 表示主网库存。

## MPM 与包管理器

其他模组提供的设备工具和函数库由 [MPM](mpm.md) 登记。可用的包取决于当前整合包。
