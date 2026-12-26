# IFN 1.0.2 · 外部算力接口（实验性）

通过 AE2 节点服务向 IFN 算力池提供每刻可用的 CU。附属模组负责供电、温度和设备状态。IFN 负责池位准入、算力来源选择和多座工厂之间的共享计费。

## 接入示例

在设备创建节点之前注册服务。由控制器持有同一物理设备的服务实例。下面的 `controller` 代表附属模组的设备控制器，`node` 是需要频道的 AE2 受管节点。

```java
import appeng.api.networking.IManagedGridNode;
import com.covalent.ifn.api.compute.ComputeProvider;

private final ComputeProvider supply = () -> controller.isOnline() ? 128 : 0;

void attach(IManagedGridNode node) {
    node.addService(ComputeProvider.class, supply);
}
```

将设备接入在线池连接器的子网，确认节点已激活且获得池位。在工厂终端运行 `compute` 检查“外部算力设备”。沿用 `/os/etc/compute.json` 的 `pool` 优先级。仅直连主网的第三方节点暂不参与。

## 计费约定

- `offeredCuPerTick()` 返回专供 IFN 使用的非负整数。零表示暂停供给。负值和查询异常会出现在算力诊断中。
- 同一个服务实例在同一刻只有一份额度。独立设备必须各自持有不同实例。不要重复上报已经由 AE2 合成集群提供的算力。
- 查询可能由面板刷新或作业触发，必须快速且无副作用。独立脚本作业会缓存来源，正常执行期间最多每 10 刻重新发现一次，掉电或降频可能延迟生效。停用时应考虑已承诺的额度。
- 当前接口没有按实际消耗回调。若设备按供给耗能，请由附属模组自行预留供电。不得在查询中扣费、加载区块或扫描整张网络。

## Add-on integration

Register a stable `ComputeProvider` instance on an active AE2 node admitted by a pool connector. Share the same instance across ports drawing on the same physical budget. Give independent devices separate instances. The existing `pool` priority applies. Direct connections to the main grid are currently excluded.

Return the nonnegative CU/t reserved for IFN, or zero to suspend supply. Keep the query cheap and free of side effects. Displays may read it repeatedly and script jobs can reuse a snapshot for ten ticks. Account for outstanding offers when powering down. There is no consumption callback. Never charge energy on discovery or report capacity already supplied by a crafting cluster.
