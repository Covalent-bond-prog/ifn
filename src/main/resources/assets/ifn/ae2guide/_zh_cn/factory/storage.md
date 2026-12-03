---
navigation:
  title: 数据磁盘与运行内存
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

# 数据磁盘与运行内存

## 做一块能插入驱动器的盘

工作台可以制作外壳、1K 和 4K 元件，并把对应容量的元件与外壳无序封装。基本级序列装配器可节省外壳和低级元件的原料。16K、64K 的元件与封装需要赛特斯级，256K 和 1M 需要福鲁伊克斯级。高档元件由三枚前一档元件升级；封装时从 β 放入一枚元件，在 α 装壳，从 α 取成盘。完整材料见[生产路线](production.md)。

未初始化的空盘可以手持蹲下使用，拆回一只壳和一枚原容量元件。已初始化的卷保留身份与文件；扩容时准备新盘，原盘可继续装回驱动器。

## 启动盘、数据盘与内存卡

成型后打开驱动器，将第一块完整盘放入 A 槽，第二块放入 B 槽。A 挂载 `/os`，B 挂载 `/data`。盘的身份随物品保留，在同一存档中把原盘插回去可以重新读到原文件。打开 LoomShell，分别执行 `ls /os` 和 `ls /data` 检查两卷。

把**工厂内存卡**装入独立的内存插槽。1K 卡提供 1024 字节，内核与服务合计预留 640 字节；长工序需要更大的内存。可用 `print vm.alloc("buf", 16)` 检查工作内存，结束后执行 `print vm.free("buf")`。名为“集成工厂内存方块”的方块不能作为内存卡插入。

制作第一张内存卡的配面和完整脚本见[内存卡实习](../loom/card.md)。
