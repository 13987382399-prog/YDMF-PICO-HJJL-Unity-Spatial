# Underwater World V3 — 独立资产 LookDev 与视觉质检报告

- **目标参考图**：`references/target_reference.png`（《星潭沉眠》水彩定稿 `02-入水初见.png`）
- **对比基线**：`evidence/stage5/01_front_polished.png`（V2 未通过版本）
- **运行验证环境**：PICO Emulator 6.3（`emulator-5554`，`pico-cli capture screenshot --spatial --size 1920x1080`）

---

## 一、5 轮视觉质检迭代总览

| 测试编号 | 资产 / 验收项 | R1 | R2 (V3.1) | R3 (V3.2) | R4 (V3.3) | R5 (V3.4) | 关键根因与修复 |
| :---: | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **Test 1** | 水面 Shader | FAIL | FAIL | FAIL | **PASS** | **PASS** | 修正加载同步、黄金角非正交多尺度波浪消除格子纹、移除宽泛 `pow(sunAlign,18)` 彻底消除左上角白斑并改为毛细波锐利金色高光。 |
| **Test 2** | 关焦散沙地近景 | **PASS** | **PASS** | **PASS** | **PASS** | **PASS** | `causticsEnabled=0` 彻底解耦；去除近景 `floor()` 块状噪点与高度阈值误触发暗斑。 |
| **Test 3** | 开焦散沙地近景 | FAIL | **PASS** | **PASS** | **PASS** | **PASS** | 改用双层域扭曲波浪干涉零点丝状焦散，暖金色光纹与冷青色波谷高对比、节点紧致。 |
| **Test 4** | 单株海草正/侧/动态 | FAIL | **PASS** | **PASS** | **PASS** | **PASS** | 定位 Filament `materialVertex` 原始 `uv0.y` 未翻转根因，改用 `1.0 - uv0.y` 锁死根部并驱动叶尖流场摆动；三帧锁定相机验证真实位移。 |
| **Test 5** | 单块岩石近景及材质 | FAIL | FAIL | FAIL | FAIL | **PASS** | 去除尖刺细分与过大微法线扰动（`6.8 -> 2.15`）、改用宏法线投影双岩顶焦散、按实时地形高度贴地摆放 58 颗 3–6cm 棱面细砾石与 10 颗棱面碎石并强化埋沙 Contact AO。 |
| **Test 6** | 单条鱼建模与呼吸动画 | FAIL | FAIL | FAIL | FAIL | **PASS** | 修正 `v3FishVert` 由 `localPos.x` 计算脊柱坐标彻底根除凸眼畸变、微调眼球贴合颅面露出金虹膜+黑瞳孔、放大弧形鳃盖呼吸扩张与鳃裂阴影动态并平滑过渡鱼鳞。 |
| **Test 7** | 单只水母透明与收缩 | FAIL | FAIL | FAIL | **PASS** | **PASS** | 修正顶点 `1.0 - uv0.y` 并强绑定触须根部到伞盖收缩边缘（零脱离）、内凹四叶草腺体 SDF 替代独立圆环、触须改 3D 三棱管体消除侧扁虚线、拉高色调饱和度呈现淡紫+暖桃粉湿凝胶光泽。 |
| **Test 8** | 完整场景实机截图 | — | — | — | **PASS** | **PASS** | 6 大构图与动态验收项全部通过；V3.4 抬升主体水母 `+0.22m` 并加宽褶皱口腕丝带进一步优化剪影层次。 |

---

## 二、实测 PICO Spatial SDK / 平台限制与资产开销

1. **Filament 顶点 vs 片元 UV 翻转差异**：
   - 在编译产物 `.CacheData/MaterialCache/*.mat` 中，`fragment` 阶段经由 `getTextureCoordinate0()` 自动执行 `FLIP_UV_ATTRIBUTE`，而 `vertex` 阶段直接读取 `material.uv0.xy`（原始 glTF V，未翻转）。所有依赖 V 轴权重的顶点形变（海草根到尖、水母伞顶到触须）必须在顶点着色器显式执行 `1.0 - uv0.y`。
2. **渲染管线限制**：
   - 无延迟渲染 SSAO / 真实屏幕空间折射；岩石落地遮蔽通过精确地形埋入 + 沙地解析 Contact AO + 岩石底部沙埋裙边渐变联合实现。
   - 水母使用单 Pass `TRANSPARENT`（`depthWrite = false`）渲染，复杂重叠角度存在标准透明排序约束。
   - 模拟器实拍未录 `.mp4` 录像，动态验证以锁定相机多帧序列（`t0 / t1 / t2`）实测像素位移为准。
3. **V3.4 网格资产体积记录**：
   - `v3_rocks.glb`: **5.1 MB**（含高细分水蚀主岩 + 14×8 细砾石 + 7×8 棱面碎石；真机 72/90Hz 压测时建议对远景岩降细分至 `subdiv=3` 并分级实例化细砾石）
   - `v3_seagrass_forest.glb`: **1.0 MB**（单 Draw Call 合并全部海草丛）
   - `v3_seabed.glb`: **644 KB**
   - `v3_jellyfish_hero.glb`: **425 KB**（含 3D 三棱管体抗锯齿触须与高细分口腕）
   - `v3_ocean_surface.glb`: **352 KB**
   - `v3_fish_hero.glb`: **51 KB**（10 条共享网格、独立材质相位参数）
   - `v3_sky_dome.glb`: **53 KB** · `v3_godrays.glb`: **2.3 KB**

---

## 三、非阻塞可继续精修留项

- 完整场景主视角（`evidence/v3_final/08a_v3_full_front.png`）中，主体水母 3D 空间无穿插，但最底端约 15% 的触须末梢在 2D 投影剪影上仍轻度掠过左中景岩石顶部，可后续进一步增大触须向右水流漂移角度。
- 参考图中的交互「引导光球」属于业务叙事功能，按本轮不新增功能的整改约束未加入。
