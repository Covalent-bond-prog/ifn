# IFN 1.0.2 车间服务与采集验收

本轮使用 Java 21、Minecraft 1.21.1、NeoForge 21.1.250、AE2 19.2.18 和 GuideME 21.1.19。工业场景另加载 Mekanism 10.7.19.85 及同版本 Generators。两组客户端均在单独世界以主音量 0 运行。

## 实测范围

- 基础服务端 24 项通过。三台构造单元并行建造设备车间、模拟合成车间与模拟处理车间。连同此前的序列装配车间，ME 共回收 3,472 块工厂地板。上层楼板从空位施工，不能替换已有方块。
- 通用客户端 29 项通过，包含四种总控界面、车间门、编辑器和服务运行测试。日志中的 screens=15 是四个总控的位掩码。
- 工业场景使用自动化 GameTest。测试程序按配方递归计算物资和中间品，自动放置网络和车间图纸，驱动机器、ME 库存与服务实际运行。基础物资清单包含 AE2 压印模板、Mekanism 合金、钋丸等。供电使用煤炭，未使用创造能源。该测试未覆盖从采矿到核裂变的完整生存流程。
- 服务端与客户端均记录 51,166 次工序，测试计数为 265,376 FE 和 1,691 煤炭。17 台来源设备生成 19 条样本，其中基础粉碎工厂的三条生产线各产生一条。LoomShell 密码提示和采集监视器、LoomScript 训练、发布、绑定、提交和交付通过。模拟处理车间交付四件 MekaSuit。
- 一块逻辑处理器压印模板和 64 块金锭完成 64 次印刷，模板原样退回。继续合成 64 枚处理器时消耗印刷电路板、硅板和红石。制作 8 个蛋糕退回 24 个空桶。签名书原件保留一份并生成 16 份副本。模板预留后取消以及重载后取消均验证退款。
- 批量压缩交付 1,024 个钻石块，迁移推断交付 64 个绿宝石块。故意让模型把石英块推断为九格压缩，验证整批失败、消耗 576 个石英、只交付一份异常产物和一份失败数据。
- 16 种可选模组组合通过资源和配方可达性静态检查。每一种组合的运行时表现仍需单独测试。

## 加工设备扩展

实现 `IndustrialDevice` 可声明独立数据口。为确定性物品工序调用 `IndustrialProcesses.register` 注册唯一的操作 ID 和单次校验函数。只在机器成功接收产物后调用 `IndustrialProcesses.completed`。并行设备按每条实际完成的生产线分别通知，同一批的输入、输出和返还均按单次填写，批量单独传入 runs。输入和返还须逐槽对齐，包括空槽。校验函数根据当前配方计算结果，不应修改世界或输入。

同物品同组件的返还按槽位复用。单次投入 5 个、原样返还 2 个时，执行 10 次只需预留 32 个，最终归还 2 个。工具耐久变化时，每次单独备料并返还对应状态的工具。暂不串联工具磨损，也不自动推断流体、化学品或概率副产物。

## 复测

将 Mekanism 和 Generators 放入本地 build/industrial-test/mods 目录。首次运行先用对应的服务端任务建立世界元数据，再执行客户端任务。以下为 Windows PowerShell 命令。

```powershell
python tools/check-production.py
./gradlew.bat --offline -PloomGameTest runLoomServer
./gradlew.bat --offline -PloomClientTest build runLoomClient
./gradlew.bat --offline -PindustrialTest -PloomMpmMods=build/industrial-test/mods runLoomServer
./gradlew.bat --offline -PindustrialTest -PloomClientTest -PloomMpmMods=build/industrial-test/mods runLoomClient
```
