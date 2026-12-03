# LoomScript（LS）规格 v1

当前游戏中的独立作业、类、虚拟地址、网络库和路由命令，见[LS 实机语法表](../src/main/resources/assets/ifn/ae2guide/loom/language.md)、[LoomOS 命令](../src/main/resources/assets/ifn/ae2guide/loom/os.md)及[双厂通信](../src/main/resources/assets/ifn/ae2guide/loom/network.md)。以下保留该版本设计稿的范围和示例。
> 适用：IFN 0.9+ / LoomOS 0.x。本文是实现契约，不是教程。
> 标记：**[沿用 v0.1]** 来自 `docs/design-v0.1.md`；**[设计]** 本文新增；**[开放]** 待李运昇拍板。冲突以 v0.1 为准；v0.1 没写的默认值均为 [设计]（正文只在关键判断处逐条标注）。

## 0 一页纸
| 问题 | 结论 | 来源 |
|---|---|---|
| 语法 | C 家族：`{}`、`//`、`;` 可省 | [沿用 v0.1] |
| 类型 | 静态、名义、`let` 局部推断 | [设计] |
| 循环 | 无 `while`；`for` 只遍历 `DeviceSet`（`bind`/`bindAll`） | [沿用 v0.1]，对象细化 [设计] |
| 错误 | 无异常；语句级失败整步重试 | [设计] |
| 函数 | 无重载/默认参/变参/闭包/一等值 | [设计] |
| struct | 带方法、无继承、引用语义 | [沿用 v0.1] |
| 内存 | 每 job 一个 arena；`alloc`/`free` + 带界索引，无指针算术 | [沿用 v0.1] |
| 模块 | 编译期解析、不内联、加载期哈希、运行期跳转 | [沿用 v0.1] |
| 权限 | 以调用者权限执行 | [沿用 v0.1] |
| 调度 | `--share`；建议协作式抢占 + 加权份额 | [开放] |

## 1 目标与定位
LoomScript 跑在集成工厂里，只服务机器编排：补料、取产物、等加工、发起合成、失败重试。三个入口共用语法与运行时：`/os/rc.loom`（root 开机脚本）、job 文件（`run` 启动，受调度）、shell（每行一条语句）。

设计约束与语言上的对应：

| 约束 | 体现 |
|---|---|
| 可静态检查 | 参数/返回/字段/方法名编译期定死；设备能力名对描述表校验 |
| 可计量 | 编译期算 `max_stack`，代码定长，堆按 job 计账 |
| 可中断 | 循环迭代、`wait` tick、阻塞 IO tick 都是让出点 |
| 有界 | 无 `while`；循环上界=设备数（≤256）；单步有 `timeout` |
| 小内存 | 2 KiB 卡能跑最小程序；无 GC、无 JIT |
| 权限不扩散 | 库以调用者身份执行，import 不授予能力 |

明确不做：继承、指针算术、字符串插值、异常、闭包、反射、动态 `eval`、线程、`goto`。每一条都会打破上表某个约束，不是"还没做"。

## 2 词法
### 2.1 源文件
UTF-8，LF/CRLF 都收；源文件上限 64 KiB（v0），NUL 拒绝。一个文件=一个模块，扩展名 `.loom`。标识符和关键字全 ASCII，字符串内容可任意 Unicode。
### 2.2 关键字
固定 14 个，不能作标识符：

| 组 | 关键字 |
|---|---|
| 声明 | `param` `let` `fn` `struct` `import` `step` |
| 控制 | `if` `else` `for` `return` |
| 值 | `true` `false` `null` |

上下文词不是关键字：`as`（import）、`with`/`x`（supply、io）、`to`（io）、`timeout`（step/域语句）、`retry`（step）。它们只在对应位置有特殊含义，仍可作变量名，但不建议。
### 2.3 标识符与字面量
标识符 `[A-Za-z_][A-Za-z0-9_]*`，≤64，区分大小写。内建类型名（`Int` `Float` `Bool` `String` `Device` `DeviceSet` `Port` `Network` `Buf` 及能力类型）保留。

| 字面量 | 写法 | 规则 |
|---|---|---|
| Int | `0` `42` `0x2A` | 64 位有符号；越界编译错 |
| Float | `1.0` `1.5e-3` | IEEE-754 double；小数点两边要有数字或带指数 |
| Bool | `true` `false` | 只有这两个 |
| String | `"iron"` | 双引号；转义只认 `\" \\ \n \t \r`；≤4096 字节 |
| null | `null` | 只赋给引用类型；解引用是程序级错误 |
| struct | `Counter { n: 0 }` | 字段全给、按名、不许重复 |

没有列表/map 字面量、没有字符串插值。列表从 `sides()` 这类内建方法拿。
### 2.4 注释与运算符
`//` 到行尾；`/* ... */` 不嵌套。运算符：`+ - * / %`、`== != < <= > >=`、`&& || !`、`=` 与 `+= -= *= /=`、`.` `,` `;` `:` `()` `[]` `{}`、`->`（只用于返回类型）。没有位运算、移位、三元 `?:`、自增自减、`**`。
### 2.5 分号与换行
`;` 可省。行尾即语句结束，除非：①圆括号/方括号深度>0；②行末是 `,` `.` `+` `-` `*` `/` `%` `&&` `||` `!` `=` `==` `!=` `<` `<=` `>` `>=` `:`；③下一行首 token 是 `else`。花括号不参与续行。二元运算符写行末，别写行首——`+` 开头的行不会接上一行，这是刻意的确定性规则。

## 3 语法
### 3.1 程序结构
```loom
import "std/factory" as f;          // 0..n
param press: String = "10.1.0.7";   // 0..n，job 入参
param target: Int = 16;

struct Counter { ... }              // 0..n
fn helper(x: Int) -> Int { ... }

step main retry 2 timeout 1200 {    // 1..n，入口
    ...
}
```

库文件只允许 `import`/`fn`/`struct`；出现 `param`/`step` 是 `E_LIB_ENTRY`。没有顶层可变状态，没有顶层 `let`——这是"库里不放可变全局"的实现 [设计]。`param` 默认值必须是编译期常量；没有默认值的 param 由 `run` 传入，缺了是 `E_PARAM`。
### 3.2 语句总表
| 语句 | 语法 | 作用 |
|---|---|---|
| let | `let name [: Type] = expr;` | 局部变量，必须初始化 |
| 赋值 | `lvalue = expr;`、`+=` 等 | 写局部/struct 字段/`Buf` 元素；设备字段只读 |
| if | `if (cond) { ... } else if (...) { ... } else { ... }` | 括号和花括号都必写 |
| for | `for d in setExpr { ... }` | 只遍历 `DeviceSet`；`d` 只读 |
| return | `return [expr];` | 非 void 必须所有路径返回 |
| print | `print expr [, expr]*;` | 多参数、空格分隔、补换行 |
| fail | `fail expr;` | 语句级失败，参数 String |
| io | `io <src> to <dst> with <item> x <count> [timeout <t>];` | 端口间搬物品 |
| supply | `supply <port> with <item> x <count> [timeout <t>];` | `io me to <port>` 的糖 |
| craft | `craft <item> x <count> [timeout <t>];` | 向 ME 合成并等结果进网络 |
| wait | `wait(<cond>, <timeout>);` | 每 tick 求值，超时失败 |
| step | `step name [retry N] [timeout T] { ... }` | 顶层入口声明，不是块内语句 |

`step` 在 v0.1 关键字表里，本文定为顶层声明，块内不能写 [设计]。`timeout` 单位游戏刻（20/s）。`retry N` = 首次之外再试 N 次，总尝试 N+1 次；省略 `retry` = 0，省略 `timeout` = 6000 tick（5 分钟），`timeout` 必须 >0。
### 3.3 变量与赋值
`let` 声明在最近花括号块，块结束失效。同块不许重名；嵌套可遮蔽，但被遮蔽的外层名字在该块不可访问。可赋值位置只有：局部变量、用户 struct 字段、`Buf` 元素。设备句柄字段不可见不可写，状态只能通过方法改变。`Int`/`Float` 不隐式互转（`1 + 1.0` 编译错）；`String` 的 `+` 只接 `String + String`。
### 3.4 if / for / return
条件必须 `Bool`，无真值判断，`if (1)` 编译错。没有 `break`/`continue`/`switch`；提前结束用 `if` 包住剩余部分或抽成函数 `return`。`for` 的集合必须是 `DeviceSet`（`bind`/`bindAll` 的结果或局部变量），进入时拍快照，循环中设备离线不改变迭代次数；对离线句柄调方法是 `E_DEVICE_OFFLINE`。非 void 函数/step 必须在所有可达路径 return；`for` 不算"一定执行"，所以 `for` 后仍要 return。
### 3.5 域语句
**`wait(cond, timeout)`**：进入立即求值一次，真则返回；否则每 tick 再求一次。`timeout` 必须 >0；超时 `E_TIMEOUT`（语句级）。谓词里不许出现 `io`/`supply`/`craft`/`fail`/`print`；可调 `fn`，但被调函数应只做查询——编译器只查当前函数体语句种类，跨函数不追，这是已知边界 [设计]。

**`supply`/`io`**：逐件搬运，搬一件一个原子操作，整条语句不原子。中途设备离线会留下"已搬一部分"，语句以 `E_DEVICE_OFFLINE` 失败；重试前必须先查数量（§8）。目标端口满时等（受 timeout），源端不够立即 `E_NO_ITEM`，不替你等 [设计]。

**`craft`**：提交 ME 合成，阻塞到物品进网络或超时。没样板 `E_NO_PATTERN`；材料不足停滞到 `timeout` 抛 `E_TIMEOUT`，但 **AE2 的合成 job 不会被取消**，可能在你离开后继续。重试应先 `me.count(item)` 再决定是否再 craft，别盲目重发 [设计]。

**`print`**：写进 job 的 8 KiB 环形输出缓冲；attached shell 实时显示，detached 溢出丢最旧并计数。`print` 用字面量形式输出 Int/Float/Bool/String，struct 打 `Type{...}`，设备打 `type@ip`，`null` 打 `null`。`fail`/崩溃转储带最后 32 行。**`fail`** 只产生语句级失败，消息上限 512 字节，超出截断并在 `dmesg` 记警告。
### 3.6 表达式与优先级
从高到低：

| 级 | 运算符 | 结合 | 说明 |
|---|---|---|---|
| 1 | `()` `[]` `.` | 左 | 调用、索引、成员/方法 |
| 2 | `!` `-`（一元） | 右 | `!` 只接 Bool |
| 3 | `*` `/` `%` | 左 | `%` 只接 Int；除零程序级错误 |
| 4 | `+` `-` | 左 | `+` 也拼 String，两边必须都是 String |
| 5 | `< <= > >=` | 左 | Int/Float/String（字典序） |
| 6 | `== !=` | 左 | 同类型或一侧 null；String 按内容比 |
| 7 | `&&` | 左 | 短路 |
| 8 | `\|\|` | 左 | 短路 |
| 9 | `=` 及复合 | 右 | 只作语句，不作表达式 |

没有三元运算符；需要条件值就写 `if`。括号可改优先级。函数实参、struct 字段都按书写顺序从左到右求值。
### 3.7 函数
```loom
fn clamp(x: Int, lo: Int, hi: Int) -> Int {
    if (x < lo) { return lo; }
    if (x > hi) { return hi; }
    return x;
}
```

参数和返回类型必须写；不写返回=void。无重载/默认参/变参/嵌套函数/函数值；函数名模块内唯一。允许递归，深度受栈限制，撞 guard 是程序级 `E_STACK_OVERFLOW`。函数可执行域语句（含 `io`/`wait`）；"查询函数"只是约定。调用点可在声明之前：整模块先编译再链接。
### 3.8 struct 与方法
struct 是引用类型（堆上，赋值复制引用），字段全公开可写；无构造器、无继承、无接口、无泛型（内建 `List<T>` 除外）。方法就是**首参为自身类型的函数**，声明在 struct 体内；`a.m(x)` 是 `m(a, x)` 的糖。这样不需要 `this`（v0.1 关键字表里也没有），方法体就是普通函数体 [设计]。

```loom
struct Counter {
    n: Int
    fn bump(c: Counter, by: Int) -> Int { c.n = c.n + by; return c.n; }
}
step main {
    let c = Counter { n: 0 };
    c.bump(2);
    print c.n;              // 2
}
```

规则：方法首参类型必须是所在 struct；调用实参数=声明参数-1；不对型编译错。字面量必须给全字段，按名匹配、按书写顺序求值。设备句柄是内建 struct，不能用户构造。
### 3.9 EBNF 摘要
```ebnf
program := { import } { param } { decl } { step } ;
import  := "import" STRING [ "as" IDENT ] ";" ;
param   := "param" IDENT ":" type [ "=" expr ] ";" ;
decl    := struct | fn ;
struct  := "struct" IDENT "{" { field } { fn } "}" ;
field   := IDENT ":" type ";" ;
fn      := "fn" IDENT "(" [ params ] ")" [ "->" type ] block ;
step    := "step" IDENT [ "retry" INT ] [ "timeout" INT ] block ;
params  := fnParam { "," fnParam } ;
fnParam := IDENT ":" type ;
block   := "{" { stmt } "}" ;
stmt    := let | assign | if | for | return | print | fail | io
         | supply | craft | wait | callStmt ;
let     := "let" IDENT [ ":" type ] "=" expr ";" ;
assign  := lvalue ( "=" | "+=" | "-=" | "*=" | "/=" ) expr ";" ;
if      := "if" "(" expr ")" block [ "else" ( if | block ) ] ;
for     := "for" IDENT "in" expr block ;
return  := "return" [ expr ] ";" ;
print   := "print" expr { "," expr } ";" ;
fail    := "fail" expr ";" ;
io      := "io" expr "to" expr "with" expr "x" expr [ "timeout" expr ] ";" ;
supply  := "supply" expr "with" expr "x" expr [ "timeout" expr ] ";" ;
craft   := "craft" expr "x" expr [ "timeout" expr ] ";" ;
wait    := "wait" "(" expr "," expr ")" ";" ;
callStmt:= IDENT { "." IDENT } "(" [ args ] ")" ";" ;
```

`lvalue`/`expr`/`type`/`args` 的产生式略；实现按 §3.6 的优先级做 Pratt 解析。EBNF 里的 `;` 按 §2.5 可省。`x`/`to`/`with` 词法是标识符，语法层按位置消费。

## 4 语义
### 4.1 作用域与生命周期
job 级：`param`，只读，整个 job 有效。模块级：只有 `fn`/`struct`，没有变量。块级：`let`，块结束不可见；`for` 循环变量属于循环体块。同块重名编译错；嵌套遮蔽允许，但同块内被遮蔽后不能再用外层名。堆对象在 job 结束整体回收，`Buf` 可提前 `free`；没有 GC。
### 4.2 类型：静态，理由是三条硬约束
结论：**静态、名义、`let` 局部推断，其余位置显式标注**。不是风格偏好：

1. **内存布局要可算**：代码定长要求编译期知道指令大小；栈帧大小要求知道每个局部多大；`max_stack` 要在启动前算出来。动态类型会让栈帧变长、堆分配点不可预测。
2. **设备方法名要对描述表校验**：`p.input.count(...)` 的 `input`/`count` 在编译期对所有已装描述表的 capabilities 并集检查；拼错在 `run` 就报，不是半夜机器卡住才发现。
3. **重试语义要可判定**：语句级失败整步重来，编译器要能证明每条语句有界、每个非 void 函数有返回。

代价：REPL 每行编译（毫秒级，可接受）；不能运行期拼表达式；不能鸭子类型。换来错误提前、内存可计量、调度可预测。

| 类型 | 含义 | 计账（字节，8 对齐） |
|---|---|---|
| `Int`/`Float` | 64 位有符号 / IEEE-754 double | 8 / 8 |
| `Bool` | true/false | 8 |
| `String` | 不可变 UTF-8 | 16 头 + 字节数，≤4096 |
| `Device`/`Port` | 设备句柄 / 端口视图 | 8 / 24 |
| `DeviceSet` | 设备集合快照 | 16 头 + 8×设备数 |
| `Buf` | 可读写字节缓冲 | 16 头 + 容量 |
| struct | 字段按声明顺序 | 8 头 + Σ字段 |
| `null` | 空引用 | 8 |

`Int` 溢出是程序级 `E_OVERFLOW`，不静默回绕。`Float` 按 IEEE-754，允许 NaN/Inf 传播；含 NaN 的比较（包括 `!=`）一律 false，脚本用 `x.isFinite()` 判断（Float 内建方法）。转换是显式方法：`Int.toFloat()`、`Float.toInt()`（向零截断，越界 `E_OVERFLOW`）、`String.toInt()`（解析失败 `E_PARSE`）。`String` 提供 `len()`/`contains()`/`startsWith()`；`List<T>` 只读，支持 `len()` 与 `[i]`（越界 `E_OOB`）。
### 4.3 求值顺序
语句按书写顺序；二元先左后右（`&&`/`||` 短路，右侧不求值）；函数实参从左到右；struct 字段按书写顺序；`wait` 谓词进入时一次、之后每 tick 一次，求值不占额外 tick。没有隐式并发：一个 job 内严格串行，并发只在 job 之间由调度器切。
### 4.4 错误模型
没有异常。三级，与 v0.1 §3.5 对齐：

| 级别 | 触发 | 对当前 job | 恢复 |
|---|---|---|---|
| 语句 | `fail`、`wait` 超时、设备离线、没物品、没样板、端口满、没频道、没电、没权限、磁盘满 | 当前 step 本次尝试失败，按 `step retry` 重试或挂起 | 重试/人工 |
| 程序 | 爆栈、堆耗尽、越界、除零、空引用、重复 free、模块哈希不符 | 该程序实例崩溃，job `failed` | 改脚本重跑 |
| 系统 | IO 积压过久（蓝屏）、内核错误、内存卡被拔 | 全厂停 | `reboot` |

语句级失败会**展开当前 step 的调用栈**，不会只跳过一条语句——这是 v0.1"该 job 本轮失败"的直接含义。重试粒度是 step，不是语句。
### 4.5 为什么没有 while
1. **可判定上界**：调度器要算 job 最坏占多少 tick；`while` 让这个数不可判定。`for` 上界是设备数≤256，乘循环体上界即可。
2. **写不出死循环**：工厂脚本死循环=整机假死，玩家只能拆方块；语言层堵掉比看门狗可靠。
3. **等待有专职语句**：`wait(cond, timeout)` 每 tick 让出、不占 CPU、超时必失败，比 `while (!cond) {}` 忙等好。
4. **抢占点固定**：循环迭代就是让出点，调度器不用在任意位置保存/恢复。

代价：表达不了"一直重试到成功"的无界循环；替代是 `step retry N`（有界）和递归（有栈上限）。长驻逻辑写成 job 由调度器反复启动，不在脚本里自旋。
### 4.6 for 为什么只能遍历 bind / bindAll
保证循环≤设备数（256），编译期可给上界；设备集合是工厂里唯一"天然有界、有意义"的集合；防止 `for i in 0..1000000` 绕过 §4.5；进入循环拍快照，重试行为可预测。代价：不能遍历字符串/列表/范围。需要逐槽位时用 `port.slot(i)` 配 `for` 遍历设备；固定次数用 `step retry` 或写死多条语句。`List<T>` 只用于查询结果的索引访问，不能 `for`。
### 4.7 内存与分配
每 job 启动时从 LoomOS 拿一个分区：代码段（定长）+ 栈（向上）+ 堆（向下），见 `loomos-v1.md` §4。代码段含字节码、常量池、字符串字面量，只读、不重复计费。栈帧调用时压入；编译器给 `max_stack`，运行时不动态扩栈。堆是 job 私有 arena：String 拼接、struct 字面量、`DeviceSet`、`Buf` 都从这里分配，job 结束整体回收，无 GC。

`alloc(n: Int) -> Buf` / `free(b: Buf)` 是 v0.1 指定的原始内存出口 [沿用 v0.1]：`Buf` 只能 `b.get(i) -> Int`（0..255）/`b.set(i, v: Int)`，`b.len()` 返回字节数，索引 0..len-1，越界程序级 `E_OOB`；没有指针类型、`&`、`p+1`、强制转换。`free` 后再用是 `E_BAD_FREE`（generation 标记检测）[设计]。堆耗尽=程序级 `E_ENOMEM`，只崩这个 job。
### 4.8 确定性与可重入
交互内核通过显式调用 `time.date()` 读取 UTC 日期，`time.tick()` 和 `time.day()` 读取游戏时钟。依赖这些输入的脚本应在作业开始时记录所取的值。详细接口见 [运行时补充](loom-runtime-extension-v1.md)。但设备状态是外部的（箱子会变、机器会断料），所以 **step 必须可重入**：先查再动、按差值补料、失败重试不重复计数。§8 的例子都按这个规矩写。

## 5 设备句柄
### 5.1 描述表 → 句柄
描述表是数据包 JSON（v0.1 §2.3），LoomScript 消费五个字段：

| 字段 | LoomScript 侧 |
|---|---|
| `match` | 不可见。运行时决定"线缆碰到的方块是不是设备、是哪种" |
| `capabilities` | 生成能力属性与方法；属性访问做运行期能力检查 |
| `sides` | `sides()` 返回可接线面；`Port.side(name)` 把端口限制到某个面 |
| `process_ticks` | `processTicks()` 返回标称加工刻数，`wait` 的常用 timeout 基准 |
| `state_reader` | 生成 `stateInt`/`stateFloat`/`stateBool`/`stateString` 四个按 key 读的方法 |

描述表在服务器启动时加载；`bind` 返回的句柄带类型和 IP。认不出的设备仍是句柄，类型 `UNKNOWN`，只有通用方法；访问能力属性 `E_NO_CAP`，不猜。
### 5.2 能力 → 方法映射
通用方法（所有句柄）：`online() -> Bool`、`name() -> String`、`type() -> String`（如 `ifn:press`，认不出为 `UNKNOWN`）、`ip() -> String`（无 IP 为 `""`）、`cap(name) -> Bool`、`processTicks() -> Int`（无字段为 0）、`sides() -> List<String>`、`stateInt/Float/Bool/String(key)`（key 不存在或类型不符 `E_STATE`）。

| 能力 | 属性 | 方法 |
|---|---|---|
| `item_input` | `.input -> ItemInput` | `count(item)` `capacity()` `free()` `slot(i)` `side(name)` |
| `item_output` | `.output -> ItemOutput` | 同上 |
| `process` | `.process -> Process` | `busy()` `progress()`（0..1000） `done()` `start()` `recipe()` |

`start()` 在已在加工时 `E_BUSY`；`done()` 只在"有产物可拿"时为真，不等同于"不忙"。能力属性访问（如 `p.input`）在设备没有该能力时抛 `E_NO_CAP`，不返回 null——这样 `p.input.count(...)` 不会变成空引用崩溃，错误也更准确 [设计]。

`me` 是内建只读常量，类型 `Network`，代表本厂 ME 网络：`me.count(item) -> Int` 查库存，`me.has(item, n) -> Bool` 查够不够；`io ... to me` 把物品存回网络，`supply` 从 `me` 取。`me` 不能赋值、不能当 `Device` 传。
### 5.3 bind / bindAll
两者都返回 `DeviceSet`（进入循环时拍快照）：`bind(selector)` 取子集；`bindAll()` 取全厂，也接受一个选择器，等价于 `bind`，两个名字只为读起来顺。

| 选择器 | 含义 |
|---|---|
| `"*"` | 全部 |
| `"type:ifn:press"` | 描述表 id 精确匹配 |
| `"cap:item_input"` | 具备某能力 |
| `"ip:10.1.0.7"` | 精确 IP |
| `"name:Press A"` | 精确名字 |

前缀不认识 → `E_SELECTOR`；匹配为空不报错。`DeviceSet` 方法：`one()`（恰好一个，否则 `E_NO_DEVICE`/`E_AMBIGUOUS`）、`count()`、`empty()`、`at(i)`。顺序固定：有 IP 的按 IPv4 数值升序，无 IP 的按 UUID 排最后，保证同一状态迭代顺序可复现。

```loom
let p = bind("ip:" + addr).one();
for d in bindAll("cap:process") {
    if (d.online() && !d.process.busy()) { d.process.start(); }
}
```
### 5.4 端口、面、UNKNOWN
`Port` 是"某设备某能力"的视图，可继续收窄：`p.input.slot(0)`、`p.input.side("up")`、链式都合法，重复收窄以最后一次为准。面不在 `sides` 里 → `E_NO_SUCH_SIDE`；槽号越界 → `E_OOB`。`Port` 传给 `supply`/`io` 时按收窄后的范围操作。

`UNKNOWN` 句柄只保证通用方法；`type()` 返回 `"UNKNOWN"`，`bindAll("type:...")` 永远选不中。离线句柄仍可被 `bind` 选中；`online()` false，除 `online()`/`name()`/`type()`/`ip()`/`cap()`/`processTicks()`/`sides()` 外的方法 `E_DEVICE_OFFLINE`。在线状态可能一次 step 内变化，别缓存 `online()` 结果跨语句用，重试时重新 bind。

## 6 模块与库
### 6.1 import
```loom
import "std/factory" as f;       // 标准库
import "lib/feeder" as feeder;   // 相对当前文件
import "/os/lib/util" as util;   // 绝对路径（卷根）
```

路径字符串；省略 `.loom` 自动补；相对路径相对**当前文件所在目录**。`as` 可省，默认取文件名（去目录与扩展名），必须是合法标识符；重名编译错。只导入顶层 `fn`/`struct`，用 `alias.name` 访问；没有通配/选择性导入。循环 import 是 `E_IMPORT_CYCLE`；缺失是 `E_IMPORT_MISSING`。导入时以**调用者身份**检查读权限，guest 读不到的库不能 import。
### 6.2 编译期解析、链接不内联
编译 `run` 目标时递归解析整张 import 图，给每个模块分配模块号，把外部符号解析成 `(module, symbol)`。每个模块编译成独立代码段；调用点是 `CALLX module, index`，**不把被调函数复制进调用者**。理由：代码段定长、哈希按模块算、更新一个库不必重编所有调用者、崩溃栈能报模块名。符号表、代码段长度、`max_stack`、常量池写进模块头 manifest；链接器只做符号绑定，不搬代码。
### 6.3 加载期哈希
manifest 记录本模块源码 SHA-256，以及每个依赖的 `(path, hash)`。`run` 先按 manifest 取内存编译缓存：没有缓存就编译；有缓存且目标和依赖的哈希全部对上才复用，任何一个源文件变了 → `E_STALE`，拒绝运行，提示 `run --recompile`。`--recompile` 是显式动作，重编整张图并接受当前文件；要求调用者对每个变更文件有写权限（root 不限）。加载每个模块前再重算一次哈希，防止编译后到加载前被换 → `E_HASH`，dmesg 打印期望/实际。`deps <path>` 打印整张图、每个模块哈希与加载状态，不执行。
### 6.4 运行期跳转与调用栈
`CALLX` 压入新栈帧，帧头记录 `(module, function, pc)`；返回弹帧。栈回溯按帧头走，`dmesg`/crash dump 里的 `module:function:pc` 就是它。没有函数指针、没有虚表、没有动态派发；struct 方法编译期绑到具体函数。
### 6.5 权限：以调用者权限执行
每个 job 有身份：`root`（机器所有者）或 `guest:<player>`；`rc.loom` 固定 root。import 不改变身份；库代码里每条特权操作都按**当前 job 身份**检查，不按库文件所有者。例：root 写了一个会写 `/os` 的库，guest 的 job import 并调用，写操作仍 `E_PERM`；反过来 guest 写的库被 root 的 job 调用，就拥有 root 权限——所以 `run` 来路不明的脚本等于把 root 交给它，shell 在 `run` 前要打印脚本所有者并要求确认（`--yes` 跳过）[设计]。设备访问也按 job 身份：guest 只能操作其身份允许的设备和路径（见 `loomos-v1.md` §7）。
### 6.6 库更新 [开放]
v0.1 §6.8 未定。三个选项与代价：

| 选项 | 行为 | 代价 |
|---|---|---|
| 拒绝（建议默认） | 哈希不符即拒绝；更新走 `run --recompile`（需写权限）或重发 `/os` | 安全、可复现；升级麻烦 |
| 接受 | 哈希不符重编并继续 | 方便；等于运行期换代码，审计困难 |
| 混合 | 只允许 `machine.json` 登记的可信库更新 | 折中；多一套信任名单要维护 |

建议：**默认拒绝 + 显式 `run --recompile`**（对变更文件有写权限即可）。代价是库作者改完要让玩家重跑一次并确认；换来"跑起来的代码=编译时哈希过的代码"这条不变量。

## 7 调度
### 7.1 job 与 --share
job = 文件 + step + 一组 param + 所有者 + 份额。`--share N`：1..100，默认 10，是相对权重不是绝对配额；份额 30/10 的两个 job，IO 和 CPU 分配比约 3:1。份额账在 `sched`：每次分配记 `used`，按 `used/share` 算欠账，欠账高的先让出。份额不会让 job 崩溃，只会让它等。`ps` 显示 `SHARE`/`DEBT`/`STATE`；`bw` 显示每个 IP 的 avg/peak/占池比。
### 7.2 抢占 vs 排队 [开放]
| 方案 | 行为 | 优点 | 代价 |
|---|---|---|---|
| 严格排队 | 一个 job 跑完/阻塞才换下一个 | 实现最简单，状态最少 | 队头阻塞；慢 `craft` 卡住全厂 |
| 高优先级抢占 | 高优先级在语句边界抢占 | 紧急 job 响应快 | 低优先级饿死；优先级谁定 |
| 加权协作抢占（建议） | 按 `--share` 欠账，在让出点切换 | 公平、可计量、不中断设备操作 | 调度器复杂度中等；要维护欠账与让出点 |

建议第三种。边界：**只在语句边界/循环迭代/`wait` tick/阻塞 IO tick 抢占，绝不在一次设备事务中间抢占**。设备操作没有回滚，切走再切回可能重复执行半条语句；语句级原子性由"要么没开始、要么在让出点"保证。代价是单条长语句（一次搬 64 个）让出较晚，所以 `io`/`supply` 内部按件让出。
### 7.3 时间片与让出点
默认时间片 50 tick；欠账到阈值就在下一个让出点切换。让出点：每条语句边界、`for` 每次迭代、`wait` 每 tick、`io`/`supply`/`craft` 每件/每 tick、`print` 之后。单条语句不能无限执行：`wait`/`io`/`supply`/`craft` 都有 timeout，`for` 上界 256。被抢占的 job 保留栈、堆、设备预留；预留计入 IO/能量账，不因暂停释放；job 被 kill 时统一释放。
### 7.4 重试与幂等
`step retry N` 只重试语句级失败；程序级不重试（改脚本再跑）；系统级等 `reboot`。退避：第 k 次重试前等 `min(20*k, 200)` tick，期间状态 `RETRY_WAIT`，不占 CPU。重开（世界保存/宕机）从 job 表重来：从 step 开头，不从中断语句继续，所以 step 必须幂等；`run` 的默认 `on_boot` 策略见 `loomos-v1.md` §5.1。

## 8 完整示例
### 8.1 给压印机补料
```loom
// feeder.loom — 按差值补料，可重入
param press: String = "10.1.0.7";
param item: String = "minecraft:iron_ingot";
param target: Int = 16;

step main retry 2 timeout 1200 {
    let p = bind("ip:" + press).one();
    if (!p.online()) { fail "press offline: " + press; }
    let have = p.input.count(item);
    let need = target - have;
    if (need <= 0) { print "stock ok", have; return; }
    supply p.input with item x need timeout 200;
    print "supplied", need, "to", p.name();
}
```

要点：先 `count` 再 `supply`，重试不会补多；`need` 可能为负，用 `if` 挡掉；`bind(...).one()` 在设备缺失时 `E_NO_DEVICE`，整步重试，不会空引用。
### 8.2 等合成、加工、回收，失败重试
```loom
// gear.loom — 缺料先合成，再上机，最后把产物收回网络
param gear: String = "ifn:gear";
param batch: Int = 4;

step main retry 3 timeout 2400 {
    let stock = me.count(gear);
    if (stock < batch) { craft gear x (batch - stock) timeout 600; }

    let p = bind("type:ifn:assembler").one();
    if (p.process.busy()) { wait(!p.process.busy(), 400); }

    supply p.input with gear x batch timeout 200;
    p.process.start();
    wait(p.process.done(), p.processTicks() * 2 + 100);

    io p.output to me with gear x batch timeout 200;
    print "batch done", batch;
}
```

要点：`craft` 只补差额，重试不会重复下单；`wait` 的 timeout 用 `processTicks()` 两倍再加 100，给设备留余量；`done()` 为真才取货。`craft` 超时后 AE2 合成可能继续，所以下次尝试先 `me.count`，这是幂等的关键。

## 9 实现分期
| 阶段 | 范围 | 验收 |
|---|---|---|
| v0 最小内核 | 词法/语法/静态检查；树遍历解释器；`Int` `Float` `Bool` `String`；`let`/赋值/`if`/`for`/`return`/`print`/`fail`；`fn`、struct（含方法）；`bind`/`bindAll`；`input`/`output`/`process` 能力；`io`/`supply`/`craft`/`wait`；单文件无 import；单 job 串行；内存按简单上限记账 | 8.1/8.2 在开发世界跑通；错误码分类正确；任意脚本不崩服务端；单条语句耗时有上界 |
| v0.5 | import/链接器/哈希校验；`DeviceSet` 选择器；`state_reader`；多 job FIFO；`--share` 的欠账记账（先不做抢占）；`deps` | 两 job 并发跑；改库文件后哈希不符被拒；`deps` 打出完整图 |
| v1 | 字节码编译器（代码定长、`max_stack`）；LoomOS 内存分区对接；协作抢占调度；`alloc`/`free` + `Buf`；完整标准库；`record` 生成的脚本可回放 | 2 KiB 卡跑最小 job；抢占下两 job 都前进；爆栈/堆耗尽只死一个 job |
| v1.1 | 常量折叠/死代码、更多能力、`Float` 数学库、性能剖析 | 典型 job tick 占用降 30%；回归全绿 |

不做：JIT、GC、LoomScript 内线程、协程、异常、反射、动态链接。每一条都会把"代码定长/可计量/可中断"打破一条。

## 10 开放问题与建议
| 问题 | 建议 | 代价 |
|---|---|---|
| 静态 vs 动态类型 | 静态（本文） | REPL 每行编译；不能运行期拼表达式 |
| 抢占 vs 排队 | 加权协作抢占（§7.2） | 调度器复杂；要维护欠账与让出点 |
| 库更新 | 默认拒绝 + 显式 `run --recompile`（§6.6） | 升级要重跑并确认；换来运行代码可审计 |
| `craft` 阻塞语义 | 保持阻塞 + timeout（§3.5） | 一个 job 不能同时 craft 和干别的；并行就开两个 job |
| `for` 无 break | 保持 | 循环体要用 `if` 包，代码略啰嗦 |
| `alloc`/`free` 是否 v0 就要 | v1 再上；v0 只做 arena | v0 少一个逃逸口；需要裸内存的库要等 |
| Int 溢出检查 | 检查（§4.2） | 每次算术多一个分支；换来不静默回绕 |

三条最需要拍板：**调度语义（§7.2）**、**库更新策略（§6.6）**、**`craft` 是否阻塞（§3.5）**。前两条定架构，第三条定脚本写法。
