# L100 实验用批处理协议

标准输入和输出各一行一条，ASCII 空格分隔，输出后刷新。所有十进制整数无分隔符，寄存器为 16 个有符号 i64，以逗号连接。代码和内存均为按地址递增的连续小写十六进制。调用者先用参考装载器解码 LVM1，后端只接收已解码的只读代码。每次输入一个完整请求，从初态重新开始。输入仅供本地测试工具使用。

## 单上下文

~~~text
cpu MODE CODE REGS GRANTS
stop:detail:spent:pc:regs:ram ...
~~~

MODE 为 U 或 K，PC 从 0 开始，程序不为空，长度为 4 的倍数。全量 REGS 覆盖初始寄存器，r0 仍恒零。U 数据窗口 [640,896)，K 窗口 [128,640)，全零。GRANTS 是逗号分隔的 CU 额度列表，每个 0…256。每次返回一个按冒号分隔的快照，依次以空格分隔。spent 为本批实际尝试数。stop 为 budget、svc、yield、run、wait、host 或六种大写故障名，detail 仅在 svc 或 host 时取无符号调用号，其余为 0。遇到第一个非 budget 就结束整行，系统指令作为事件交给调用者。

## 整机

~~~text
vm KCODE UCODE TICKS
mode:spent:irq:sleep:quantum:state:kpc:kregs:kram:upc:uregs:uram:pending:log ...
~~~

初态同 [boot.json](../../docs/loomvm/boot.json)，K、U 入口均为 0，预置一个句柄 1 的任务，无初始中断。TICKS 是逗号分隔的 `CPU额度/注入IRQ/设备额度[/撤销]`，每组一个在线刻，从 0 开始。额度由测试驱动指定，允许加速重放。板载场景每刻合计最多 2 CU。主板查询固定返回 2048 B RAM、1 卡 I/O、2 板载 CU、0 外部 CU。控制台仅接受严格 UTF-8。

1. 撤销默认为 0。填 1 即撤销仍存活的 U 并置 TASK。若正在运行 U，先向 K 返回 UNAVAILABLE(1)。随后处理闹钟到期和外部注入的边沿位 `1 | 4 | 8`。COMPLETION 由回执决定。
2. 设备每获 1 CU，按票号升序轮转到下一个未付满的请求，抵达末尾后回绕，跨刻保留位置。SUBMIT 的请求从下一刻才有资格收款。每张票付满 4 CU 时立即完成。
3. 先处理唤醒或 U 抢占，再按 CPU 额度运行。ARM 相对本刻。顺序回放中每批立即提交，事件只能在刻边界进入，无并发世界写入。

每刻输出一份快照。mode 为 K、U 或内核故障名，发生 K 故障时保留诊断现场并结束本行。spent 仅统计 CPU 指令尝试。sleep 为 0 或 1，quantum 仅在 U 中非零。state 为 NEXT 的任务状态 0…3。已 DROP 或撤销的 U 输出 `0:-:-` 代替 upc:uregs:uram。pending 为未消费的票数，log 为控制台各条原始字节 hex 以逗号连接，空为 `-`。U 出错时按规范回 K。除非 K 故障，即使在睡眠中也要为所有输入刻生成快照。

## 核心吞吐

~~~text
bench CODE MACHINES THREADS ROUNDS GRANT
nanoseconds spent digest
~~~

创建 MACHINES 个全零的 U 上下文，r15=896。每个工作线程负责同样多的独立机器。先准备上下文、就绪屏障与工作线程，在统一放行前开始计时，全部循环完成即停止计时。每个线程外层 ROUNDS 轮，内层按顺序为自己负责的每台机器执行 GRANT 次尝试（1…256），只接受 budget。保持各机状态跨轮连续。线程创建、上下文装载、校验和与序列化在计时之外。单线程可直接在当前线程计时。以同一个 CPU 热循环运行所有命令，不特判测试程序。

spent 累加全部实际尝试数。每台机器取 PC、r0…r15、全部数据字节（无符号）依次累加到初值为 0 的摘要中，每一步 `h = h × 31 + value`，按 i64 回绕。将各机摘要相加，按有符号 i64 输出 digest。
