# Underwater World V3 · 星潭沉眠程序化水下空间

> **包名**：`com.yidianmofa.starpool.underwater.sea03`（双场景整合版 `v15b_living_ocean`）  
> **运行平台**：PICO OS 6（Spatial SDK 6.3）· PICO Emulator 6.3  
> **渲染管线**：Blender / Python 程序化生物与环境网格 + Filament ShaderGraphMaterial 自定义 GLSL ES 3.0 + 36 项 JVM 单元测试

---

## 最新里程碑：v15b Living Ocean 双场景整合体验

- **双场景即时启动与后台预加载**：`浅滩微光 (SHALLOW_REEF)` 并发协程先行秒开（模拟器首场景约 2s 就绪），`深水溯游 (DEEP_OCEAN)` 静默后台异步加载与 `Entity.clone()` 实例化复用。
- **12 骨骼原生座头鲸动作重制**（[rig_whale15.py](tools/v15b_living_ocean/rig_whale15.py)）：纠偏棘突弯曲、展平双叶尾鳍并重构 5 秒无缝循环胸尾鳍相位延迟动画。
- **《黑神话：悟空》风流动引路金丝**（[wisp15.py](tools/v15b_living_ocean/wisp15.py) + `v3_godrays.glsl`）：浅滩与深海双轨三维丝带随流轻拂，呈虚实渐变光束引领穿门与探索。
- **相机距离光学景深抽焦**（[optics.glsl](tools/v15b_living_ocean/optics.glsl)）：近景岩石/珊瑚/鱼群保持高频细节与焦散锐度，中远景随玩家靠近实时“抽焦变实”、远离柔化虚化。
- **近景海洋生物交互**：支持前景银鱼捕捉/拖拽伴游/散逃、蝠鲼俯冲、座头鲸鸣与海龟响应反馈及漂浮提示徽章。
- **极简半透明毛玻璃胶囊 UI & 全新 PICO 3D 分层图标**：贴合 PICO OS 6 中央视区下缘的分段切换与圆形功能按钮，并附带 `icon_3d_layer_0/1` 与 `ic_spatial_launcher`。
- **坂本龙一 × 久石让质感双轨配乐**：由 Suno V5 生成浅滩与深海两段纯音乐，经 [import_bgm15.py](tools/v15b_living_ocean/import_bgm15.py) 做 4 秒等功率正交交叉循环与 `-16 LUFS` 响度统一，支持场景切换动态交叉混音。
- **实机验证证据**：见 `evidence/v15b_living_ocean/`（含 `01-entry.jpg` ~ `04-reset.jpg`、`whale-rig-check.png`、`ic_spatial_launcher.png`、`runtime.log`）。

---

## 一、V2 基线 → V3 整改前后对比（同视角实机模拟器实拍）

| 目标参考图 | V2 失败基线 | V3.4 终版实机渲染（主视角） |
| :---: | :---: | :---: |
| ![参考图](references/target_reference.png) | ![V2 基线](evidence/stage5/01_front_polished.png) | ![V3 主视角](evidence/v3_final/08a_v3_full_front.png) |

| V3 完整场景 · 动态帧（鱼群/水母/海草/焦散/水面） | V3 仰视水面（Snell 窗口 + TIR + 金色高光） | V3 俯视海底（三层沙地 + 岩石碎石 + 暖金焦散） |
| :---: | :---: | :---: |
| ![V3 动态帧](evidence/v3_final/08b_v3_full_front_motion.png) | ![V3 仰视](evidence/v3_final/08c_v3_full_up.png) | ![V3 俯视](evidence/v3_final/08d_v3_full_down.png) |

---

## 二、六大技术美术整改项（TASK 01–06）

1. **TASK 01 · 三层细节解耦海底**：建立米级沙丘、厘米级非对称沙纹、毫米级抗锯齿细沙粒三层细节；通过 `causticsEnabled` 将沙地材质与动态焦散彻底解耦，关焦散下仍具备清晰细沙质感与自然距离衰减，无过曝死白。
2. **TASK 02 · Bézier 宽叶海草与统一流场**：彻底废弃针状草网格，改用 3D Cubic Bézier + 5 点凹弧截面 Ribbon、螺旋扭转与纵向叶脉；统一 3D Flow Field 驱动柔性形变（根部 100% 锚定、叶尖相位延迟摆动），配双面光照与背光次表面透光。
3. **TASK 03 · 多尺度水蚀岩石与棱面碎石**：废弃光滑椭球岩石，采用 3D Voronoi 断裂面 + 多尺度脊状侵蚀 + 局部凹蚀塑造自然轮廓；三平面矿物微颗粒、微法线、向阳藻类、空间粗糙度对比、埋沙接触遮蔽（Contact AO）与贴合地形高度的棱面碎石/细砾石群。
4. **TASK 04 · 多尺度水面与暖金焦散**：消除大面积白色云斑与六边形网格，改用黄金角非正交多尺度波浪 + 双层对向毛细波 + 物理 Snell 窗口与深绿松石 TIR；水面、海底、岩石、海草与生物共享统一光照方向 `uwSunDir()`；域扭曲波浪干涉焦散呈现细长连续的暖金色光纹，与冷青色水体形成鲜明冷暖对比。
5. **TASK 05 · 鱼类与水母精修**：鱼体实现橙金色背部与银白色腹部层次、贴合颅面金虹膜黑瞳孔眼睛、羽化鳍条，并独立验证弧形鳃盖呼吸、胸鳍划水微动、脊柱 S 波传播与摆尾；水母重构为淡紫上伞+暖桃粉褶皱裙边+高光泽湿凝胶高光+四叶草珊瑚色辐射腺体+16 条辐射管道+3D 三棱管体抗锯齿触须，触须根部与伞盖收缩边缘强绑定。
6. **TASK 06 · 空间构图与负空间**：前景大尺度宽叶海草与水蚀岩石形成左右空间框景，中景保留单一高视觉吸引力主体水母，右侧橙金/银白鱼群点缀，保留开阔中央沙道与负空间，远景通过 RGB Beer-Lambert 水体散射自然消失。

---

## 三、8 项独立 LookDev 资产验收实景（全部 PASS）

详细 5 轮视觉质检迭代记录见 [docs/V3_VISUAL_QA_REPORT.md](docs/V3_VISUAL_QA_REPORT.md)。

| # | 独立测试项 | 结论 | 实机截图预览 |
| :---: | :--- | :---: | :--- |
| **1** | 水面 Shader 独立测试 | **PASS** | ![水面](evidence/v3_lookdev/01_water_surface.png) |
| **2** | 关焦散沙地近景（`causticsEnabled = 0`） | **PASS** | ![关焦散沙地](evidence/v3_lookdev/02_sand_caustics_off.png) |
| **3** | 开焦散沙地近景（`causticsEnabled = 1`） | **PASS** | ![开焦散沙地](evidence/v3_lookdev/03_sand_caustics_on.png) |
| **4** | 单株海草正/侧及 FlowField 动态（t0 / t1 / t2） | **PASS** | [t0](evidence/v3_lookdev/04a_seagrass_front_side_t0.png) · [t1](evidence/v3_lookdev/04b_seagrass_motion_t1.png) · [t2](evidence/v3_lookdev/04c_seagrass_motion_t2.png) |
| **5** | 单块岩石近景、矿物材质与细砾石散落 | **PASS** | ![岩石近景](evidence/v3_lookdev/05_rock_closeup.png) |
| **6** | 单条鱼建模与四部位动画（t0 / t1 / t2） | **PASS** | [t0](evidence/v3_lookdev/06a_fish_closeup_t0.png) · [t1](evidence/v3_lookdev/06b_fish_motion_t1.png) · [t2](evidence/v3_lookdev/06c_fish_motion_t2.png) |
| **7** | 单只水母湿凝胶透明材质与收缩脉冲（t0 / t1 / t2） | **PASS** | [t0](evidence/v3_lookdev/07a_jellyfish_closeup_t0.png) · [t1](evidence/v3_lookdev/07b_jellyfish_pulse_t1.png) · [t2](evidence/v3_lookdev/07c_jellyfish_pulse_t2.png) |
| **8** | 完整场景 PICO Simulator 截图 | **PASS** | [主视角](evidence/v3_final/08a_v3_full_front.png) · [动态帧](evidence/v3_final/08b_v3_full_front_motion.png) · [仰视](evidence/v3_final/08c_v3_full_up.png) · [俯视](evidence/v3_final/08d_v3_full_down.png) |

---

## 四、高内聚、低耦合工程目录

```text
starpool-underwater-v3/
├── app-proj/
│   ├── app/src/main/
│   │   ├── java/com/yidianmofa/starpool/underwater/
│   │   │   ├── content/HomeStage.kt          # 模式路由（LookDev 1-7 & v3_full）
│   │   │   ├── v3/                           # V3 模块化运行时与 LookDev 场景
│   │   │   │   ├── WorldCoreV3.kt            # 场景模式、确定性地形与流场镜像
│   │   │   │   ├── EnvironmentBuilderV3.kt   # 天空/水面/沙地/岩石/海草/光柱解耦构建
│   │   │   │   ├── CreaturesV3.kt            # 单主体水母 + Boids 橙金鱼群系统
│   │   │   │   └── LookDevStageV3.kt         # 1–7 号独立资产验收测试场
│   │   │   └── v2/                           # V2 历史模块（保留便于对比回滚）
│   │   └── assets/
│   │       ├── models/v3_*.glb               # V3 程序化网格资产
│   │       └── underwater-v2.bundle          # Spatial Editor 打包的 V3 着色器材质包
│   └── editor-asset/UnderwaterContent/Sources/
│       ├── Assets/Shaders/v3/                # 7 个解耦 GLSL ES 3.0 着色器模块
│       │   ├── v3_common.glsl                # 统一太阳光、水体散射、流场与波浪焦散
│       │   ├── v3_water.glsl                 # 非正交多尺度水面、Snell/TIR 与光柱
│       │   ├── v3_seabed.glsl                # 三层细节沙地（causticsEnabled 解耦）
│       │   ├── v3_rock.glsl                  # 三平面矿物微颗粒、藻类与沙埋 Contact AO
│       │   ├── v3_seagrass.glsl              # FlowField 柔性形变与双面透光叶脉
│       │   ├── v3_fish.glsl                  # 鳃盖呼吸、胸鳍微动、脊柱波与橙金/银白层
│       │   └── v3_jellyfish.glsl             # 湿凝胶伞盖、四叶草腺体与绑定触须惯性
│       └── Scenes/V2Materials.usda           # ShaderGraphMaterial 节点图定义
├── tools/v3/                                 # 模块化资产构建与自动化 LookDev 采集脚本
│   ├── v3_common.py
│   ├── v3_seabed.py / v3_water_env.py / v3_rocks.py / v3_seagrass.py / v3_creatures.py
│   ├── v3_shaders_usda.py
│   └── capture_lookdev.sh
├── references/target_reference.png           # 目标视觉参考图（02-入水初见）
├── docs/V3_VISUAL_QA_REPORT.md               # 5 轮视觉质检迭代与 SDK 限制实录
└── evidence/
    ├── v3_lookdev/                           # 1–7 号独立 LookDev 实机截图（13 张）
    ├── v3_final/                             # 8 号完整场景多视角实机截图（4 张）
    └── stage5/01_front_polished.png          # V2 基线对比截图
```

---

## 五、快速构建、切换 LookDev 与复现验收

### 1. 重建单个或全部 V3 网格与着色器包
```bash
BLENDER="/Applications/Blender 5.3.app/Contents/MacOS/Blender"
for s in v3_seabed.py v3_water_env.py v3_rocks.py v3_seagrass.py v3_creatures.py; do
  "$BLENDER" --background --python "tools/v3/$s"
done
python3 tools/v3/v3_shaders_usda.py
pico-cli editor pack \
  --project app-proj/editor-asset/UnderwaterContent/UnderwaterContent.spatialproject \
  --target-app-root app-proj \
  --bundle-name underwater-v2 --format plain
```

### 2. 编译安装 APK（需 JDK 17 / 21）
```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
cd app-proj && ./gradlew assembleDebug
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3. 一键采集独立 LookDev（1–7）或完整场景（8）
```bash
# 单独重测某一项：water | sand | seagrass | rock | fish | jellyfish | full | all
./tools/v3/capture_lookdev.sh all
```

也可直接通过设备 `mode.txt` 切换模式：`lookdev_water`、`lookdev_sand_off`、`lookdev_sand_on`、`lookdev_seagrass`、`lookdev_rock`、`lookdev_fish`、`lookdev_jellyfish`、`v3_full`。
