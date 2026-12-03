# IFN 贴图提示词清单 v0.1

> 配套：`docs/assets-v0.1.md`（贴图清单）、`docs/design-v0.1.md`（设计）。
> 用途：每条「提示词」直接喂文生图模型；生成后按 16×16 原生尺寸落盘。
> 资源根：`src/main/resources/assets/ifn/textures/`。本文只写相对路径，不碰资源目录。

**清单口径**：17 个方块条目 = 14 种方块，其中工厂路由器按 L3 / L6 / L9 / max 拆成 4 条；5 个物品条目。方块合计 43 张基础面贴图 + 1 张地板「已组网」变体；物品 5 张；另附 1 张等级徽章图集（图集不计入 5 张物品）。

## 0. 全局风格圣经

### 0.1 画布与像素规则

- 方块面 / 物品 / 徽章：**16×16 原生像素**；图集 64×16；动画 16×16/帧。
- 1 像素 = 1 设计单位，所有边落在整数像素；禁止半像素、抗锯齿、模糊、缩放插值。
- **平涂**：每个色块内部单色；禁止渐变、柔和过渡、噪点、笔刷纹理、照片纹理。
- **明暗 2–3 阶**：每种材质从 `#15191E` / `#2A3038` / `#3A4048` / `#6B6F76` 里取 **2–3 个实色阶**，不允许第 4 阶。`#15191E` 兼作轮廓与最深凹槽，不另算一阶。
- **轮廓线深色**：每个实体形状外沿 1px `#15191E`；不用纯黑，不加外发光。
- **无写实光影**：只用 1px 硬边凹槽 / 凸边（凹槽暗、凸边亮）；不烘焙光照方向、不画投影、不画 AO、不画镜面反射。
- **可平铺**：四方连续纹理四边必须能对上；跨边元素在左/右、上/下留同样像素；不允许只在一条边有高光/阴影。
- **无文字**：16×16 不写字母、数字、logo；档位用灯珠数量 / 形状区分。
- **视角**：正投影平面贴图；不是 3D 渲染、不是等距视角、不带透视。

### 0.2 调色板

| 角色 | Hex | 用法 |
|---|---|---|
| 轮廓 / 最深阴影 | `#15191E` | 1px 外轮廓、凹槽底、缝隙；替代纯黑 |
| 深青灰底 | `#2A3038` | 大面积底色、暗面、机箱主体 |
| 中青灰 | `#3A4048` | 面板、凸起面、次级结构 |
| 暖灰 | `#6B6F76` | 螺栓、把手、1px 高光；只做小面积 |
| 青绿暗光 | `#35B09A` | 低功率灯、绝缘层、外圈、已组网外沿 |
| 青绿亮光 | `#40C0FF` | 灯芯、数据流、已组网主光 |
| 琥珀 | `#FFB020` | 能量输出、警告、最高档点缀；只做小面积 |

规则：

- 一张图里主色不超过 3 种，发光色不超过 2 种；琥珀不超过总像素 5%（max 档路由器与徽章例外）。
- 禁止纯黑 `#000000`、纯白 `#FFFFFF`、正红 / 正绿 / 紫、列表外的饱和色。
- 发光只画「灯芯 + 1px 外圈」两阶；不画渐变光晕、bloom、lens flare。
- 金属不画反射；用色阶 + 1px 边表达。

### 0.3 提示词拼装与生成参数

每条提示词 = `GLOBAL+` + 本条「主体提示词」+ `GLOBAL-`；物品再加 `ITEM+`。

**GLOBAL+**

```text
Minecraft 16x16 pixel art texture, flat solid color fills, hard pixel edges, 1px dark outline #15191E, 2-3 shade steps per material, no anti-aliasing, no gradients, no dithering, no realistic lighting, no ambient occlusion, no cast shadow, no perspective, no 3D render, orthographic flat view, seamless tileable edges, restricted palette #2A3038 #3A4048 #6B6F76 #35B09A #40C0FF #FFB020, no text, no letters, no numbers, no logo, no watermark
```

**GLOBAL-**

```text
gradient, smooth shading, soft shadow, glow bloom, lens flare, blur, anti-aliasing, 3D render, isometric, perspective, photorealistic, metallic reflection, noise, grain, text, letters, numbers, logo, watermark, off-palette colors, pure black, pure white, oversaturated neon
```

**ITEM+**（仅物品）

```text
single item icon, transparent background, centered, readable at 16x16, 1px dark outline, no background, no drop shadow, no frame
```

生成流程：

1. 先出大图，再 **nearest-neighbor** 降到 16×16；禁止 bicubic / Lanczos。
2. 缩完检查：① 色板有没有越界；② 3×3 拼贴有没有缝；③ 缩到 16px 还能不能读出主体。
3. 可平铺自检：把图 offset 8px 后拼 3×3；接缝出现亮线 / 暗线 / 半截图案就重画。

### 0.4 面的约定（重要）

| 面数 | 文件 | 共用规则 |
|---|---|---|
| 1 面 | `xxx.png` | **六面共用同一张**；图上不许有只能朝上 / 朝前的标记 |
| 2 面 | `xxx_front.png` / `xxx_side.png` | 前脸专用；`side` 用于其余五面 |
| 3 面 | `xxx_front.png` / `xxx_side.png` / `xxx_top.png` | 前脸专用；`side` 用于左右后；`top` 用于上下 |

- **「可平铺、六面可共用」的准确含义**：单面块一张图六面共用；多面块除前脸外，侧 / 顶底图能互换复用，且每张都按无方向平铺画。
- 所有 `side` / `top` 不烘焙方向光；前脸不重复，但四边要收干净，拼到相邻方块不出现半截图案。
- 四档路由器的 `side` / `top` **用同一张图复制四份**（文件名按档位分开），只换 `front`；不要每档重画侧板，否则风格会漂。

### 0.5 生成后验收

- [ ] 16×16 下主体一眼能认出来；不靠文字。
- [ ] 颜色只来自 0.2 调色板；没有渐变 / 第 4 阶。
- [ ] 1px 轮廓完整；没有半截轮廓、没有外发光。
- [ ] 可平铺面 offset 8px 拼 3×3 无接缝。
- [ ] 同一族（路由器四档、能源进/出、驱动器/内存槽）骨架一致，只换约定内的变量。

## 1. 方块（17 条）

> **本节所有方块都按 0.4 执行：可平铺、六面可共用。** 单面块六面同一张；多面块除前脸外，侧 / 顶底图互换复用；前脸四边收干净。

### B01 工厂机壳

- **文件**：`block/factory_casing.png`
- **尺寸**：16×16，1 张，**六面共用**
- **主体**：工业机箱填充板。1px 深色外框；四角各 1px 暖灰螺栓；中央 8×8 凹槽面板，凹槽内再嵌 4×4 凸起平板；上下各一条 1px 横向散热缝。整体左右 / 上下对称，无方向。
- **配色**：底 `#2A3038`；凸面 `#3A4048`；螺栓 / 1px 凸边 `#6B6F76`；凹槽 / 外框 `#15191E`。无发光。
- **必须避免**：文字 / logo；方向性高光；四角不对称；外框断线；超过 3 阶；把凹槽画成渐变；把机壳画成亮色主角。
- **提示词**：`dark industrial machine casing filler panel, 1px inset frame, four 1px hex bolts at corners, recessed 8x8 center plate with a smaller 4x4 raised plate inside, two 1px horizontal vent slits at top and bottom, perfectly symmetrical, no glow, quiet background block`
- **平铺 / 共用**：四方连续；六面共用同一张；图上不允许有上下之分。

### B02 工厂路由器 L3

- **文件**：`block/factory_router_l3_front.png` / `block/factory_router_l3_side.png` / `block/factory_router_l3_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：控制器模块前面板。四档共用骨架：1px 外框；四角 1px 螺栓；上区 y=3–4 一排四个 2×2 灯位（左边缘 x=1 / 5 / 9 / 13）；中区 y=7 / 9 / 11 三条 1px 横向散热槽（x=3–12）；下区左侧 4×2 网口（x=3–6，y=13–14）、右侧 1px 琥珀状态点（x=12，y=13）。**L3 只点亮第 1 个灯位，整颗 2×2 用 `#35B09A` 单阶，不点亮芯；另外三个灯位保持暗槽。**
- **配色**：底 `#2A3038`；面板 `#3A4048`；螺栓 / 网口舌片 `#6B6F76`；暗槽 `#15191E`；点亮灯 `#35B09A`；琥珀仅 1px 状态点 `#FFB020`。
- **必须避免**：写 "L3" / "8/16/32/128"；改骨架；多点灯；用 `#40C0FF`（L3 不用亮芯）；红色；光晕；透视；四档各画一套风格。
- **提示词**：`factory router front panel, industrial dark metal, four 2x2 lamp sockets in a row across the upper half, only the leftmost socket lit dim teal #35B09A, other sockets dark, three horizontal vent slits, one 4x2 network port bottom-left, one 1px amber status dot bottom-right, four corner bolts, flat symmetric layout`
- **side / top 共用提示词**：`factory router side, vertical heat-sink ribs, one 1px cyan power dot at the bottom center, dark industrial metal, seamless left-right`；`factory router top, cross-shaped heat-sink grooves, four corner bolts, dark industrial metal, four-way symmetric`。这两张四档共用，只改文件名，不按档位重画。
- **平铺 / 共用**：前脸专用；`side` 用于左右后，`top` 用于上下；侧 / 顶底均按无方向平铺。

### B03 工厂路由器 L6

- **文件**：`block/factory_router_l6_front.png` / `block/factory_router_l6_side.png` / `block/factory_router_l6_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：骨架与 B02 完全相同（灯位位置、散热槽、网口、螺栓都不动）。**点亮第 1、2 个灯位；每个 2×2 灯的上排 2 像素 `#40C0FF`、下排 2 像素 `#35B09A`。** 第 3、4 个灯位保持暗槽。
- **配色**：同 B02；新增亮芯 `#40C0FF`。
- **必须避免**：改骨架；点 3 个以上；全灯同色；用琥珀描灯；让未点灯位也发亮。
- **提示词**：`same factory router front panel as L3, identical chassis and vents, first two of four 2x2 lamp sockets lit, each lit lamp has a bright cyan #40C0FF top row and a teal #35B09A bottom row, the remaining two sockets dark, no text`
- **side / top**：直接复制 B02 的 `side` / `top` 成 L6 文件名，不重新生成。
- **平铺 / 共用**：同 B02。

### B04 工厂路由器 L9

- **文件**：`block/factory_router_l9_front.png` / `block/factory_router_l9_side.png` / `block/factory_router_l9_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：骨架与 B02 完全相同。**点亮第 1、2、3 个灯位；每个 2×2 灯全部 `#40C0FF`，并在灯位正下方加 1px `#35B09A` 光溢（2 像素宽）。** 第 4 个灯位保持暗槽。
- **配色**：同 B02；主光 `#40C0FF`，光溢 `#35B09A`。
- **必须避免**：改骨架；四灯全亮（那是 max）；光溢画成渐变；琥珀；灯位之间连成一条亮带。
- **提示词**：`same factory router front panel as L3, identical chassis and vents, first three of four 2x2 lamp sockets fully lit bright cyan #40C0FF, a 1px teal #35B09A glow spill directly below each lit lamp, the fourth socket dark, no text`
- **side / top**：复制 B02 的文件，不重新生成。
- **平铺 / 共用**：同 B02。

### B05 工厂路由器 max

- **文件**：`block/factory_router_max_front.png` / `block/factory_router_max_side.png` / `block/factory_router_max_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：骨架与 B02 完全相同。**四个灯位全部点亮，全部 `#40C0FF`；灯排下方加一条 1px `#FFB020` 琥珀横线（x=1–14，y=6）。** 这是四档里唯一带琥珀的档位，也是唯一四灯全亮的档位。
- **配色**：同 B02；主光 `#40C0FF`；琥珀横线 `#FFB020`；灯位暗槽不再出现。
- **必须避免**：改骨架；只点 3 个；琥珀画成大块；给灯加光晕；把 max 画成另一套外形。
- **提示词**：`same factory router front panel as L3, identical chassis and vents, all four 2x2 lamp sockets fully lit bright cyan #40C0FF, one 1px amber #FFB020 horizontal underline below the lamp row, no text, no extra lamps`
- **side / top**：复制 B02 的文件，不重新生成。
- **平铺 / 共用**：同 B02。四档放在一起时，外形、槽位、网口位置必须严丝合缝，只允许「亮灯数量 + 发光强度 + max 的琥珀横线」变化。

### B06 工厂 DHCP 单元

- **文件**：`block/factory_dhcp_front.png` / `block/factory_dhcp_side.png` / `block/factory_dhcp_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：与路由器同一机箱家族，但前脸换成「端口 + 地址池」。上区一个 5×4 网口（x=5–9，y=3–6），口内两排共 8 个 1px 琥珀触点；中区 1px 分隔槽；下区 3×3 地址池网格（x=5–9，y=9–13），9 个 1px 暗槽里亮 2 个青绿点 + 1 个琥珀点；右侧两颗 1px 状态灯（上青绿 `#35B09A`、下琥珀 `#FFB020`）；四角螺栓。
- **配色**：底 `#2A3038`；面板 `#3A4048`；网口壳 / 螺栓 `#6B6F76`；触点 `#FFB020`；亮槽 `#40C0FF` / `#35B09A`；暗槽 `#15191E`。
- **必须避免**：照抄路由器的四灯排；文字 "DHCP"；地址池画成 4×4 以上；琥珀大面积；红色；渐变。
- **提示词**：`factory DHCP module front panel, same dark industrial chassis as the router, one 5x4 RJ45-style port with two rows of tiny amber pins in the upper half, a 3x3 grid of address sockets in the lower half with two cyan and one amber lit sockets, one cyan link LED and one amber activity LED on the right, four corner bolts, no text`
- **side / top**：`side` 用两条横向散热槽 + 底部 1px 琥珀短线（与路由器侧板区分）；`top` 用路由器顶底同款十字散热槽，中心加 1px 琥珀点。
- **平铺 / 共用**：前脸专用；`side` 左右后共用；`top` 上下共用；两张都按无方向平铺。

### B07 能源仓输入端口

- **文件**：`block/energy_hatch_in_front.png` / `block/energy_hatch_in_side.png` / `block/energy_hatch_in_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：**凹形进线口**。正面中央 8×8 圆形插座（x=4–11，y=4–11）：1px 外轮廓、1px 机加工外圈、1px 青绿内圈、1px 深腔；深腔里 3 个 1px 暖灰触针（12 点、4 点、8 点方向）；正中心 2×2 `#40C0FF` 能量芯。四角各 1px 螺栓。
- **配色**：外圈 / 螺栓 `#6B6F76`；面板 `#3A4048`；底 `#2A3038`；内圈 `#35B09A`；芯 `#40C0FF`；深腔 `#15191E`。**输入只用青绿，不用琥珀。**
- **必须避免**：画成凸形插头；琥珀；喇叭 / 扬声器；光晕；电缆拖到方块外；文字；渐变。
- **提示词**：`energy input hatch front, recessed circular 8x8 three-pin socket, machined warm-gray outer ring, teal #35B09A inner ring, deep dark cavity, three warm-gray prongs inside, small 2x2 cyan #40C0FF core glow, four corner bolts, flat industrial face, no amber`
- **side / top**：`side` 用两段竖向导管肋 + 1px 青绿竖线；`top` 用散热槽 + 中心 1px 青绿点。输入侧 / 顶底都只带青绿。
- **平铺 / 共用**：前脸专用；`side` 左右后共用；`top` 上下共用。

### B08 能源仓输出端口

- **文件**：`block/energy_hatch_out_front.png` / `block/energy_hatch_out_side.png` / `block/energy_hatch_out_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：**凸形出线口**，与 B07 同尺寸、同位置、同骨架，只把凹槽改成凸台：正面中央 8×8 圆形凸台，1px 外轮廓、1px 暖灰凸边、1px 琥珀外圈、中心 2×2 琥珀芯；凸台外沿 3 个 1px 暖灰出线针（12 点、4 点、8 点方向）。四角螺栓。
- **配色**：凸台 / 螺栓 `#6B6F76`；面板 `#3A4048`；底 `#2A3038`；外圈 / 芯 `#FFB020`；深缝 `#15191E`。**输出只用琥珀，不用青绿。**
- **必须避免**：画成凹形插座（那是输入）；青绿；红色；光晕；文字；把 3 根针画成电缆。
- **提示词**：`energy output hatch front, raised circular 8x8 three-pin plug, warm-gray machined boss, amber #FFB020 outer ring and 2x2 amber core, three short warm-gray pins around the boss, four corner bolts, same chassis as the input hatch but convex, no cyan`
- **side / top**：`side` 用与输入同款导管肋，但 1px 竖线换琥珀；`top` 用同款散热槽，中心 1px 琥珀点。
- **平铺 / 共用**：前脸专用；`side` 左右后共用；`top` 上下共用。与 B07 并排时，外形一凹一凸、颜色一青一琥珀，不看文字也能分。

### B09 工厂驱动器

- **文件**：`block/factory_drive_front.png` / `block/factory_drive_side.png`
- **尺寸**：16×16 × 2 张
- **主体**：**优先直接给 AE2 驱动器贴图改色，不新画结构**；本条提示词只在需要补前脸差异时用。前脸保持 AE2 驱动器的双列横向磁盘插槽节奏：暗色机箱、两列插槽、暖灰把手、每列一颗 1px 青绿状态灯；前脸差异只加「底部 1px 青绿横条 + 右下 1px 琥珀活动点」。侧面沿用 AE2 驱动器侧板的散热肋，只换色板。
- **配色**：机箱 `#2A3038` / `#3A4048`；插槽内 `#15191E`；把手 `#6B6F76`；状态灯 `#35B09A` / `#40C0FF`；活动点 `#FFB020`。
- **必须避免**：AE2 logo / 文字；改变插槽列数或结构；超过两列；青绿铺满整面；渐变；把驱动器画成内存条。
- **提示词**：`factory drive front, recolor of a Minecraft AE2-style drive face, two columns of horizontal disk bays, dark industrial housing, warm-gray handles, one tiny cyan status LED per bay, a 1px cyan bar along the bottom edge, one 1px amber activity dot at bottom-right, no logo, no text`
- **side**：`factory drive side, AE2-style ribbed vent side panel recolored to the factory palette, no logo, seamless left-right`。
- **平铺 / 共用**：前脸专用；`side` 用于其余五面。改色时保留原图的行尾 / 像素网格，不重采样。

### B10 工厂内存插槽

- **文件**：`block/factory_memory_slot_front.png` / `block/factory_memory_slot_side.png`
- **尺寸**：16×16 × 2 张
- **主体**：**与驱动器同机箱骨架、同插槽结构，只做改色 + 1px 卡扣细节，不新增结构**。前脸沿用 AE2 驱动器的双列横向磁盘插槽：机箱同 B09；每列插槽上下沿加 1px 琥珀卡扣线；插槽内 1px 深色；每列右侧一颗 1px 青绿活动灯；四角螺栓。侧面复用驱动器侧板散热肋，只把底部 1px 强调线换成琥珀。
- **配色**：机箱 `#2A3038` / `#3A4048`；插槽 `#15191E`；卡扣 `#FFB020`；活动灯 `#40C0FF`；把手 / 螺栓 `#6B6F76`。
- **必须避免**：文字 "RAM"；改变插槽方向 / 列数 / 结构；琥珀铺满；彩虹色；正红；画成 CPU 插座；渐变。
- **提示词**：`factory memory slot front, same dark industrial housing and same two-column horizontal disk-slot geometry as the drive, recolor only, 1px amber #FFB020 latch lines along the top and bottom of each column, one tiny cyan activity LED per column, four corner bolts, no structural change, no text`
- **side**：`factory memory slot side, drive-style ribbed vent panel recolored with a 1px amber accent line at the bottom, no logo, seamless left-right`。
- **平铺 / 共用**：前脸专用；`side` 用于其余五面。与 B09 并排时结构完全一致，只靠主强调色（青绿 vs 琥珀）和卡扣线区分。

### B11 工厂控制器面板

- **文件**：`block/factory_controller_panel_front.png` / `block/factory_controller_panel_side.png` / `block/factory_controller_panel_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：机器主面板。1px 外轮廓 + 1px 中灰边框，围出 12×10 屏幕（x=2–13，y=2–11）；屏幕内只画抽象仪表：三条长度不同的 1px 青色横条、一条 1px 水平总线串起三个 1px 节点、右上 1px 琥珀告警点；屏幕底部 1px 中灰收边。**不写任何可读文字。** 主面板 / 副面板共用这一张，机器 UUID 不体现在贴图上。
- **配色**：边框 `#3A4048`；屏幕底 `#15191E`；数据条 / 节点 `#40C0FF`；次级线 `#35B09A`；告警点 `#FFB020`；外轮廓 `#15191E`。
- **必须避免**：可读文字 / 代码 / 数字；Windows 或 AE2 logo；窗口标题栏；高光 / 玻璃反光；超过 3 条数据条；蓝屏画面（蓝屏是 GUI，不是方块贴图）。
- **提示词**：`factory controller panel front, 1px dark bezel around a 12x10 dark screen, abstract cyan dashboard: three 1px horizontal bars of different lengths, one 1px horizontal bus line linking three 1px nodes, one 1px amber alert dot at top-right, no readable text, flat pixel UI, industrial housing`
- **side / top**：`side` 用机箱竖肋 + 顶部 1px 青绿光条；`top` 用十字散热槽 + 四角螺栓。两者都不带屏幕内容。
- **平铺 / 共用**：前脸专用；`side` 左右后共用；`top` 上下共用。两块面板在同一控制器上并排，贴图完全一致即可。

### B12 集成工厂地板

- **文件**：`block/integrated_factory_floor_top.png` / `block/integrated_factory_floor_side.png` / 变体 `block/integrated_factory_floor_top_online.png`
- **尺寸**：16×16 × 2 张 + 1 张已组网变体
- **主体（未组网顶面）**：四向对称的工业地板。四边各 1px 深色分格缝（相邻两块拼起来是 2px 缝）；中央 10×10 凸起钢板；四角各 1px 暖灰螺栓；正中心 4×4 凹槽格栅（1px 深色格 + 1px 中灰筋）。整体左右、上下、对角都对称。
- **主体（已组网顶面）**：同底板，把中心格栅换成 **2px 宽青色数据总线十字**：x=7–8 从 y=0 通到 y=15，y=7–8 从 x=0 通到 x=15；总线外沿 1px `#35B09A`；四边中点的深色分格缝在总线经过处断开，保证相邻两块的地板总线接得上。**不加箭头、不加文字。**
- **主体（侧面）**：顶部 2px 中灰唇边 + 1px 暖灰高光；中部 8px 竖向散热肋；底部 2px 深色收边。只要求左右可平铺，上下是方块边界。
- **配色**：底 `#2A3038`；凸板 `#3A4048`；螺栓 / 高光 `#6B6F76`；缝 / 格栅 `#15191E`；已组网总线 `#40C0FF` + `#35B09A` 外沿。
- **必须避免**：箭头 / 方向标；单向渐变；光路在离边 1px 处断掉；斜线主纹；暗角；四边花纹不一致；文字；把已组网画成整块发光板。
- **提示词（未组网顶面）**：`seamless industrial factory floor tile, 1px dark seam on all four edges, 10x10 raised metal plate, four 1px corner bolts, 4x4 recessed center grate, perfectly four-way symmetric, flat dark teal-gray metal, no glow, no arrows, no text`
- **提示词（已组网顶面）**：`same factory floor tile with a 2px cyan #40C0FF data bus running along the center lines x=7-8 and y=7-8 to all four edge midpoints, 1px teal #35B09A outline on the bus, the dark edge seam opens with a 2px gap exactly where the bus crosses so adjacent tiles connect, four-way symmetric, no arrows, no text`
- **提示词（侧面）**：`factory floor side edge, 2px top lip, 1px warm-gray highlight, 8px vertical heat-sink ribs, 2px dark bottom shadow, seamless left-right, flat industrial metal`
- **连接纹理的考虑（地板四方连续）**：
  - 四边中点的缝 / 灯路坐标必须一致；最稳的做法是整张图做 D4 对称（左右、上下、对角都对称），旋转 90° 也能拼。
  - 已组网十字必须**走到边**，不能留 1px 安全边；相邻两块在边中点对接，缺 1px 就会断。
  - 地板中轴 = 方块中心（x=8 / y=8）；线缆中轴也落在方块中心，铺上去时两者对齐，不会一个偏左一个偏右。详细线缆中轴见 B13。

### B13 集成工厂线缆

- **文件**：`block/integrated_factory_cable_core.png` / `block/integrated_factory_cable_side.png` / `block/integrated_factory_cable_flow.png`
- **尺寸**：16×16 × 2 张 + 1 张动画流动态（16×16/帧，8 帧竖排 16×128）
- **透明底**：三张都按 **cutout 透明背景** 画；透明区不画任何东西。如果实现是整格方块，落盘时把透明区填 `#2A3038`，中轴、带宽、亮线一律不动。
- **主体（芯 / 端面）**：正中心 8×8 方形截面（x=4–11，y=4–11），外圈 1px `#15191E`，内圈 1px `#2A3038` 护套，1px `#35B09A` 绝缘层，中心 2×2 `#40C0FF`。四周全透明。
- **主体（侧 / 沿长度）**：正中心一条 8px 高横向带（y=4–11），上下全透明；带内从外到内：1px `#15191E` 轮廓 / 1px `#2A3038` 护套 / 1px `#35B09A` 绝缘 / 2px `#40C0FF` 芯（y=7–8）。沿 U（左右）无缝；V（上下）严格对称。
- **主体（流动态）**：带结构与 `side` 完全一致，只让 2px 芯里的亮段动：每帧把 2px 亮段沿 U 平移 2px，8 帧循环；亮段跨 x=15→0 必须接上。256 频道是逻辑容量，**不画成 256 个点 / 数字**。
- **配色**：护套 `#2A3038`；绝缘 / 外沿 `#35B09A`；芯 / 流光 `#40C0FF`；轮廓 `#15191E`。线缆不用琥珀。
- **必须避免**：箭头 / 流向标；文字 "256"；把透明区填成白 / 灰；中轴偏到一边；流动态改带宽；亮段在帧边界跳变；渐变光晕；把线缆画成粗管道。
- **提示词（芯）**：`Minecraft cable end cap, centered 8x8 square cross-section on transparent background, 1px dark outline, 1px dark jacket, 1px teal #35B09A insulation, 2x2 bright cyan #40C0FF core, nothing outside the cross-section`
- **提示词（侧）**：`Minecraft cable side texture, centered 8px horizontal band on transparent background, 1px dark outline, 1px dark jacket, 1px teal #35B09A insulation, 2px bright cyan #40C0FF core along the exact center line, seamless along the length, symmetric across the axis, no arrows`
- **提示词（流动态）**：`same centered 8px cable band on transparent background, animated data flow, 2px bright cyan pulses moving along the center core with a hard 2px step per frame, 8-frame loop, seamless wrap at the texture edge, no arrows, no text`
- **线缆中轴的考虑**：
  - 所有四个侧面共用同一张 `side`，由模型旋转 90°；中轴必须正好落在方块中心（2px 芯在 y=7–8，带中心 8.0），旋转后仍在中心，不会偏。
  - U 方向是长度方向：图案必须左右无缝；流动态的亮段在 x=15→0 处要接上，不能出现半截亮段。
  - V 方向是对称方向：y=4/11 轮廓、y=5/10 护套、y=6/9 绝缘、y=7–8 芯；左右镜像也不变。
  - 端面 `core` 只用于线缆两端；侧图用于四个长面；流动态是侧图的动画变体，不是第四种几何。
- **平铺 / 共用**：`side` 四侧共用；`core` 两端共用；均为无方向平铺。

### B14 池化控制器

- **文件**：`block/pooled_controller_front.png` / `block/pooled_controller_side.png` / `block/pooled_controller_top.png`
- **尺寸**：16×16 × 3 张
- **主体**：池化控制面板。前面板竖向排三条 2px 宽状态条（左 / 中 / 右各一条，y=3–10）：左条 `#35B09A` 低水位、中条 `#40C0FF` 中水位、右条 `#40C0FF` 高水位；右条底部 1px `#FFB020` 溢出刻度；三条底部由 1px 横向总线连接（y=13）；四角螺栓；顶部 1px 暖灰唇边。
- **配色**：底 `#2A3038`；面板 `#3A4048`；状态条 `#35B09A` / `#40C0FF`；溢出 `#FFB020`；螺栓 / 唇边 `#6B6F76`；槽 `#15191E`。
- **必须避免**：文字 / 百分比；4 条以上状态条；红色；渐变进度条；画成屏幕 UI（屏幕是 B11）；琥珀大面积。
- **提示词**：`pooled factory controller front, three vertical 2px status meters in a row, teal and cyan fills, one 1px amber overflow tick at the bottom of the right meter, a 1px horizontal bus line linking the meters near the bottom, four corner bolts, dark industrial faceplate, no text, no percentages`
- **side / top**：`side` 用机箱竖肋 + 底部 1px 青绿短线；`top` 用十字散热槽 + 四角螺栓。
- **平铺 / 共用**：前脸专用；`side` 左右后共用；`top` 上下共用。

### B15 池化合成存储

- **文件**：`block/pooled_crafting_storage_front.png` / `block/pooled_crafting_storage_side.png`
- **尺寸**：16×16 × 2 张
- **主体**：2×3 共六个存储仓格（居中排布）；每格 1px 深色外框、`#3A4048` 内腔、底部 1px 青绿状态条；其中一格右下加 1px 琥珀备用点；顶部 1px 暖灰把手；四角螺栓。
- **配色**：机箱 `#2A3038` / `#3A4048`；仓格 `#15191E`；状态条 `#40C0FF`；备用点 `#FFB020`；把手 / 螺栓 `#6B6F76`。
- **必须避免**：文字 / 容量数字；10 个以上仓格；红色；渐变；画成硬盘 / SSD 实物；每格都点琥珀。
- **提示词**：`pooled crafting storage front, six storage cell bays in a centered 2x3 grid, each bay with a 1px cyan status bar at the bottom, one 1px amber spare indicator in one cell, a warm-gray handle at the top, four corner bolts, dark industrial housing, no text, no capacity numbers`
- **side**：`pooled crafting storage side, industrial casing with two horizontal vent slots and a 1px cyan accent, seamless left-right`。
- **平铺 / 共用**：前脸专用；`side` 用于其余五面。

### B16 池化并行单元

- **文件**：`block/pooled_parallel_unit_front.png` / `block/pooled_parallel_unit_side.png`
- **尺寸**：16×16 × 2 张
- **主体**：四条竖向 1px 并行通道（等距排开，y=3–10），每条通道顶部 1px 琥珀同步点；四条通道在底部汇入一条 4px 横向总线（y=12），汇合处 2×2 `#40C0FF` 亮芯；四角螺栓。
- **配色**：机箱 `#2A3038` / `#3A4048`；通道 / 汇合芯 `#40C0FF`；同步点 `#FFB020`；螺栓 `#6B6F76`；槽 `#15191E`。
- **必须避免**：文字；箭头；5 条以上通道；通道不汇合；画成柱状图（那是 B14）；红色；渐变。
- **提示词**：`pooled parallel unit front, four vertical 1px cyan lanes entering a single 4px horizontal bus at the bottom, each lane with a tiny 1px amber sync dot at the top, a 2x2 bright cyan junction core at the merge point, four corner bolts, dark industrial faceplate, no text, no arrows`
- **side**：`pooled parallel unit side, industrial casing with two horizontal vent slots and a 1px amber accent, seamless left-right`。
- **平铺 / 共用**：前脸专用；`side` 用于其余五面。

### B17 内存方块

- **文件**：`block/memory_block_front.png` / `block/memory_block_side.png`
- **尺寸**：16×16 × 2 张
- **主体**：正面中央 10×10 陶瓷封装（居中对齐），封装内 4×4 深色存储格；四条 1px 青绿走线从中心向封装四边放射；封装右上角 1px 琥珀点；左右两侧各 4 个 1px 暖灰引脚（y=4 / 6 / 8 / 10）；四角螺栓。
- **配色**：机箱 `#2A3038` / `#3A4048`；封装 `#3A4048`；存储格 / 走线槽 `#15191E`；走线 `#40C0FF` / `#35B09A`；琥珀点 `#FFB020`；引脚 / 螺栓 `#6B6F76`。
- **必须避免**：文字 "RAM" / "MEM"；引脚超过每侧 4 个；红色；渐变；写实 PCB 照片；和物品「内存卡」画成同一个东西。
- **提示词**：`memory block front, centered 10x10 ceramic chip package, 4x4 grid of dark memory cells, four 1px cyan traces radiating from the die to the package edges, one 1px amber corner dot, four 1px warm-gray pins on each side, four corner bolts, dark industrial housing, no text`
- **side**：`memory block side, industrial casing with two horizontal vent slots and a 1px cyan line, seamless left-right`。
- **平铺 / 共用**：前脸专用；`side` 用于其余五面。

## 2. 物品（5 条）

> 拼法：`GLOBAL+` + 主体提示词 + `GLOBAL-` + `ITEM+`。全部 **16×16、透明背景、正投影、无底座、无投影**。
> 物品不适用可平铺：用 `GLOBAL+` 时把 `seamless tileable edges` 换成 `isolated object`，其余不变。
> 物品只画一个对象；「可叠加」是玩法，不在图标上画数量。

### I01 工厂磁盘

- **文件**：`item/factory_disk.png`
- **尺寸**：16×16，1 张（1K–256K 全容量共用）
- **主体**：加固型磁盘 cartridge，横向 12×11：左上角 1px 缺口；上部 2px 暖灰卷帘；中部 6×4 空白标签区（不写字）；右下 1px 青绿活动灯；底部 3 个 1px 琥珀金手指；整体 1px 深色轮廓。
- **配色**：壳体 `#2A3038` / `#3A4048`；卷帘 / 标签 `#6B6F76`；金手指 `#FFB020`；活动灯 `#40C0FF`；轮廓 `#15191E`。
- **透明底 / 识别点**：背景全透明；剪影是「横长方形 + 底部金手指 + 顶部卷帘」，缩到 16px 仍像磁盘，不像方块。
- **必须避免**：容量文字 "1K / 256K"；品牌 logo；写实硬盘盘片；3D 透视；投影；背景；超过 3 阶。
- **提示词**：`single Minecraft item icon of a rugged factory disk cartridge, front view, 12x11 dark metal body with a 1px notch at the top-left, 2px warm-gray shutter at the top, blank label area with no text, tiny cyan activity LED at the bottom-right, three 1px amber connector pins at the bottom, 1px dark outline, transparent background, readable at 16x16`

### I02 内存卡

- **文件**：`item/memory_card.png`
- **尺寸**：16×16，1 张（1K–256K 全容量共用）
- **主体**：小型内存卡，竖向 9×12：左上角切角 / 缺口；底部 5 个 1px 琥珀边缘触点；中部 4×4 深色芯片，芯片上 2 条 1px 青绿走线；右上 1px 琥珀写保护点；1px 深色轮廓。
- **配色**：卡体 `#2A3038` / `#3A4048`；触点 / 写保护点 `#FFB020`；芯片 `#15191E`；走线 `#40C0FF`；轮廓 `#15191E`。
- **透明底 / 识别点**：背景全透明；剪影是「竖卡片 + 底部金手指 + 切角」，和磁盘的横向轮廓分开。
- **必须避免**：SD / microSD logo；容量文字；蓝色塑料；3D 透视；投影；背景；把金手指画成 8 个以上。
- **提示词**：`single Minecraft item icon of a small memory card, 9x12 vertical card, notched top-left corner, five 1px amber edge contacts at the bottom, dark 4x4 chip with two 1px cyan traces, one 1px amber write-protect dot at the top-right, 1px dark outline, transparent background, readable at 16x16`

### I03 程序数据

- **文件**：`item/program_data.png`
- **尺寸**：16×16，1 张
- **主体**：三块斜向错位的「数据板」叠成一摞：每块 8×8，暗色板面，1px 青绿 / 青色电路边；最上面一块中心 2×2 `#40C0FF` 亮芯、右上 1px 琥珀角点；下面两块只露出边缘。整体 1px 深色轮廓。
- **配色**：板面 `#2A3038` / `#3A4048`；边 / 走线 `#35B09A` / `#40C0FF`；亮芯 `#40C0FF`；琥珀角点 `#FFB020`；轮廓 `#15191E`。
- **透明底 / 识别点**：背景全透明；剪影是「三张错位方块叠放」，读作数据堆栈，不读作书 / 披萨 / 单个方块。
- **必须避免**：文字；二进制 0/1；超过 3 层；半透明渐变；模糊；背景；投影。
- **提示词**：`single Minecraft item icon of a stack of three offset data plates, three dark metal squares with 1px teal-cyan circuit edges, the top plate has a 2x2 bright cyan core and one 1px amber corner pixel, the lower plates only show their edges, 1px dark outline, transparent background, readable at 16x16, no text, no binary digits`

### I04 IP 配置器

- **文件**：`item/ip_configurator.png`
- **尺寸**：16×16，1 张
- **主体**：手持配置工具，竖向 10×11：上部 6×4 青绿屏幕，屏内两条抽象 1px 横条；中部 2×2 琥珀旋钮；右下 4×3 网口 + 4 个 1px 琥珀触点；左下 1px 青绿状态灯；**不画天线**；1px 深色轮廓。
- **配色**：机身 `#2A3038` / `#3A4048`；屏幕底 `#15191E`；屏内线 `#40C0FF`；旋钮 / 触点 `#FFB020`；网口壳 `#6B6F76`；状态灯 `#35B09A`。
- **透明底 / 识别点**：背景全透明；剪影是「手持盒子 + 网口 + 旋钮」，和无线终端的「天线 + 大屏 + 键盘」分开。
- **必须避免**：文字 / IP 数字；手机外形；天线（那是 I05）；3D 透视；投影；背景；琥珀铺满。
- **提示词**：`single Minecraft item icon of a handheld IP configurator, 10x11 dark industrial body, small 6x4 cyan screen with two abstract 1px rows, amber 2x2 rotary dial, 4x3 RJ45 port with four tiny amber pins at the bottom-right, one 1px teal status LED, no antenna, 1px dark outline, transparent background, readable at 16x16, no text`

### I05 无线终端

- **文件**：`item/wireless_terminal.png`
- **尺寸**：16×16，1 张
- **主体**：手持无线终端，竖向 9×12：上部 7×6 青绿屏幕，屏内三条抽象 1px 横条；右上 2px 短天线，顶端 1px 青色；下部 3×2 暖灰键盘；右下 1px 琥珀电源灯；左上 1px 青绿信号条；**不画网口**；1px 深色轮廓。
- **配色**：机身 `#2A3038` / `#3A4048`；屏幕底 `#15191E`；屏内线 `#40C0FF`；天线 `#6B6F76` + `#40C0FF` 顶端；键盘 `#6B6F76`；电源灯 `#FFB020`；信号条 `#35B09A`。
- **透明底 / 识别点**：背景全透明；剪影是「大屏 + 天线 + 键盘」，和 IP 配置器的「网口 + 旋钮」一眼分开。
- **必须避免**：文字 / 信号数字；手机 logo；网口（那是 I04）；长天线；3D 透视；投影；背景。
- **提示词**：`single Minecraft item icon of a handheld wireless terminal, 9x12 dark industrial body, 7x6 cyan screen with three abstract 1px rows, a short 2px antenna with a cyan tip at the top-right, 3x2 warm-gray keypad, one 1px amber power LED, one 1px teal signal bar, no RJ45 port, 1px dark outline, transparent background, readable at 16x16, no text`

## 3. 附录：等级徽章图集（不计入 5 张物品）

- **文件**：`gui/tier_badges.png`
- **尺寸**：64×16，横向 4 帧，每帧 16×16（L3 / L6 / L9 / max）
- **主体**：四枚同一形状的六边形徽章，12×12，1px 深色轮廓、`#2A3038` 底、1px `#3A4048` 内边；每枚竖向四个 2×2 灯位（y=3–4 / 6–7 / 9–10 / 12–13）；L3 亮 1 格、L6 亮 2 格、L9 亮 3 格、max 亮 4 格并在最外加 1px `#FFB020` 琥珀环。**不写 "L3/L6/L9/MAX"。**
- **配色**：徽章 `#2A3038` / `#3A4048`；灯位暗槽 `#15191E`；点亮 `#35B09A` → `#40C0FF`；max 环 `#FFB020`。
- **必须避免**：文字 / 罗马数字；四档不同形状；超过 4 个灯位；红色；渐变；抗锯齿；白底。
- **提示词**：`Minecraft GUI icon atlas, four 16x16 hexagonal tier badges in a horizontal 64x16 strip, identical badge shape, four 2x2 pip sockets on each badge, 1/2/3/4 pips lit from teal #35B09A to cyan #40C0FF, the fourth badge has a 1px amber #FFB020 outer ring, transparent background, 1px dark outline, no text, no letters, no numbers`
- **用途**：tooltip 与小图标；不参与方块面渲染。图集不适用可平铺，用 `GLOBAL+` 时删掉 `seamless tileable edges`。

## 4. 数量核对与交付

| 项 | 条目 | PNG 文件 |
|---|---|---|
| 方块（含路由器四档） | 17 | 44 |
| 物品 | 5 | 5 |
| 图集附录 | 1 | 1 |
| **合计** | **22 + 1 附录** | **50** |

- 方块 44 张 = 43 张基础面贴图 + 1 张地板「已组网」顶面变体。
- 路由器 12 张 = 4 张 `front` + 4 张 `side` + 4 张 `top`；`side` / `top` 实际只画一次，复制四份换文件名。
- 驱动器 / 内存插槽走 AE2 改色，实际绘制量低于表面张数。
- 线缆流动态是 1 张 16×128 竖排动画（8 帧），不是 8 张独立贴图。
- 建议出图顺序（照 `assets-v0.1.md` 的优先级）：① 地板、线缆、机壳、控制器面板、工厂磁盘、内存卡；② 路由器四档、DHCP、驱动器、内存槽、能源进 / 出；③ 池化三件、内存方块、无线终端、徽章图集。
