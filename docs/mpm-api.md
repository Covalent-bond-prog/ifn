# LoomOS MPM · Java API v1

An IFN addon registers native LoomScript functions, shell tools and factory endpoints through `RegisterMpmPackagesEvent` on `NeoForge.EVENT_BUS`. The logical server posts this event once at startup, including singleplayer. Compile against the IFN JAR for your target version and declare `ifn` as a dependency in your mod metadata. Optional integrations should register only when their owning mod is loaded.

附属模组监听逻辑服务器启动时发出的 `RegisterMpmPackagesEvent`。每个包声明稳定 ID、版本、说明、环境常量和函数列表。仅提供控制接口的方块也可登记为厂内设备，接上工厂线缆后由厂内 DHCP 寻址。注册监听器使用 NeoForge 游戏事件总线。

```java
import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "example")
public final class ExampleTools {
    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        event.device(ResourceLocation.parse("example:adjustable_machine"));
        var speed = new MpmPackage.Function("speed", "<ip> <rpm> — set speed",
                2, 16, true, true, (context, args) -> {
                    if (!(context.device(args.getFirst()) instanceof AdjustableMachine machine))
                        throw new IOException("E_MACHINE_TYPE");
                    long rpm;
                    try { rpm = Long.parseLong(args.get(1)); }
                    catch (NumberFormatException e) { throw new IOException("E_SPEED"); }
                    if (rpm < 0 || rpm > machine.maxRpm()) throw new IOException("E_SPEED");
                    machine.setRpm(rpm);
                    machine.setChanged();
                    return rpm;
                });
        event.register(new MpmPackage("example_motor", "1.2.0", "Adjustable motor",
                Map.of("UNIT", "rpm"), List.of(speed)));
    }
}
```

`AdjustableMachine` represents the addon's own block entity. The function constructor arguments after help are arity, compute units, root-only, expose-as-shell-tool, and handler. Every function is exported by the library. A library-only function uses `shellTool = false`. Shell and script calls pay the declared compute cost, enforce arity and permissions, then run the same handler on the server tick thread. Keep handlers synchronous and short. Inputs are immutable strings. Integer LS values retain all 64 bits in decimal form. A handler returns a string, long, boolean, or null and can report a domain error using `IOException`.

包 ID 与函数名使用小写 ASCII 字母开头，后续可含数字、字母和分隔单词的单下划线。包 ID 全局唯一，建议以自家模组 ID 开头。一个包导出一个库，其版本供 `mpm info` 查询。环境常量使用大写键，工具和常量共用包前缀，例如 `EXAMPLE_MOTOR__SPEED` 与 `EXAMPLE_MOTOR__UNIT`。声明中的重复名称会触发注册错误。示例中前一个 `true` 指需要 root，后一个 `true` 指同时导出 Shell 工具。

| Declaration | Result in LoomOS |
| --- | --- |
| Package | `mpm info example_motor` |
| Shell tool | `example_motor.speed 192.168.0.20 300` |
| Executable variable | `$EXAMPLE_MOTOR__SPEED 192.168.0.20 300` |
| Library | `import "/os/lib/mpm/example_motor.mpm" as motor;` |
| Function | `motor.speed("192.168.0.20", 300);` |
| Session shorthand | `mpm index`, then e.g. `mpm info @1`, `@1.speed ...`, `import "@1" as motor;` |

MPM builds its catalog from installed server mods. It mounts tool and library descriptors read-only on every boot volume, including existing volumes. Removing an addon and restarting removes its exports. Custom environment values stay on the boot disk. Index numbers follow sorted package IDs for the current mod set. Use `mpm import @1` to generate a stable declaration for a saved script. LoomOS exposes these libraries to native LS, EXL, JS and the compatibility interpreter. ME pattern-provider recipes use their own order callback instruction set.

`context.device(ip)` resolves an addressed, loaded endpoint on the invoking factory's local bus at execution time. The addon validates its block entity type, machine state, valid parameter range and any additional machine-specific permissions. The first bundled example, `mek_fission`, adapts Mekanism Generators when present.

## Bundled libraries

Use `mpm index` to discover packages and `mpm info <name>` for arguments. Device queries cost 4 CU. Addresses come from `devices` on the same factory bus. Inventory and tank indices start at zero.

| Package | Availability | Functions |
| --- | --- | --- |
| `html` | Built in | `escape`, `heading`, `paragraph`, `header`, `cell`, `row`, `table`, `page`. Escaped text and restricted HTML fragments up to 8192 UTF-8 bytes, 4 CU per call. No browser or network access. |
| `git` | Built in | `init`, `commit`, `restore` require root and 64 CU. `status`, `log`, `show`, `export` cost 16 CU. |
| `dfs` | Factory | `id`, `status`, `capacity`, `used` cost 4 CU. `list` and `read` cost 8 CU. `write` and `remove` require root and 16 CU. Each local node stores 32 flat files, 4096 bytes per file and 16384 bytes total. |
| `modular_routers` | Modular Routers | `item`, `count`, `full`, `modules`, `interval`, `batch`, `eco`, `redstone`, `energy`, `capacity` |
| `apoth_spawner` | Apothic Spawners | `entity`, `delay`, `stat`. Try `apoth_spawner.stat 192.168.0.9 spawn_count`. Initial health is an integer percentage. |
| `hostile_neural` | Hostile Neural Networks | `kind`, `slots`, `item`, `count`, `energy`, `capacity`, `runtime`, `redstone`. `failure` and `mode` require a simulation chamber. |
| `thermal` | Experimental Thermal Expansion adapter | `type`, `active`, plus side-specific `energy`, `capacity`, `slots`, `item`, `count`, `tanks`, `fluid`, `amount`, `tank_capacity`. Tested with a NeoForge capability fixture only. |
| `immersive_engineering` | Immersive Engineering | `type`, sided resource queries, `side(ip, face)` and `set_side(ip, face, mode)` for LV/MV/HV capacitors and wooden or metal barrels. |
| `oritech` | Oritech | `type`, sided resource queries, `active`, `progress`, `inputs`, `input`, `set_input(ip, mode)` on processing machines. |

### Machine controls

The two machine control packages use the same sided queries as Thermal. Pass an IP and a world face (`up`, `down`, `north`, `south`, `east`, `west`). Add a slot index for `item` or `count`, or a tank index for `fluid`, `amount` or `tank_capacity`. Each query reads the NeoForge capability exposed on that face. A missing capability returns `E_NO_PORT`. For IE multiblocks, address the individual block carrying the desired port.

Both setters cost 16 CU and require root. They return the selected mode, including when it was already set. `immersive_engineering.set_side 192.168.0.12 east output` uses the capacitor's own selector. Valid modes are `input`, `output` and `none`. Barrels accept only `up` or `down`. `oritech.set_input 192.168.0.14 fill_evenly` distributes items among input slots. Alternatives are `fill_left_to_right` and `sided`. `inputs` returns the number of input slots. Machines with fewer than two return `E_SINGLE_INPUT` on changes. `progress` uses basis points from 0 to 10000. `active` uses Oritech's recent work signal.

两个库只随对应模组加载。先用 `devices` 查本厂 IP，查询消耗 4 CU。两项设置都需要 root 权限并消耗 16 CU。重复设置会保持目标模式。沉浸工程的电容器可切换六个面，储液桶只允许上下两面。奥瑞科技多输入槽设备支持顺序、均分和分面进料。进度以万分比返回。错误方向、模式和槽位分别返回 `E_SIDE`、`E_MODE` 和 `E_SLOT`。

For real-device regression tests, place NeoForge 1.21.1 versions of Immersive Engineering, Oritech and Oritech's dependencies in a separate directory. Run `gradlew -PloomGameTest -PloomMpmMods=path/to/mods runLoomServer` and check for `IFN_MPM_PORTS_OK immersiveengineering=true oritech=true`. Running without the mod directory exercises absence checks.

A repository is a virtual directory. Run `git.init /jobs` once and `git.commit /jobs/demo.ls "First run"` after saving a file. Each commit snapshots one file and retains previous versions of the others. Use `HEAD`, `HEAD~1` or a unique 7–40 digit hexadecimal ID with `show` or `restore`. Restore rejects unsaved changes. The `.loomgit` history uses the volume's ordinary space, with limits of 32 commits and 16 KiB. `export` returns a Git fast-import stream for `refs/heads/main`, also limited to 16 KiB. Use the script result for long exports because the production terminal clips long messages. There is no host process or remote repository access.

## LoomOS K0

[The K0 terminal](loomvm/guest.md) ships with `git` on the per-session `/home` overlay and `html`. In the game bridge, `MpmRegistry.guest(factory, playerId)` also binds the registered packages and the factory volumes. The server checks the machine, boot disk, registry and required permissions when payment completes. A compiler worker receives only a copy of the index and generated sources. Live handlers stay on the server thread. The [game terminal](loomvm/production.md) uses K0 with a per-process disk binding. JS passes text and scalar arguments to `mpm.call`. Factory services use reserved `std/` names and keep package indices stable.

K0 mounts read-only LS wrappers under `/os/lib/mpm`. Imports bind to full package names during compilation. `mpm.call("package.function", ...)` accepts zero to four text arguments and returns text. Use `text.decimal(n)` for numbers passed into K0 calls and `text.number(s)` to parse numeric results. Shell tools can accept more arguments. For native calls, keep mutation receipts at or below 40 UTF-8 bytes so that the preflight reservation covers the complete result. A missing package, denied call or handler error raises `E_MPM` in LS. The shell displays the specific diagnostic.
