# IFN 0.2 — LoomShell / nano

## 中文

- 修复在 nano 输入 `E` 时触发背包快捷键、意外关闭编辑器的问题。
- 补全现在会解释函数的用途和返回值。nano 根据光标位置推荐关键字、作用域内的变量、类、方法和已引入的库成员。用 ↑↓ 选中候选，按 Tab 插入，或按 Alt＋数字直选。
- 按 IP 选择设备时可拖动旋转模型、滚轮缩放。选择方向会让对应面朝向玩家。输入 `.slot(` 可点选该面开放的物品槽，把实际槽号写入脚本。Mekanism、AE2 压印器和常见原版容器支持机器面板预览，其他设备显示端口槽位网格。

## English

- Fixed the inventory key closing nano when typing `E`.
- Completions now explain what functions do and what they return. Nano suggests keywords, in-scope variables, classes, methods and imported library members at the cursor. Select with the arrow keys and press Tab to insert, or use Alt + a number to pick a row.
- Select a device by IP to preview its model. Drag to rotate, scroll to zoom, or choose a direction to face that side. Type `.slot(` and click an accessible item slot to insert its index on that face. Mekanism machines, the AE2 Inscriber and common vanilla containers have machine panel previews. Other devices show a port slot grid.
