---
navigation:
  title: 工厂数据存储元件与运行内存
  icon: ifn:factory_disk_1k
  parent: ifn:index.md
  position: 15
item_ids:
  - ifn:factory_disk_housing
  - ifn:factory_disk_1k
  - ifn:factory_disk_component_1k
  - ifn:factory_disk_4k
  - ifn:factory_disk_component_4k
  - ifn:factory_disk_16k
  - ifn:factory_disk_component_16k
  - ifn:factory_disk_64k
  - ifn:factory_disk_component_64k
  - ifn:factory_disk_256k
  - ifn:factory_disk_component_256k
  - ifn:factory_disk_1m
  - ifn:factory_disk_component_1m
  - ifn:memory_card_1k
  - ifn:memory_card_4k
  - ifn:memory_card_16k
  - ifn:memory_card_64k
  - ifn:memory_card_256k
  - ifn:memory_block
---

# 工厂数据存储元件与运行内存

工厂里有两种会影响程序的容量。写脚本时，源文件占用驱动器里数据存储元件的空间；执行脚本时，变量和临时数据占用内存插槽里内存卡的空间。如果终端提示数据卷缺失，先检查盘位；程序分配内存失败时，检查内存卡的剩余容量。

## 做一块能插入驱动器的盘

<Row>
  <ItemImage id="ifn:factory_disk_component_1k" scale="2" />
  <ItemImage id="ifn:factory_disk_housing" scale="2" />
  <ItemImage id="ifn:factory_disk_1k" scale="2" />
</Row>

将 **1k ME工厂数据存储组件** 与 **ME工厂数据元件外壳** 无序合成，即可得到 **1k ME工厂数据存储元件**。4k 档也可在工作台制作。基本级序列装配器可节省外壳和低级组件的原料。16K、64K 的组件与封装需要赛特斯级，256K 和 1M 需要福鲁伊克斯级。高档组件由三枚前一档组件升级；封装时从 β 放入一枚组件，在 α 装壳，从 α 取成盘。完整材料见[生产路线](production.md)。

未初始化的空盘可以手持蹲下使用，拆回一只壳和一枚原容量组件。已初始化的卷保留身份与文件；扩容时准备新盘，原盘可继续装回驱动器。

## 启动盘、数据盘与内存卡

成型后打开驱动器，将第一块完整盘放入 A 槽，第二块放入 B 槽。A 挂载 `/os`，B 挂载 `/data`。盘的身份随物品保留，在同一存档中把原盘插回去可以重新读到原文件。打开 LoomShell，分别执行 `ls /os` 和 `ls /data` 检查两卷。

内存插槽自带 1 KiB 板载内存和四个扩展卡位。只有扩展卡提供物品与流体吞吐量。插一张 1K 工厂内存卡后总计 2048 字节，扣除内核与服务预留的 640 字节，还剩 1408 字节供作业和终端分配。用 `meminfo` 查看当前占用。可用 `print vm.alloc("buf", 16)` 检查工作内存，结束后执行 `print vm.free("buf")`。名为“集成工厂内存方块”的方块不能作为内存卡插入。

要让 ME 终端能订购内存卡，见[将工厂工序发布给 ME](../loom/card.md)。

## 1K 存储元件与内存卡的配方

<RecipesFor id="ifn:factory_disk_housing" />

<RecipesFor id="ifn:factory_disk_component_1k" />

<RecipesFor id="ifn:factory_disk_1k" />

<RecipesFor id="ifn:memory_card_1k" />
