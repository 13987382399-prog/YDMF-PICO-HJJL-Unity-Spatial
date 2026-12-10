# 《星潭沉眠》Demo 实施与资产交接说明（v1.1 适配水彩重绘 01）

> 更新日期：2026-12-11  
> 对齐资产：Gloria `Gloria-Visual` 分支 commit `8ee3190`（`星潭沉眠-水彩重绘01`）  
> 对齐框架：PICO Spatial SDK `6.3.4`（Android Spatial / Kotlin + Compose）

---

## 1. 相对 v1.0 开发文档的关键技术修订

| 模块 | v1.0 原假设 | 实测结论 & 当前 Demo 实现 |
|---|---|---|
| **美术基调** | 暗色荧光低多边形洞穴 | 全面切换为 **Gloria 定稿日光水彩绘本风**（明亮青绿碧水 + 暖金沙底焦散 + 粉紫水母 + 银鱼 + 暖金光之人形） |
| **VST 渐进过渡（R1）** | `StageStyle.Progressive` 运行时插值 `immersion` | SDK 6.3 不支持运行时修改 `style`/`immersion`；现已改为 **单 `StageStyle.Mixed`**，真实房间 VST 常驻底层，通过水彩天空球与场景材质 `opacity: 0 ↔ 1` 实现入潭漫入与回归现实，并在回归后于真实房间残留 2 秒暖金微光花瓣 |
| **帧循环驱动** | `SpatialView(update = { _, dt -> })` | SDK 6.3 `SpatialView.update` 仅在 Compose 重组触发；现已改为 `content.subscribe(SceneEvents.Update::class.java)` 原生 72Hz ECS 帧循环 |
| **粒子系统** | 手写 600–900 个 Entity | 改用 SDK 原生 `ParticleComponent` 直接挂载 Gloria 透明 PNG（`09-气泡.png`、`10-微光粒子.png`），全场生物+特效稳控在预算内 |
| **3D 资产管线** | SGS 文生 3D / 手工建模 | 接入 **Tripo API 单件图生 3D + 运行时热替换**：`AssetLoader` 自动检测 `app/src/main/assets/models/*.glb`，放入即替换内置程序化水彩占位体 |

---

## 2. 本次 Demo 已落地的完整功能（12 状态闭环）

1. **`BOOT`**：首帧合规安全提示（3.5s 自动通过或手动确认）+ `HAND_TRACKING` / `SPATIAL_DATA` 权限申请 + 权限拒签柔和兜底（重试授权 / 射线模式）。
2. **`SCANNING`**：`PlaneTrackingManager` 识别 `FLOOR` / `WALL`，生成淡青荧光线框扫描网格，支持 `REAL / PARTIAL / FALLBACK` 三档归一化对齐 `floorY`。
3. **`HAND_CALIBRATION`**：`HandTrackingProvider` 26 关节实时追踪，渲染淡蓝半透明荧光掌心 + 五指尖微光，稳定 500ms 自动进入岸边（无手部环境 8s 自动兜底）。
4. **`SHORE`**：真实房间地面浮现水彩睡莲潭面与暖石藤蔓拱门，双手 `pinchValue > 0.9` 持续 100ms（或射线触发）潜入水潭。
5. **`DIVING`**：2s 入水转场（入水闷响 + 气泡爆发 + 无缝水彩穹顶 `0→1` 漫入 + BGM 交叉切入 800Hz 低通水下环境音）。
6. **`FLOATING`**：自由漂浮 60s 或完成 3 次有效划水后触发光球出现（提前 5s 光粒聚流与水母转向预兆）。
7. **`GUIDED`**：掌心 EMA 划水反向驱动 `worldRoot`（用户原地不动，防眩晕），三档划水反馈气泡与音效；`08-引导光球` 悬停前方 3.5m 随划水弹性脉动；沿 22m 河道平滑过渡「浅潭 → 深潭 → 秘境」三段水彩氛围与阻力；14 只水母避让（含掌心朝上静止 3s 吸引水母留下荧光环彩蛋）+ 3 群×12 条银鱼避让。
8. **`ARRIVAL`**：抵达 1.8m 暖金无五官光之人形（一臂距离 1.25m），轻柔文字提示“伸出双臂，拥抱它”。
9. **`EMBRACING`**：`EmbraceDetector`（掌距 0.30–0.85m、高度 1.05–1.65m、张臂防合掌、9 帧防抖 + 300ms 保持），顺序播放五阶无框 80% 透明疗愈字幕与升调泛音（第 3 阶人形双臂温柔微收回抱；中途收手自动冻结回 `ARRIVAL`，再抱无缝续播）。
10. **`BLOOM`**：第 5 阶结束后人形化为暖金光粒漫天扩散，全场景柔光升至峰值。
11. **`RETURNING`**：1.8s 内水彩穹顶 `1→0` 淡出回归真实房间，20% 暖金花瓣在真实房间内残留 2s 后消散。
12. **`ENDED`**：轻柔浮现“你已回到这里”，2s 后提供“再来一次 / 关闭应用”。

> **联调便捷功能**：视野下方内置极简半透明 `Demo` 工具条（可随时点击“隐藏”），支持一键「模拟划水」与「下一阶段 →」，方便在模拟器或短时间展示中快速遍历全部 12 个状态。

---

## 3. 接下来接 Tripo 精模的 3 步操作

1. 打开 `art-assets/tripo-refs/`，直接取 11 组已去背居中的 `*_tripo.png` 调 Tripo API 生成 `.glb`。
2. 按 `art-assets/tripo-refs/README-Tripo出模清单.md` 在 Blender 中核对米制尺度、将 `Metallic=0` / `Roughness=0.95`（或开启 `KHR_materials_unlit`）。
3. 把导出的 `cave_arch.glb`、`jellyfish.glb`、`fish.glb` 等丢入 `app/src/main/assets/models/`，重新 `./gradlew assembleDebug` 即可自动热替换，无需修改业务状态机代码。
