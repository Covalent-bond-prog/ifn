---
navigation:
  title: 车间
  icon: ifn:network_room_controller
  parent: ifn:index.md
  position: 19
item_ids:
  - ifn:compute_column
  - ifn:projector
  - ifn:projector_frame
  - ifn:display_panel
  - ifn:display_hub
  - ifn:workshop_builder
  - ifn:workshop_floor
  - ifn:soundproof_wall
  - ifn:reinforced_wall
  - ifn:cleanroom_wall
  - ifn:pressure_wall
  - ifn:sealed_pressure_wall
  - ifn:heatproof_wall
  - ifn:shielded_wall
  - ifn:rack
  - ifn:workshop_light
  - ifn:workshop_strip_light
  - ifn:workshop_grid_light
  - ifn:workshop_ring_light
  - ifn:workshop_ray_light
  - ifn:radiator
  - ifn:shielded_door
  - ifn:glass_door
  - ifn:sealed_door
  - ifn:rack_switch_p1200
  - ifn:rack_switch_p1500
  - ifn:rack_switch_p1900
  - ifn:rack_switch_h600
  - ifn:rack_switch_h900p
  - ifn:network_room_controller
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# 车间

先在已成型的[工厂地板](floor.md)上划出一片矩形区域，把区域内的地板全部换成车间地板，**墙脚下也要换**。从地板上方第一层开始，沿四边连续砌墙，四角补齐。每层墙至少两格高，相邻墙层之间不留空隙。结构每 20 游戏刻复查一次。右击总控查看状态。工厂供电、LoomOS 及 ME 上行正常时才能对外发布样板。

序列装配车间占地 **16×8** 或 **8×16** 时，外高必须为 **8** 格。两种模拟车间占地 **32×32** 时，外高必须为 **32** 格。尺寸包含地板、所有墙层和吊顶。将各圈墙一直砌到顶，再用最内层的墙材、车间机灯或集成冷排封住中央。这几种基础车间采用其他占地时仍可敞顶。闪电、石化和潘多拉车间必须按各自图纸封顶。高厅的显示设备可以装到顶下，普通设备和总控仍受工厂范围卡的高度限制。

## 弱电室

<BlockImage id="ifn:network_room_controller" scale="3" />

用一圈屏蔽车间墙壁围出房间。至少放一个弱电集成总控装置，紧贴内墙或地板。一个简单的 5×5 房间用 25 块车间地板和 32 块屏蔽墙，留下 3×3 的内部空间。

右击总控打开弱电面板。用箭头翻页查看设备名、厂内 IP 和联网状态。把无线范围升级卡插入左上角的三个槽位。整厂采用同一台总控所装的最高张数。先插卡，再扩地板。拔卡后地板超限会使工厂解体，装回卡片后可以恢复。

| 卡数 | 最大地板 | 地板上方高度 |
| --- | --- | --- |
| 0 | 32×32 | 8 |
| 1 | 48×48 | 9 |
| 2 | 80×80 | 10 |
| 3 | 96×96 | 16 |

每台位于有效弱电室内的交换机使工厂路由器的基础转发槽翻倍。全厂上限为 4,200,000,000 个槽位。这个数字是路由容量，实际设备还要满足[布线、频道和地址](lan.md)要求。

## 机柜与车间门

机柜每格 8U，底部为 U1。用交换机右击正面选定的层位，安装时占用连续 2U。上方放不下时会尝试紧邻的下方。空手右击任一半即可取回，蹲下空手右击查看状态。两格高的机柜可以装八台交换机。普通设备方块可作为 1U 设备放入，弱电室仅给交换机供电。独立的 ME 交换机也可以继续放在室内，或装入机柜占 2U。

工厂供电、弱电室成型时，机柜交换机参与翻倍，最后再加上它们的电口总数，每个电口增加一个路由槽，仍受全厂上限约束。光口和交换速度预留给星空工艺。

| 型号 | 电口 | 光口 | 交换速度 |
| --- | --- | --- | --- |
| IFN P1200 | 8 | 2 | 24 Gbps |
| IFN P1500 | 16 | 4 | 48 Gbps |
| IFN P1900 | 24 | 4 | 128 Gbps |
| IFN H600 | 6 | 6 | 240 Gbps |
| IFN H900P | 12 | 8 | 480 Gbps |

玻璃门通用，屏蔽门用于屏蔽墙，密封门适配耐压、耐压密封和超净墙。门朝向应垂直于墙面。并排放置同种门，合页朝外，右击或用红石即可联动。玩家穿过后，门口连续空出约 0.6 秒，门会自动合拢。两扇门共用通行时间，红石持续供电时保持开启。只开门而无人通过时可以保持敞开。开门仍保留车间判定。同种墙壁相邻时自动连成整面。

## 吊顶机灯与集成冷排

<Row>
  <ItemImage id="ifn:workshop_light" scale="2" />
  <ItemImage id="ifn:workshop_strip_light" scale="2" />
  <ItemImage id="ifn:workshop_grid_light" scale="2" />
  <ItemImage id="ifn:workshop_ring_light" scale="2" />
  <ItemImage id="ifn:workshop_ray_light" scale="2" />
  <ItemImage id="ifn:radiator" scale="2" />
</Row>

吊顶机灯提供 15 级光照，可成排嵌入或悬挂。先合成漫射平板，再用切石机改成双管、格栅或环形。三种款式都能用切石机还原成漫射平板，每次一盏换一盏。

用一盏漫射平板、两枚紫水晶碎片和一块石英玻璃合成紫光射线灯。紫色光束从灯底垂直射下，最远 16 格，在遇到的第一个实体表面留下紫色光斑。周围方块仍使用原版的无色光照。

五款机灯和集成冷排都已注册为车间吊顶设备。需要封顶的车间可用规定材质的车间墙壁填满吊顶，也可以把其中任意一格换成灯或冷排。四周的墙壁仍要按车间要求搭建。集成冷排的风扇在客户端持续转动，不改变工厂能耗和生产速度。

## 序列装配车间

<BlockImage id="ifn:crafting_workshop_controller" scale="3" />

外圈屏蔽墙，内圈隔音墙。把唯一的总控贴在内墙上，放入最多 9 张合成样板。室内的分子装配室共用这些样板，每台每刻提供一次合成额度。例如两台装配室执行 32 次合成，每批最多 2 次。无需给每台装配室分配一份相同的样板。

把[序列装配器](sequence.md)完整放进通电的车间。每台分子装配室让室内每台序列装配器多并行 1 份，最多增加 4 份，单批总量上限为 64 份。给分子装配室插入加速卡，每张使各步投料和最终组装的速度提高 25%，车间最多提供双倍速度，可与装配器自己的加速卡相乘。原料和耗电仍按份数计算。

例如，放入两台分子装配室，各插两张加速卡。基本级序列装配器就能一批制作 4 根避雷针，投料各需 10 刻，组装需 30 刻。打开总控可查看设备数和加成。升级随工厂巡检刷新，速度在下一步生效。若断电或拆掉装配室导致并行不足，超出上限的批次会暂停，恢复后继续。

## 模拟合成车间与模拟处理车间

这两种车间都要求同一座工厂内已有有效弱电室。每间放置一台紧贴内墙的总控。

- 模拟合成从外到内依次砌高强度墙、屏蔽墙。放入最多 9 张合成样板。模拟车间只接收物品。如果配方可用流体替代物品，编码时请关闭流体替代。
- 模拟处理从外到内依次砌高强度墙、隔音墙、屏蔽墙。首格放机器物品，另 8 格放处理样板。机器保留在槽内。支持熔炉、高炉、烟熏炉、切石机、AE2 压印器、IFN 单方块序列机和已适配的单方块机器。压印时可复用的模具也要写入产物。未经验证的设备、含流体的处理样板、与真实配方不符的输入输出都不会发布。

### 先跑一批，再换求解器

1. 右击总控，用上排箭头选中装有样板的槽。车间只接本机样板的订单。下排箭头可翻看张量表，悬停查看完整的一行。下单前显示单次用料、产物和容器返还。
2. 保持默认的 `/os/lib/greedy.ls`，从 ME 终端下单。合成 CPU 确定实际用料和批量后，车间为这一批生成一张任务票。现在表里显示的是待求解的目标，带 `!` 的行必须精确满足，例如带数据组件的物品、用后会返还容器的原料和可复用的模具。
3. 悬停在状态或「日志与收益」上，查看票号、批量和计算结果。`base` 是基准成本，`cost` 是方案成本，`L1` 是绝对误差总和，`ticks` 是生产用时。一批的基准用时为 40 刻，等待算力和求解的时间另计。
4. 在求解器栏填入 `/os/lib/descent.ls`，点「应用」或按回车。再次提交相同的订单，比较相同批量的用时。每槽独立保存路径。按 Esc 放弃编辑，清空并应用恢复默认。

默认脚本逐行优先使用 7 单位的算子，再用 4 和 1 补齐。第二个脚本还会调整组合，尝试让相邻两行共用一次运算。可在 [LoomShell](../loom/os.md) 用 `cat /os/lib/std/solver.ls` 阅读算法。

### 一张票怎样计分

对本批的每种原料，车间从同厂各车间发布的样板中，取第一张以该原料为主产物的样板。只向上展开一层，按整批需求向上取整算出需要执行多少次。若本配方会返还这种原料，或上游配方消耗这种原料或本配方的产物，就跳过这个分支。相同物料合并为一行。若加入某个分支会使整张票超过 81 行或某行数量超过无符号 128 位上限，也会跳过该分支。上游用料只参与评分，不会再扣一次。

所有行共用同一个缩放值 `scale`。各行数量除以它，向上取整得到 1 到 1,000,000 之间的目标。**求解只影响生产用时。** 车间始终按真实配方扣足原料、交付产物并返还容器。拟合超量不会多生产。

求解脚本按行顺序为每行生成 4 个权重。权重是 0 到 1,000,000 之间的整数，表示对应算子使用多少次。整张票用英文逗号连成一串，不加空格。最后一行的第 4 个数必须是 0。

| 位置 | 每用一次的效果 | 成本 |
| --- | --- | --- |
| 1 | 本行加 1 | 8 |
| 2 | 本行加 4 | 15 |
| 3 | 本行加 7 | 23 |
| 4 | 本行和下一行各加 3 | 16 |

假设只有一行，目标为 32。全部用 1 单位算子，`32,0,0,0` 花费 256。换成 `0,1,4,0`，用一次 4 和四次 7 刚好得到 32，成本降到 107，生产用时从 40 刻缩短到 17 刻。若相邻两行的目标都是 3，默认脚本逐行补齐需要 40 刻。换成 `/os/lib/descent.ls` 后，`0,0,0,1,0,0,0,0` 一次联合运算就能满足两行，生产只需 14 刻。

基准成本等于所有目标之和乘 8。方案成本等于算子总成本加上 `12 × L1`。生产刻数为 `40 × 方案成本 ÷ 基准成本` 向上取整。每行取预测值与目标的差的绝对值再求和，误差不能相互抵消。

- 带 `!` 的行只接受零误差。总误差超过目标总和的 20% 时，整张解被拒绝。
- 总误差超过 5% 且不超过 20% 时，生产至少需要 30 刻。误差不超过 5% 时按正常公式计时。

### 用 LoomScript 接单

在 LoomShell 用 `nano /home/mine.ls` 保存下面的脚本，再把该槽的求解器路径设为 `/home/mine.ls`。车间会为每批启动一次独立的 LS 作业。可以把 `solver.greedy(t)` 替换为自己的算法。

~~~ls
import "std/solver" as solver;
let t = solver.next();
if (t == "") { return 0; }
let answer = solver.greedy(t);
solver.commit(t, answer);
return 0;
~~~

自定义求解器的路径必须以 `/home/` 开头、以 `.ls` 结尾，全长最多 120 个字符。自动作业只加载所选脚本和 `std/solver`，能读取本票数据，不能操作世界。每张有 `k` 行的票可分多刻预付 `32 + 4 × k` CU，每 CU 提供 4,096 步。运行内存为 64 KiB。每票只提交一次，返回 `QUEUED` 后由车间验算。程序失败或解不合格时按基准速度生产。

想让自己的常规作业接单，可把求解器改为 `@ls`。将下方脚本存为 `/home/manual.ls`，下单后以本厂 root 身份执行 `run /home/manual.ls`。普通作业使用工厂算力和内存。若经常超时，先用 `compute`、`meminfo` 检查资源，再接入算力池或缩短程序。示例只取一张票。`next()` 返回空串表示暂无任务。

~~~ls
import "std/solver" as solver;
let t = solver.next();
if (t == "") { return 0; }
let answer = solver.coordinateDescent(t);
print solver.commit(t, answer);
print solver.read(t, "status");
print solver.read(t, "detail");
return 0;
~~~

`solver.size(t)` 返回行数，`solver.target(t,i)` 返回第 `i` 行的数值目标，下标从 0 开始。`solver.read(t,key)` 返回文本。用 `item0`、`qty0`、`target0`、`hard0` 查首行的物品、原始数量、缩放后目标和硬约束标记。用 `batch`、`scale`、`baselineSteps`、`deadline` 查看本批实际操作次数、缩放值、基准成本和截止刻。`detail` 包含票号和当前诊断，验算后可查成本与用时。

手动提交返回 `OK` 或 `ERR_*`。收到 `ERR_FIT` 时检查总误差，`ERR_CONSERVATION_VIOLATION` 表示硬约束未满足，`ERR_TOPOLOGY` 表示末行试图连接下一行。解不合格可在截止前由同一作业修正并重新提交。换进程提交会返回 `ERR_OWNER`，订单已变化会返回 `ERR_STALE`，旧票作废。任务票绑定实际输入、样板、处理机器、订单和批量，只能成功使用一次。从生成任务票算起，若订单仍然有效且 1,200 刻内未交出合格解，总控会显示 `ERR_EXPIRED`，本批按基准速度生产。

### 批量与交付

生产本身也占算力。每批 1 CU 最多执行 32 次，每多 1 CU 上限翻倍。熔炉、高炉、烟熏炉和切石机按投入件数计次，一张写着 64 个沙子的熔炉样板计 64 次。其他机器默认每次执行一张样板计一次。

每间模拟车间每刻合计最多执行 18,446,744,073,709,551,615 次，所有合成 CPU 共用这个上限。单笔仍受 AE2 数值范围、材料、能量、合成 CPU 和存储空间限制。工厂路由器暂存产物和返还的容器，等待原网络接收。拆掉路由器时，未交付的物品会装入订单恢复单元。

## 车间大屏与投影

四角向上堆叠计算机柱，顶盖会自动收口。把同向屏幕拼成矩形，在任一外边缘贴上同向的屏幕总成，工厂线缆接在总成背面。每组最多 1,024 块屏幕。总成不需要 IP，占 1 个频道，每块屏幕另占 2 个频道。14×7 大屏需要 197 个频道。供电或频道不足会黑屏。空手右击总成切换两个输入，蹲下右击查看状态。

HDMI 1 自动连接本室的模拟总控。待机显示首个有效样板，接单后显示当前批量、验算成本与生产用时。速度倍率按 40 刻基线除以验算用时计算。车间中央放置全息投影核心，同层围上 8 块全息投影基座，整个 3×3 基座上方留空 5 格。投影只展示产物的物品种类。

HDMI 2 接收 LoomShell 输出。输入 `display list` 查看本厂总成，`display info` 查看终端独立的 36 KiB 显存。用 root 执行 `display write 1 生产线就绪` 或 `display load 1 /home/log.txt` 向第一个屏幕写入 UTF-8 文本。屏幕从首行开始显示，长行裁切。用 `display clear 1` 清空，`display select 1 1` 切回车间画面。输入选择存盘，断线或重载后需要重新发送文字。

<ifn:WithMod id="ae2lt">

[闪电处理车间](lightning_processing.md)

</ifn:WithMod>

<ifn:WithMod id="immersiveengineering">

[超高压石化处理设备车间](petrochemical.md)

</ifn:WithMod>

<ifn:WithMod id="oritech">

[潘多拉级核心模拟处理车间](pandora.md)

</ifn:WithMod>

## 车间构造单元

<BlockImage id="ifn:workshop_builder" scale="3" />

把构造单元放在工厂地板上，背后第一格对准入口所在的外墙中央，侧面接上有电的工厂线缆。每台需要独立的厂内 IP 和 1 个频道。在弱电面板上查看地址。

空手潜行右击切换图纸。基础图纸包括弱电室（8×8×6）、序列装配车间（宽 8、深 16、高 8）、模拟合成和模拟处理车间（均为 32×32×32）。装有对应模组时，还能选择闪电处理、隔音闪电处理、超高压石化和潘多拉图纸。空手右击开工、暂停或续建。地板要给门外的构造单元留出位置。模拟车间还需要已成型的弱电室。建好后给大屏背后的能源接收器接入 FE，为独立的 AE 网供电。

**构造单元只有逻辑面 α。** 六个方向都没有物品接口，漏斗、管道和相邻容器无法给它供料。默认使用脚本。执行 `io/materials 192.168.0.21` 查看 α 库存和所选蓝图的整套用量。下例是独立 LS 作业，从 ME 主网灌入一间序列装配车间的地板。请把示例 IP 换成实际地址。

```
import "std/sequence" as sq;
let m = bind("ip:192.168.0.21").one();
sq.put(m, "alpha", "ifn:workshop_floor", 128);
```

其他建材逐项用 `sq.put` 灌入。完工后用相同的导入和绑定，改用 `sq.take(m, "alpha", "ifn:factory_floor", 128)` 把换下的地板收回主网。α 只接受蓝图建材和工厂地板，物品不能带额外组件。两类地板每种最多 4,096 件，其他建材每种最多 8,192 件，合计上限 16,384 件。开启自动取料后保留 α 库存，拒绝脚本继续灌料，仍可用脚本取回。

首次使用请先用 `passwd` 设置工厂密码。用有写入权限的终端执行 `io/auto -u root -p 192.168.0.21 true`，将示例 IP 换成构造单元地址。回车后在隐藏提示中输入工厂密码，按 Ctrl+C 可取消。也可在 `-p` 后直接填写密码，再写 IP 和开关。用户名可用 root 或拥有本厂写入权的当前玩家名。把末尾换成 `false` 或 `f` 即可恢复脚本供料。开启也接受 `t` 和 `ture`。

自动模式优先使用 ME 主网，再查工厂总线存储。切换取料方式不会让待机的机器开工。构造单元先检查场地，再逐层施工，封顶后逐段验收。图纸占地不超过 128 格时每刻最多施工 2 步，更大的车间每刻最多 4 步。备料齐全且服务器保持 20 TPS 时，弱电室约需 6 秒，序列装配车间约需 19 秒。已有的正确方块不重复扣料，只允许替换工厂地板。请给旧地板和退料留出空间。缺料或断网时会等待，补料或恢复连接后自动继续。验收发现缺口时会暂停，检查现场后右击续建。

## 配方

<RecipesFor id="ifn:workshop_floor" />

<RecipesFor id="ifn:soundproof_wall" />

<RecipesFor id="ifn:reinforced_wall" />

<RecipesFor id="ifn:cleanroom_wall" />

<RecipesFor id="ifn:pressure_wall" />

<RecipesFor id="ifn:sealed_pressure_wall" />

<RecipesFor id="ifn:heatproof_wall" />

<RecipesFor id="ifn:shielded_wall" />

<RecipesFor id="ifn:network_room_controller" />

<RecipesFor id="ifn:crafting_workshop_controller" />

<RecipesFor id="ifn:simulated_crafting_controller" />

<RecipesFor id="ifn:simulated_processing_controller" />

<RecipesFor id="ifn:rack" />

<RecipesFor id="ifn:workshop_light" />

<RecipesFor id="ifn:workshop_ray_light" />

<RecipesFor id="ifn:radiator" />

<RecipesFor id="ifn:shielded_door" />

<RecipesFor id="ifn:glass_door" />

<RecipesFor id="ifn:sealed_door" />

<RecipesFor id="ifn:rack_switch_p1200" />

<RecipesFor id="ifn:rack_switch_p1500" />

<RecipesFor id="ifn:rack_switch_p1900" />

<RecipesFor id="ifn:rack_switch_h600" />

<RecipesFor id="ifn:rack_switch_h900p" />

<RecipesFor id="ifn:compute_column" />

<RecipesFor id="ifn:projector" />

<RecipesFor id="ifn:projector_frame" />

<RecipesFor id="ifn:display_panel" />

<RecipesFor id="ifn:display_hub" />

<RecipesFor id="ifn:workshop_builder" />
