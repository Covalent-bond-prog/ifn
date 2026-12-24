---
navigation:
  title: MPM 与包管理器
  icon: ifn:program_data
  parent: ifn:index.md
  position: 24
---

# MPM 与包管理器

MPM 全称 **MOD Package Manager**，即“模组包管理器”。名字和 npm 有点像，工厂里管的是模组工具和 LoomScript 库。LoomOS 随附内置包，模组或整合包作者也可以扩展可用的包。服务器启动时登记了哪些包，进终端就能查到。

## 包索引、工具和库

在本地终端或已连接的 SSH 会话输入 `mpm index`。编号按本次服务器加载的包名排序。`mpm info @1` 查看第一个包的版本、函数、权限与算力消耗。`mpm tools` 列出工具，`mpm import @1` 生成可粘贴到脚本的稳定导入语句。启动盘的 `/os/bin` 和 `/os/lib/mpm` 自动显示已注册的工具和库。

## 环境变量

`env` 列出变量，`env get NAME` 读取一个值，root 可用 `env set NAME value` 和 `env unset NAME` 修改启动盘上的自定义变量。变量区分大小写。`$MPM index` 使用系统自带的工具变量。`import "@1" as reactor;` 适合按当前索引临时调用。

## 用 HTML 生成交班报表

`html` 生成可保存的网页文本。先把[文件存储控制器](../factory/dfs.md)接上本厂线缆，用 `devices` 查地址。把示例里的 IP 换成控制器的地址，以 root 身份运行下面的脚本。

<ifn:CodeBlock label="LoomScript">

```ls
import "/os/lib/mpm/html.mpm" as html;
import "/os/lib/mpm/dfs.mpm" as dfs;
let ip = "192.168.0.7";
let body = html.heading("A & B") + html.paragraph("OK");
dfs.write(ip, "/shift.html", html.page("Shift", body));
print dfs.read(ip, "/shift.html");
```

</ifn:CodeBlock>

标题会把 `&` 转成 `&amp;`。`paragraph`、`header` 和 `cell` 也会自动转义文本。把单元格拼成 `row`，再把行拼成 `table`。`page` 只接受支持的片段，不执行脚本，也不会启动浏览器。HTML 结果最多 8 KiB，写进单个 DFS 文件时最多 4 KiB。

## 给脚本保存版本

在 `/jobs` 中保存一份 `demo.ls` 后，以 root 身份执行以下命令。每个目录只需初始化一次。

<ifn:CodeBlock label="LoomShell">

```text
git.init /jobs
git.commit /jobs/demo.ls "交班前备份"
git.status /jobs/demo.ls
git.log /jobs
git.show /jobs/demo.ls HEAD
```

</ifn:CodeBlock>

再次修改并提交后，`git.show /jobs/demo.ls HEAD~1` 查看上次提交的内容。`git.restore /jobs/demo.ls HEAD~1` 恢复文件，遇到尚未保存过的改动会拒绝覆盖。每次只提交一个文件，目录里的 `.loomgit` 占用所在磁盘的空间，最多 32 次提交或 16 KiB。`git.export /jobs` 返回 Git fast-import 文本。较长的内容应通过脚本处理，终端会截短显示。当前只管理本地版本。

## 读取其他模组的设备

下面是只读查询。装有对应模组时，用 `mpm info 包名` 查看完整列表。先用 `devices` 查到实际地址，再替换示例中的 IP。每次查询耗费 4 CU。

- 模块化路由器可以用 `modular_routers.count 192.168.0.8` 读取缓冲区数量，`modules` 查看模块数，`interval` 查看运行周期。
- 神化刷怪笼可以用 `apoth_spawner.entity 192.168.0.9` 查看下次生成的生物，`apoth_spawner.stat 192.168.0.9 spawn_count` 查询生成数量。
- 敌对神经网络可以用 `hostile_neural.runtime 192.168.0.10` 读取模拟室剩余刻数或战利品制造器已运行刻数。`hostile_neural.item 192.168.0.10 0` 读取第一个可见槽。
- 热力膨胀的实验适配可以用 `thermal.energy 192.168.0.11 north` 读取北面的能量，或用 `thermal.amount 192.168.0.11 north 0` 读取第一个储罐。只查询指定面开放的端口。

## 控制机器端口

把工厂线缆接到设备上，运行 `devices` 查看实际 IP。多方块机器要找对应的输入或输出方块。查询时填写世界方向，例如 `up`、`down` 或 `north`，可以查询与线缆接入面不同的方向。每次查询耗费 4 CU，修改设置需要 root 权限和 16 CU。

<ifn:WithMod id="immersiveengineering">

### 沉浸工程

下面的命令让电容器从顶部充电，读取储能量，然后把东面设为输出并核对结果。

<ifn:CodeBlock label="LoomShell">

```text
immersive_engineering.set_side 192.168.0.12 up input
immersive_engineering.energy 192.168.0.12 up
immersive_engineering.set_side 192.168.0.12 east output
immersive_engineering.side 192.168.0.12 east
```

</ifn:CodeBlock>

`set_side` 支持 `input`（输入）、`output`（输出）和 `none`（关闭）。重复执行相同命令会保留目标设置。低压、中压和高压电容器都能配置六个面。木制桶和金属桶只允许配置 `up` 和 `down`。用 `immersive_engineering.amount 192.168.0.13 up 0` 读取第一个储罐中的流体量，单位为 mB。对木箱和开放物品端口的机器，可以用 `slots`、`item`、`count` 查看槽位和库存。

</ifn:WithMod>

<ifn:WithMod id="oritech">

### 奥瑞科技

多输入槽机器支持 `fill_left_to_right`（顺序填充）、`fill_evenly`（均分）和 `sided`（分面进料）。下面的脚本把组装机切换为均分进料，并读取配方进度。

<ifn:CodeBlock label="LoomScript">

```ls
import "/os/lib/mpm/oritech.mpm" as ori;
let ip = "192.168.0.14";
print ori.inputs(ip);
print ori.set_input(ip, "fill_evenly");
print ori.progress(ip);
```

</ifn:CodeBlock>

`input` 查询当前进料模式。粉碎机等单输入槽设备修改模式时会返回 `E_SINGLE_INPUT`。进度为 7500 表示已完成 75%。`active` 读取机器最近的工作状态。用 `oritech.count 192.168.0.14 up 0` 监测顶部端口的第一个物品槽。槽号和罐号都从 0 开始。遇到 `E_NO_PORT` 时，请检查指定面是否开放了对应的资源端口。

</ifn:WithMod>

<ifn:WithMod id="mekanismgenerators">

## 内置的 Mekanism 裂变反应堆控制包

这里可以直接使用内置的 `mek_fission` 包。用 `mpm info mek_fission` 查看本机登记的操作。

安装 Mekanism Generators 后，将已成型的裂变反应堆端口或逻辑适配器接入厂内线缆，运行 `devices` 获取它的实际 IP。把下面第一行的占位符换成查到的端口地址，以 root 身份执行。`600` 表示 600 K，`1` 表示燃烧率上限为 1 mB/t，可以按设备需要填写。

<ifn:CodeBlock label="LoomShell">

```text
env set REACTOR <端口IP>
mek_fission.target $REACTOR 600 1
mek_fission.start $REACTOR
mek_fission.temperature $REACTOR
```

</ifn:CodeBlock>

`target` 设定目标 K 与燃烧率上限 mB/t。每 10 游戏刻，控制器在距目标 25 K 的范围内逐渐调低燃烧率，达到目标时将允许燃烧率设为零。实际温度仍取决于燃料、冷却和余热。`stop` 停堆，`manual` 解除温控并恢复接管前的燃烧率设定。温控不会主动开堆。目标随存档保存，控制端口所在区块加载时生效。查询耗 4 CU，修改耗 16 CU 且需要 root。独立脚本可以使用相同的接口：

<ifn:CodeBlock label="LoomScript">

```ls
import "std/env" as env;
import "/os/lib/mpm/mek_fission.mpm" as reactor;
let ip = env.get("REACTOR");
print reactor.temperature(ip);
print reactor.active(ip);
```

</ifn:CodeBlock>

</ifn:WithMod>
