---
navigation:
  title: 闪电处理车间
  icon: ifn:lightning_processing_controller
  parent: ifn:index.md
  position: 20
item_ids:
  - ifn:lightning_processing_controller
  - ifn:sequence_lightning
---

# 闪电处理车间

## 搭建与隔音

先给弱电室插满三张范围卡。构造单元的 `lightning` 图纸占 **20×28×16**，含地板和顶盖。内层屏蔽墙，外层高强度墙。净空为 16×24×14。总控紧邻内墙，里面至少放一个工位。用屏蔽墙、机灯或冷排封顶。通电后每隔约 4 至 7 秒会传来雷声。

`lightning_quiet` 占 **22×30×17**。外加一整圈隔音墙和一层隔音顶，外门关好才能隔音。开门或破损只影响隔音。两版都带四座工位、一个能源接收器和一个 ME 驱动器。把闪电存储元件放入后墙闪电标志下方的驱动器，给接收器供电，并把车间线缆接到工厂总线。用各工位的 IP 投料。

## 按批结算

[过载矩阵](overload_matrix.md)和工位都能做下列四种 `lightning` 配方。工位拒收普通序列配方和矩阵独占的 `overload` 配方。每个工位有 36 个逻辑面，最多并行 16 份。每步扣 **2 个高压闪电**，组装另扣 **6 个**，每份独立有 **25%** 概率再得到一份完整主产物。拿完保证产量后，用 `sq.available` 查询额外产量。

下面的独立 LS 脚本投一份电路板配方。把地址换成在线工位的 IP，主网准备好材料，厂内网准备好 10 个高压闪电。

```
import "std/sequence" as sq;
let m = bind("ip:192.168.0.23").one();
sq.put(m, 1, "ae2lt:unoverloaded_circuit_board", 1);
sq.put(m, 9, "ae2lt:overload_crystal_dust", 1);
sq.take(m, 36, "ae2lt:overload_circuit_board", 2);
let extra = sq.available(m, 36);
if (extra > 0) {
    sq.take(m, 36, "ae2lt:overload_circuit_board", extra);
}
```

## 闪电工艺

<Recipe id="ifn:sequence/lightning_circuit" />

<Recipe id="ifn:sequence/lightning_processor" />

<Recipe id="ifn:sequence/lightning_cell" />

<Recipe id="ifn:sequence/lightning_singularity" />

## 总控与工位

<RecipesFor id="ifn:lightning_processing_controller" />

<RecipesFor id="ifn:sequence_lightning" />
