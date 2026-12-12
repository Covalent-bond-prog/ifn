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

```js
import "std/env" as env;
import "/os/lib/mpm/mek_fission.mpm" as reactor;
let ip = env.get("REACTOR");
print reactor.temperature(ip);
print reactor.active(ip);
```

</ifn:CodeBlock>

</ifn:WithMod>
