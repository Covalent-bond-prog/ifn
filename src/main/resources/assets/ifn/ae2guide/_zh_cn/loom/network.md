---
navigation:
  title: 两座工厂之间查询库存
  parent: ifn:loom/os.md
  icon: ifn:factory_router_l3
---

# 两座工厂之间查询库存

两座工厂各装启动盘、数据盘、内存和可用算力，两台工厂路由器接入同一主网。用眼镜记下 B 路由器的 WAN 地址。B 的工厂线缆接一只木桶，桶里放 17 个铁锭。示例要求 B 的设备列表里恰好有一只木桶。

1. 在 A 的 LoomShell 输入 `ping 192.168.0.1` 检查本厂控制器。再 `ping 10.0.0.22` 检查 B 的 WAN 地址，将例子中的地址替换为实际值。`ping` 只访问游戏内网络。无线终端在 SSH 登录前也可以检查绑定主网的地址。
2. 在 A 执行 `firewall list`，首行是 A 的工厂 UUID。在 B 以所有者或 SSH root 身份执行 `firewall allow A的UUID stock 1 count`。规则按调用方工厂、服务名、版本和方法精确匹配。B 仍然可以给其他工厂设置不同权限。
3. 在 B 执行 `run /os/lib/stock-service.ls`。用 `ps` 查看，状态变为 `LISTEN stock` 后可以收单。服务程序绑定木桶，公开 count 方法。它可以在终端关闭后继续监听。
4. 在 A 执行 `tunnel add remote-stock 10.0.0.22 stock 1`，随后 `run /os/lib/stock-client.ls`。用 `ps 作业号` 查看回复，应为桶中的铁锭数量 17。移动铁锭后再次运行会得到新数量。
5. 在 B 执行 `firewall deny A的UUID stock 1 count`。从 A 再发一次请求，会得到 `E_FIREWALL`。用 `kill 作业号` 停止 B 的服务。已保存的隧道和授权随路由器存档，服务作业在游戏重新启动后需重新运行。

## 网络库

`import "std/net" as net;` 将网络接口引入普通作业。

| 接口 | 用途 |
| --- | --- |
| `net.listen("stock", 1)` | 准备本厂提供的服务。 |
| `server.handle("count", req => stock.count(req))` | 注册处理函数，req.body 是请求数据，req.caller、req.job、req.id 标识来源与请求。返回值会送回调用方。 |
| `server.serve()` | 发布服务并逐个处理请求，等待时让出算力。 |
| `net.connect("10.0.0.22", "stock", 1)` | 直接按目标工厂、服务和版本建立会话。 |
| `net.connect("remote-stock")` | 按本厂保存的隧道别名连接同一服务。 |
| `session.request("count", {item: "minecraft:iron_ingot"})` | 等待结构化回复。可继续传入请求编号字符串和超时刻数，默认 200 刻，单次上限 1200 刻。 |
| `session.close()` | 释放当前会话。 |

同一调用方对相同服务方法使用相同请求编号和请求体时，服务器在完成后的 1200 刻内复用结果。超时的操作可能已经开始，不要换编号盲目重发会改变设备状态的请求。重启服务器会清除会话和短期记录。可传数字、布尔值、字符串、数组和普通对象，设备句柄只在本厂使用。

直接相连的主网不需要额外设置路由。要指定另一座可达工厂充当中继，在 A 使用 `route add 目标IP 下一跳IP`；每一跳都必须能经本机主网或已准入的池化连接抵达下一台路由器。最多八跳。删除配置使用 `route del 目标IP` 或 `tunnel del 别名`。
