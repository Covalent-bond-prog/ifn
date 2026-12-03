---
navigation:
  title: 能源仓与共享存电
  icon: ifn:energy_input_hatch
  parent: ifn:index.md
  position: 16
---

# 能源仓与共享存电

先按[控制器分层图](controller.md)装上输入仓与输出仓。两仓与控制器共用一份存电；内存、已装磁盘、转发槽和控制器运行都计入静默耗电。

- 将可抽取能量的电源贴在输入仓上，检查该面的能量配置。输入仓主动取电，传输受仓等级和电源可提供的速率限制。
- 在 LoomShell 输入 `power` 查看工厂的供电状态。将可接收 FE 的机器放到输出仓东侧，执行 `power output on`，再执行 `power send east 1000`。返回的 FE 是实际送出的数量。
- 默认优先使用外部可用供电，较低的输入或输出能力限制吞吐。外部持续缺电约五秒后切回储备。执行 `power reserve-first on` 可优先消耗工厂储备，`power reserve-first off` 恢复默认顺序。
- 停止输出用 `power output off`。查不到输出时，检查是否启用、接收端面向哪边、是否已满，以及静默运行后剩余的电量。
