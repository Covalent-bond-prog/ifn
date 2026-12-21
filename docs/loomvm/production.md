# LoomOS 1.0.1 工厂使用手册

## 第一次开机

工厂成型后接入 FE，给 A 槽插入已格式化的工厂磁盘，再装至少一张 1K 内存卡。板载 1 KiB RAM 与 2 CU/t 可以运行维护功能。正常启动需要至少 2 KiB，复杂程序建议从 16K 卡开始。B 槽可挂另一张盘，路径为 `/data`。首次由所有者在本地输入 `passwd`，在单独的密码提示中设置密码。

两块面板、域终端和 SSH 使用同一座工厂的进程表。`kernel` 显示启动阶段、累计 CU 和 K0 进程数。`READY` 表示内核完成自检。`meminfo` 显示占用，`compute` 显示本厂实际选中的算力来源。断开外部算力后，板载 CPU 仍能调度任务。

~~~text
kernel
check /os/lib/hello.ls
run /os/lib/hello.ls
ps
lsc /os/lib/hello.ls -o /bin/hello.exl
~~~

每条作业命令都返回一个 PID。输入 `ps 3` 查看 3 号作业的状态和最近输出，用命令实际返回的数字替换示例。等 `lsc` 显示 `DONE K0` 后，输入 `hello` 或 `run /bin/hello`。示例输出 `12`。`/os/bin` 的命令优先于 `/bin`，内置命令和 MPM 工具保留优先权。编译保存需要 root。编译失败或付费期间目标文件被改写时，保留磁盘上的现有版本。

| 入口 | 执行规则 |
| --- | --- |
| `run 文件.ls` | 在内存中按需生成 L100 指令，每条用户指令 2 CU。已执行的操作不会通过兼容解释器重跑 |
| `run 文件.exl` | 直接执行 U 镜像，每条用户指令 1 CU。加载、内核和设备另行计费 |
| `js 文件.js`、`sfm 文件.sfm` | `run` 也会识别后缀。解释器逐步付费，等待输入和定时器期间让出 CPU |
| `legacy 文件.ls` | 用兼容解释器运行依赖动态字段、闭包 RPC 等旧特性的脚本。`run` 在原生准入时遇到可兼容的 LS 语法会记录原因并尝试此路径。`check` 和 `lsc` 严格检查原生路径 |
| `run 文件.loom publish` | 交给持久化订单服务注册样板。`orders`、`recover`、`deliver` 和 `unpublish` 仍管理订单及缓冲区 |

每厂最多 8 个运行中作业，服务器合计最多 128 个。`top` 跟踪进程，`pause 3` 和 `resume 3` 控制调度，`send 3 start` 回答等待中的 `readLine()`，`kill 3` 结束进程。暂停前已受理的设备请求可完成一次。关闭终端后任务继续。卸载、失电、移除启动盘或重启会清理进程和未完成的规划。已提交的 AE2 合成须通过合成监视器核对。内存减小时优先保留能放下的老任务。

## 工业脚本

先输入 `devices`，从输出中取两只已联网容器的工厂内地址。把下面的两个地址改成实际地址，保存到 `/home/copper.ls`。以所有者身份用 `run /home/copper.ls` 试运行。频繁使用时可编译到 `/bin/copper.exl`。

~~~ls
const source = bind("ip:192.168.0.7").one().output;
const target = bind("ip:192.168.0.8").one().input;
const copper = "minecraft:copper_ingot";
wait(source.count(copper) >= 3, 1200);
io source to target with copper x 3 timeout 600;
return 0;
~~~

`bindAll("type:minecraft:barrel")` 按地址生成快照，支持 `for (const device of devices)`、`.count()`、`.length`、`.empty()` 和 `.at(0)`。每次设备访问都会复查当前总线。输入默认从上方，输出默认从下方。可追加 `.side("north").slot(0)`。`supply target with copper x 3` 从主 ME 取料，`craft copper x 3 timeout 2400` 启动一次计划、提交并等待交付。超时范围为 1 到 72000 游戏刻，默认 200。每次成功搬运会刷新无进展超时，合成超时覆盖规划和交付。

### 大数量订单

上面的 `io` 可以把 `x 3` 改成 `x amount`，并在语句前定义数量。例如先用 `const amount: u128 = 18446744073709551616;` 表示 2 的 64 次方。也可写成 `const amount = io.ubigint("18446744073709551616");`。支持的完整范围见[整数类型](languages.md#宽整数)。

`io`、`supply` 和 `craft` 要求最终数量大于零。每次搬运只扣减实际成功的数量。超过有符号 32 位上限的合成订单按可用 CPU 存储量估算分批，每批仍由 AE2 验证。已交付的批次和已搬运的物品在超时后保留。大整数不会增加硬件带宽或仓库容量。先用小订单核对端口，再提交大订单。

### 标准库

用 `import "std/ae2" as ae;` 导入。九个模块位于只读目录 `/os/lib/std`，不占 MPM 包编号。自举编译器可直接导入这些模块。游戏内 Java 种子编译器支持 `bind` 设备对象。自举编译器的 `io`、`supply` 和 `craft` 支持显式字符串端口和宽整数数量。

| 模块 | 用法 |
| --- | --- |
| `std/ae2` | `count(id)`、`has(id,n)` 查询 ME，`orders()` 查看订单。`craft(id,n)` 开始规划后反复调用 `poll()`，由它提交并返回 `PLANNING`、`CRAFTING` 或 `DONE`。空闲时返回 `IDLE` |
| `std/device` | `bind(selector)` 返回唯一 IP。`bindAll(selector)` 返回按行排列的 IP，用 `size`、`one`、`at` 读取。`name`、`type`、`online`、`cap`、`busy`、`done` 查询设备。`count`、`capacity`、`free` 接受端口文本 |
| `std/transfer` | `item(from,to,id,n)`、`fluid`、`chemical` 和 `energy(from,to,n)` 尝试一次，返回实际数量。化学品需要对应 ME 适配器。物品、流体和化学品共用卡吞吐，FE 由能源能力限流 |
| `std/sequence` | `faces`、`physical` 查询序列机。`put(m,face,id,n)` 与 `take(m,face,id,n)` 在主 ME 和指定逻辑面间搬运。默认 1 件，1200 刻无进展时超时 |
| `std/fs` | `read`、`exists`、`list`、`write` 操作工厂文本卷，写入需要 root。`/os` 和可执行镜像受写入限制 |
| `std/env`、`std/time` | `get("PATH")` 读取环境变量。`tick()` 和 `day()` 读取世界时间 |
| `std/process` | `pid`、`list`、`send(pid,text)`、`receive`、`sender`。邮箱最多 16 条消息，同时受分区一半和 4096 字节上限约束。空邮箱返回空串 |
| `std/net` | `listen(name)` 注册具名邮箱，`send(host,name,text)` 投递。`receive()` 和 `sender()` 读取消息和发送方。`request(host,service,method,path)` 调用只读服务 |

### JS 和 SFM

`.js` 适合按周期报告状态，`.sfm` 适合常驻搬运。两者支持的语法范围见[语言说明](languages.md)。下例生成可供 `httpd` 读取的页面。`mpm.call` 的调用结果是文本。

~~~js
while (true) {
    const tick = mpm.call("std/time.tick");
    const page = mpm.call("html.heading", "Tick " + tick);
    mpm.call("std/fs.write", "/home/index.html", page);
    sleep(200);
}
~~~

~~~sfm
EVERY 20 TICKS DO
    INPUT RETAIN 3 minecraft:copper_ingot FROM "192.168.0.7" BOTTOM SIDE SLOTS 0
    OUTPUT 1 TO "192.168.0.8" TOP SIDE
END
~~~

SFM 以物品为单位，支持已注册物品、唯一设备名、地址、选择器和 `me`。用 `OUTPUT 1 TO EACH a, b` 依次尝试两个目标。定时器错过周期时跳过积压。检查脚本只验证语法和物品名，运行时才会访问世界容器。

## 服务与权限

将 JS 示例存为 `/home/report.js`，执行下列命令。页面首次写入后即可请求。`enable` 设置下次启动的行为，`start` 立即启动，`disable` 取消自启，`stop` 立即停止。`restart` 重启服务，`remove` 停止并注销脚本服务，保留文件。

~~~text
service enable report /home/report.js
service start report
service start httpd
service list
request localhost httpd get /
~~~

路由器最多保存 8 条脚本注册，绑定机器、A 盘和所有者。重启后从文件开头运行，换盘会报告 `E_FACTORY_CHANGED`。服务脚本使用普通进程额度。网络、存储和 SSH 默认启用。`storage` 控制 B 盘及文件服务。停止 `network` 或 `sshd` 会断开 SSH 会话。

| 默认关闭的服务 | 支持的请求 |
| --- | --- |
| `httpd` | `get /` 返回 `/home/index.html`。也可以读取 `/home` 直属的简单文件名 HTML 页面 |
| `gitd` | `log /home`、`export /home` 读取本地历史和 fast-import 数据。先执行 `git.init /home` 和 `git.commit /home/report.js "report"` |
| `dfsd` | `list 192.168.0.9`、`read 192.168.0.9/report` 访问目标工厂连接的 DFS 原型控制器。文件仍保存在单个节点 |

这些请求只在游戏内路由。跨厂时，接收方需显式执行 `firewall allow <调用工厂UUID> httpd 1 get`。用 `firewall deny` 及相同参数撤回。具名邮箱的方法名是 `send`。本机与跨厂请求都受服务状态约束。仅在希望共享相应内容时启动服务，尤其注意 `gitd export` 包含历史版本。

## 验证入口

- `gradlew build` 运行 CPU、内核、编译器自举、解释器、Nano 补全、订单数量、翻译与 JAR 内容检查。
- `gradlew runLoomServer -PloomGameTest` 运行[正式工厂场景](../../src/loomGameTest/java/com/covalent/ifn/loom/ProductionChecks.java)及并发、MPM 测试。AE2 样板测试用预置玻璃模拟加工产出，验证订单、扣料和交付。FE 和流体测试使用分开的 NeoForge 能力容器。
- `gradlew runLoomGuestServer -PloomGuestGameTest` 在隔离测试世界验证自举镜像和工厂硬件。两个 GameTest 命令都可加 `-PloomMpmMods=build/optional-mods` 加载可选附属。
