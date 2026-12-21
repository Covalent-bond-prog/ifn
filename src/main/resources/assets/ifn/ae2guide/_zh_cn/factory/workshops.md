---
navigation:
  title: 车间
  icon: ifn:network_room_controller
  parent: ifn:index.md
  position: 19
item_ids:
  - ifn:workshop_floor
  - ifn:soundproof_wall
  - ifn:reinforced_wall
  - ifn:cleanroom_wall
  - ifn:pressure_wall
  - ifn:sealed_pressure_wall
  - ifn:heatproof_wall
  - ifn:shielded_wall
  - ifn:network_room_controller
  - ifn:crafting_workshop_controller
  - ifn:simulated_crafting_controller
  - ifn:simulated_processing_controller
---

# 车间

先在已成型的[工厂地板](floor.md)上划出一片矩形区域，把区域内的地板全部换成车间地板，**墙脚下也要换**。从地板上方第一层开始，沿四边连续砌墙，四角补齐。每层墙至少两格高，相邻墙层之间不留空隙。以下四种车间都可以敞顶。结构每 20 游戏刻复查一次。右击总控查看状态。工厂供电、LoomOS 及 ME 上行正常时才能对外发布样板。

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

## 合成车间

<BlockImage id="ifn:crafting_workshop_controller" scale="3" />

外圈屏蔽墙，内圈隔音墙。把唯一的总控贴在内墙上，放入最多 9 张合成样板。室内的分子装配室共用这些样板，每台每刻提供一次合成额度。例如两台装配室执行 32 次合成，每批最多 2 次。无需给每台装配室分配一份相同的样板。

## 模拟合成车间与模拟处理车间

这两种车间都要求同一座工厂内已有有效弱电室。每间放置一台紧贴内墙的总控。

- 模拟合成从外到内依次砌高强度墙、屏蔽墙。放入最多 9 张合成样板。
- 模拟处理从外到内依次砌高强度墙、隔音墙、屏蔽墙。首格放机器物品，另 8 格放处理样板。机器保留在槽内。支持熔炉、高炉、烟熏炉、切石机、AE2 压印器、IFN 单方块序列机和已适配的单方块机器。压印时可复用的模具也要写入产物。未经验证的设备、含流体的处理样板、与真实配方不符的输入输出都不会发布。

右击总控，点击算法按钮切换 1、2、4、8 位/CU。单批可执行次数为 2 的「可用 CU × 每 CU 位数」次方减一。例如 2 CU 在 1 位档可做 3 次，在 4 位档可做 255 次。每间模拟车间每刻理论最多执行 18,446,744,073,709,551,615 次。该上限按多个合成 CPU 的批次合计。单笔仍受 AE2 数值范围、材料、能量、合成 CPU 和存储空间限制。

车间也能加速同一 ME 网络上匹配的有效样板。每批按实际数量扣料，计算容器返还，暂存在工厂路由器中，等待原网络接收。拆掉路由器时，未交付的产物会装入订单恢复单元。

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
