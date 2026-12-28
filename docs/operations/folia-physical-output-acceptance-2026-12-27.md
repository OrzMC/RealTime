# Folia 26.3 物理输出验收（一次性实例，2026-12-27）

> 状态：**PASS** · 日期 2026-12-27（Asia/Shanghai）· 被测构建 `0.12.0-SNAPSHOT`（main `10aa3c8`）
> 回答的问题：**RealTime 的讲台 → 比较器 → 红石线 → 红石灯在 Folia 上到底亮不亮？**
> 此前的真机物理输出证据只在 Paper 上测过（[analog acceptance](analog-acceptance-2026-11-25.md) 明确写了
> "the analog write path itself was measured on Paper only"）；本报告补上 Folia 这一半。

## 环境

| 项 | 值 |
|---|---|
| 服务端 | **Folia 26.3-31**（`ver/26.3.x@78a3f62`，2026-12-12，`folia-26.3-31.jar`，sha256 `c6c4db65…b349a086e` 已校验） |
| Java | Temurin 25.0.5 |
| 被测插件 | `RealTime-0.12.0-SNAPSHOT.jar`（main `10aa3c8` 重新构建，2,385,508 B，sha256 `e9958a94…35d71938`） |
| 实例 | 一次性、离线模式、独立端口/RCON/目录；测试后不再使用（不触碰任何在用的服务器） |
| 物理探针 | 一个一次性 `PhysicalProbe` 插件（`folia-supported: true`），在 region 线程上读实际方块状态并写 `server.log` |

`PhysicalProbe` 只**读取**世界状态（不替 RealTime 写任何东西）：

- 红石线：`RedstoneWire#getPower()`（原版红石传播算出的 0–15 强度）；
- 红石灯：`Lightable#isLit()`；
- 比较器：`Powerable#isPowered()`；
- 讲台：block data 的 `has_book=true`。

## 夹具与步骤

- 预置 `plugins/RealTime/data/devices.yml`（schema v7）：一台 `second` 精度钟，6 个槽位
  `x = 0, 6, 12, 18, 24, 30`，`y = 100`，`z = 0`，`world: world`，`enabled: true`。
- 启动后通过 RCON `forceload add` 加载槽位所在区块（x=0/16/32，z=0）——启动瞬间区块未加载时插件按设计
  跳过（见下方计数），加载后自动补写。
- RealTime 自己建出 6 个带书讲台；探针在每个槽位旁搭实际电路：

```
x       x+1                x+2                     x+2 (y-1)
讲台 → 比较器(facing=west) → 红石线(压在灯上) → 红石灯
```

  比较器的 `facing` 是输入端（指向讲台），输出端朝东进入红石线。
- 探针从启用后第 320 tick 起每 10 tick（0.5 秒）采样一次，持续约 42 秒，共 **492 条采样**（每槽位 82 条）。
  每条采样记录采样时刻（Asia/Shanghai）、`wirePower`、`lampLit`、`comparatorPowered`、讲台 block data。

## 结果

**492 / 492 条采样全部与墙钟精确一致**：

| 槽位 | 位数 | 采样数 | `wirePower == 数字 + 1` | `lampLit` | `comparatorPowered` | 讲台 `has_book` |
|---|---|---:|---:|---:|---:|---:|
| 0 | 时十位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |
| 1 | 时个位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |
| 2 | 分十位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |
| 3 | 分个位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |
| 4 | 秒十位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |
| 5 | 秒个位 | 82 | 82 / 82 | 82 / 82 | 82 / 82 | 82 / 82 |

- **六位同时精确匹配**，例：`02:18:52` → 数字 `0,2,1,8,5,2` → 读到的红石线强度
  `1,3,2,9,6,3`（= 数字 + 1），灯全部 `lit=true`。
- 秒个位逐秒跟随（`02:18:35 → 6`，`36 → 7`，`37 → 8`，`38 → 9`，`39 → 10`，`40 → 1` … `02:19:16 → 7`），
  每次整秒翻转都被采样到，**没有滞后错位**。
- 日志摘录（`server.log`，同一秒内六槽位）：

```
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=0 t=02:18:52 wirePower=1 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=1 t=02:18:52 wirePower=3 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=2 t=02:18:52 wirePower=2 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=3 t=02:18:52 wirePower=9 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=4 t=02:18:52 wirePower=6 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
[02:18:52 INFO]: [PhysicalProbe] PROBE sample slot=5 t=02:18:52 wirePower=3 lampLit=true comparatorPowered=true lectern=minecraft:lectern[facing=north,has_book=true,powered=false]
```

RealTime 自身诊断（停机前 `/rtime status`）：

```
钟：1 台（开着 1 台）· 槽位：6
输出检查：75 · 未加载区块跳过：27 · 过期配置：0
变化：67 · 无变化：8 · 非法方块：0 · 写入失败：0
讲台：放置 6 · 书页写入 6
```

- `未加载区块跳过 27` 全部发生在 `forceload` 之前（启动初期区块未加载），随后区块加载事件触发补写，
  之后没有跳过；这正是文档描述的行为。
- `server.log` 中**没有** `Thread failed main thread check`、线程归属报错、异常或 ERROR。

## 结论与边界

- **Folia 26.3-31 上，RealTime 的物理红石输出实测可用**：插件只写讲台书页（`setPage` →
  `signalPageChange`），比较器读数、红石线传播和红石灯点亮都由 Folia 的同 region 原版红石 tick 完成。
  之前的「analog 写路径只在 Paper 上测过」缺口已补齐。
- 仍然成立的 Folia 边界（普通 Folia 限制，不是 RealTime 缺陷）：
  1. **设备与下游电路必须在同一个 region**：Folia 没有跨 region 的红石/方块交互；本夹具六个槽位与电路
     都在同一批已加载区块里（跨越 chunk 0–2，仍在同一 region 内）。
  2. **命令方块在 Folia 上被禁用**：不要用命令方块做触发/观察方（`/rtime` 这类插件命令不受影响，
     但 Folia 禁用 `data`/`tag` 等一批命令，见 [Folia FAQ](https://docs.papermc.io/folia/faq/)）。
  3. **槽位所在区块需要保持加载**（`forceload` / 常驻区块 / 玩家附近）：未加载时插件按设计跳过，
     区块加载后自动补写。
  4. 本报告只实测了 **Folia 26.3-31**；上游红石行为或版本变化后应重跑。

## 复现要点

1. 用 `fill.papermc.io` 取 Folia 26.3 stable 构建并校验 sha256；准备独立目录、`eula=true`、
   离线模式与 RCON。
2. 预置 `data/devices.yml`（6 槽位 `second` 钟），把当前 `main` 构建出的 `RealTime-0.12.0-SNAPSHOT.jar`
   放进 `plugins/`，并用一个小探针插件在 region 线程按上述布局搭电路并采样。
3. 启动完成后 `forceload add 0 0` / `16 0` / `32 0`，等待探针采样 ≥ 30 秒，核对
   `wirePower == 墙钟数字 + 1`、`lampLit=true`、无线程检查报错。
