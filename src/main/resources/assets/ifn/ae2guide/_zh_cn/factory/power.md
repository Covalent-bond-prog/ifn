---
navigation:
  title: 能源仓与共享存电
  icon: ifn:energy_input_hatch
  parent: ifn:index.md
  position: 16
item_ids:
  - ifn:energy_input_hatch
  - ifn:energy_input_hatch_l4
  - ifn:energy_input_hatch_l6
  - ifn:energy_input_hatch_l8
  - ifn:energy_input_hatch_l10
  - ifn:energy_input_hatch_max
  - ifn:energy_output_hatch
  - ifn:energy_output_hatch_l4
  - ifn:energy_output_hatch_l6
  - ifn:energy_output_hatch_l8
  - ifn:energy_output_hatch_l10
  - ifn:energy_output_hatch_max
---

# 能源仓与共享存电

[控制器](controller.md)的两个仓位都接在同一份储能上。输入仓负责取电，输出仓让其他设备按需取电。两仓的等级共同决定工厂能存多少电。打开 LoomShell 输入 `power`，第一项是当前存电和容量，`idle` 是每游戏刻的静默耗电。即使没有脚本运行，控制器、内存、已插入的磁盘和已占用的转发槽也会耗电。

## 给工厂供电

把能量源贴在输入仓外侧，在电源的面配置中允许从相接的一面输出。输入仓会主动抽取能量。若储量一直为零，先检查这一面是否真的有能量可抽，再比较每刻供给与 `idle`。升级输入仓只能提高仓的取电上限，电源本身仍要跟得上。

## 从输出仓取电

由 root 输入 `power output on` 开放输出。相邻设备可以主动取电，也可以用 `power send <方向> <FE数量>` 请求仓向该侧发送一次。方向从输出仓往接收设备看，发往东边就填 `east`。回显是接收端实际收下的 FE。若为零，检查输出是否开启、接收面是否允许输入、对方是否还有空间。用 `power output off` 关闭输出。

默认优先使用输入仓当刻能取得的外部电力。如果输入仓比输出仓慢，外供速度就受输入仓限制。外部连续 100 游戏刻供不上电后，输出才切换到工厂储备，所以短暂停电时可能有存电却暂时送不出电。要直接动用储备，输入 `power reserve-first on`；用 `power reserve-first off` 恢复外供优先。

## L2 能源仓的配方

<RecipesFor id="ifn:energy_input_hatch" />

<RecipesFor id="ifn:energy_output_hatch" />
