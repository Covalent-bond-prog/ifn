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
  - ifn:equipment_controller
  - ifn:data_collector
  - ifn:service_lift
  - ifn:parallel_module
  - ifn:igk_1000
  - ifn:igk_2000
  - ifn:igk_3000
  - ifn:igk_4000
  - ifn:igk_5000
  - ifn:igk_6000
  - ifn:igk_h100
  - ifn:igk_h100plus
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# 车间

先在已成型的[工厂地板](floor.md)上划出一片矩形区域，把区域内的地板全部换成车间地板，**墙脚下也要换**。从地板上方第一层开始，沿四边连续砌墙，四角补齐。每层墙至少两格高，相邻墙层之间不留空隙。结构每 20 游戏刻复查一次。右击总控查看状态。使用车间服务前，检查工厂供电、LoomOS 及 ME 上行连接。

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

外圈使用屏蔽车间墙壁，内圈使用隔音车间墙壁，总控贴内墙放置。右击总控可查看 IP、并行上限、当前步骤、批量和出料端口。总控提供 128 个逻辑面，使用 LoomScript 的 `std/sequence` 按图纸顺序投料和取货。总控没有样板槽。IGK 系列高算力服务平台必须在这里生产。

默认并行上限为 2。从内部空间的西北角和东南角各向室内沿两边各移一格，分别在离地第 3、4、5 格安装并行模块。每个模块将并行上限乘以 64，最高为 2,147,483,647。各步按同一批量供料，第一步确定批量，最后一步完成后从图纸指定的逻辑面取货。加工中断电会暂停进度。

下表每行对应一次装配。将第一项投入指定的逻辑面，然后依次向 92 号面投入运算处理器，向 127 号面投入工程处理器。从 128 号面取出一台平台。

| 平台 | 第一项 | 起始面 | 运算处理器 | 工程处理器 | 每刻运算量 |
| --- | --- | --- | --- | --- | --- |
| IGK 1000 | `ifn:factory_casing` | 64 | 2 | 2 | 1 |
| IGK 2000 | IGK 1000 | 65 | 3 | 3 | 2 |
| IGK 3000 | IGK 2000 | 66 | 4 | 4 | 4 |
| IGK 4000 | IGK 3000 | 67 | 5 | 5 | 8 |
| IGK 5000 | IGK 4000 | 68 | 6 | 6 | 16 |
| IGK 6000 | IGK 5000 | 69 | 7 | 7 | 32 |
| IGK H100 | IGK 6000 | 70 | 8 | 8 | 64 |
| IGK H100 Plus | IGK H100 | 71 | 9 | 9 | 128 |

## 设备车间与数据采集

<BlockImage id="ifn:equipment_controller" scale="3" />

先建弱电室并扩建工厂，再用构造单元选择 `equipment` 图纸。设备车间外尺寸为 36×36×24。外圈为高强度墙，内圈为屏蔽墙。一层是控制室和数据采集器。空手右击升降平台上楼，潜行右击下楼。在二、三层机柜里安装 IGK 平台，每台占 2U。训练与推理共用平台的运算预算和工厂供电。

在弱电面板查出设备车间总控、数据采集器和生产设备的地址。给生产设备接上工厂线缆，确认设备和采集器都已分配 IP 和频道。以 root 身份进入 LoomShell，替换下方示例地址。第一条命令会提示输入密码。

```
ifn -u root -p 192.168.0.33 -tr true
col data /samples
col -p 192.168.0.21
collector
```

按 `q` 退出实时监视。用 `col sources` 查看监听列表，`col clear` 清空监听列表。跨厂监听用 `col -p 路由器IP/设备IP`，对方需要授权本厂读取 `collector` 服务的 1 号端口。把启动命令末尾改成 `false` 可停止采集。

让被监听的设备实际完成生产。每次成功会记录时间戳、工序、各槽输入和返还、净消耗、主产物、物品组件及执行次数。磁盘目录保存 SNBT 文件，训练使用设备车间内最近 256 份样本。请留足磁盘空间。序列装配只留生产记录，不能训练成跳过装配流程的配方。

| 来源 | 可以采集并模拟的操作 |
| --- | --- |
| 分子装配室 | 工作台合成，包括原样保留的原料与容器返还 |
| 熔炉、高炉、烟熏炉 | 分别使用各自的烹饪配方 |
| AE2 压印器、充能器 | 压印与处理器合成、充能配方转换 |
| 同时加载 Mekanism 时 | 粉碎机、富集仓、充能冶炼炉及对应工厂的确定性物品加工 |

带流体、化学品或概率副产物的工序需要专门适配。仅给机器接线不会自动获得这些配方。

## 模拟合成车间与模拟处理车间

两种车间均要求同厂的弱电室和设备车间成型。模拟合成车间从外到内使用高强度墙和屏蔽墙，接受工作台合成。模拟处理车间在两层墙之间多加一层隔音墙，可以执行工作台合成和已适配的处理工序。两者均通过总控接收订单。

先执行 `col train 32`，用 `collector` 查看训练轮次。训练结束后执行 `col deploy` 取得密钥。假设模拟处理车间地址为 192.168.0.34，已采集用沙子烧制玻璃的样本，可以这样下单。将 KEY 换为刚取得的密钥。

```
industrial 192.168.0.34 connect 192.168.0.33 KEY
industrial 192.168.0.34 submit {"target":"minecraft:glass","count":16}
industrial 192.168.0.34 status
```

也可在 LoomScript 中使用 `import "std/industrial" as ind;`，调用 `ind.train`、`ind.deploy`、`ind.connect`、`ind.submit`、`ind.status` 和 `ind.cancel`。重新训练或发布后要更新密钥。数量必须是单次产量的整数倍。

模型根据样本推断用料，训练和推理期间不查配方表。材料到齐后才按当前真实配方复核。以 64 次逻辑电路压印为例，ME 只需提供一块逻辑处理器压印模板和 64 块金锭。模板在交付后归还。用电路板、硅板和红石合成处理器时，三者都会消耗。制作 8 个蛋糕会退回 24 个空桶。耐久或组件发生变化的工具按每次使用前的状态分别备料，再按配方退回使用后的物品。

`WAIT_MATERIAL` 表示材料尚未到齐，执行 `industrial 192.168.0.34 cancel` 退回已预留物品。执行失败时，整批耗材损失，借用的模板退回，另交付一份异常产物和一份失败数据。ME 空间不足时待交付的物品保留在总控内。


## 车间大屏与投影

四角向上堆叠计算机柱，顶盖会自动收口。把同向屏幕拼成矩形，在任一外边缘贴上同向的屏幕总成，工厂线缆接在总成背面。每组最多 1,024 块屏幕。总成不需要 IP，占 1 个频道，每块屏幕另占 2 个频道。14×7 大屏需要 197 个频道。供电或频道不足会黑屏。空手右击总成切换两个输入，蹲下右击查看状态。

HDMI 1 自动连接本室的模拟总控。接单后显示目标、数量和推理进度。车间中央放置全息投影核心，同层围上 8 块全息投影基座，整个 3×3 基座上方留空 5 格。投影只展示产物的物品种类。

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

空手潜行右击切换图纸。基础图纸包括弱电室（8×8×6）、序列装配车间（宽 8、深 16、高 8）、设备车间（36×36×24）、模拟合成和模拟处理车间（均为 32×32×32）。装有对应模组时，还能选择闪电处理、隔音闪电处理、超高压石化和潘多拉图纸。空手右击开工、暂停或续建。地板要给门外的构造单元留出位置。设备车间需要先建弱电室。模拟车间要求弱电室和设备车间均已成型。建好后给大屏背后的能源接收器接入 FE，为独立的 AE 网供电。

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

<RecipesFor id="ifn:equipment_controller" />

<RecipesFor id="ifn:data_collector" />

<RecipesFor id="ifn:service_lift" />

<RecipesFor id="ifn:parallel_module" />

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
