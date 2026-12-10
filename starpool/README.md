# 《星潭沉眠》（StarPool）— PICO OS 6 水彩 3DGS 空间疗愈 Demo

> **包名**：`com.yidianmofa.starpool`  
> **运行平台**：PICO OS 6（Spatial SDK 6.3.4）/ PICO 4 Ultra / PICO Emulator 6.3.0  
> **视觉基准**：Gloria 水彩定稿资产（commit `8ee3190`）+ Apple SHARP / Niantic SPZ 重建 3DGS  

---

## 一、队友 1 分钟直接体验（免编译下载 APK）

前往 [**GitHub Releases (starpool-v0.1.0-demo)**](https://github.com/13987382399-prog/YDMF-PICO-HJJL-Unity-Spatial/releases/tag/starpool-v0.1.0-demo) 下载预编译安装包 `starpool-v0.1.0-demo-debug.apk`：

```bash
# 连接 PICO 4 Ultra 真机或开启 PICO Emulator 6.3.0 后执行：
adb install -r starpool-v0.1.0-demo-debug.apk
adb shell am start -n com.yidianmofa.starpool/.platform.LaunchActivity

# 如果使用 pico-cli：
pico-cli app install starpool-v0.1.0-demo-debug.apk
pico-cli app launch com.yidianmofa.starpool
```

---

## 二、核心体验亮点

1. **四幕原生 3D Gaussian Splatting 水彩空间**
   * **第一幕 · 山洞岸边**：石灰岩拱门、垂藤白花、粉绣球与清澈碧蓝水潭及水下卵石融合为同一套无缝连续 3DGS，自然羽化融入真实房间 MR 透视。
   * **第二幕 · 浅潭水母 & 深水溯游**：随划水在浅潭微光、深水石阶峡谷与秘境渐近三段水域流畅过渡，配合 3D 光球引导、气泡与游鱼互动。
   * **第三幕 · 光之秘境相拥**：张开双臂拥抱发光人形，进入五阶纯粹疗愈字幕，随后亮启花瓣弥散并柔焦回归现实。
2. **PICO OS 6 + visionOS 空间玻璃 UI**
   * 基于 PICO 原生 `Button` / `IconButton` / `PicoTheme`，统一深海半透明玻璃胶囊与顶部高光描边，严格遵守每幕**单一明确主行动按钮**（`开启旅程` / `潜入星潭` / `轻划前行` / `拥抱微光`）。
   * 疗愈拥抱期遵循零卡片零边框纯净文本规范；次要演示控制收拢在底部轻巧 `···` 折叠菜单内（含跳至下一幕、2D/3DGS 切换与重播）。
3. **48kHz 立体声空间疗愈音景**
   * 洞穴环境音、低通滤波水下冥想 BGM 无缝交叉淡化与卷积混响划水 / 升调疗愈音效。

---

## 三、实机 / 模拟器实拍预览

| 第一幕 · 山洞水潭一体 3DGS | 第二幕 · 浅潭水母 3DGS |
| :---: | :---: |
| ![第一幕岸边](art-assets/demo-captures-v3/01_岸边一体3DGS与新UI.png) | ![第二幕浅潭](art-assets/demo-captures-v3/02_浅潭3DGS与新UI.png) |

| 第二幕 · 深水溯游 3DGS | 第三幕 · 纯净疗愈字幕 |
| :---: | :---: |
| ![第二幕深水](art-assets/demo-captures-v3/03_深水3DGS与新UI.png) | ![第三幕疗愈](art-assets/demo-captures-v3/05_秘境拥抱纯净疗愈.png) |

---

## 四、本地编译与模拟器快捷调试

### 1. macOS 本地编译（需 JDK 21）

```bash
chmod +x build-demo.sh
./build-demo.sh
# 产物位置：app/build/outputs/apk/debug/app-debug.apk
```

单元测试（StateMachine 12 态流转、拥抱防抖检测、划水阻尼与疗愈文案规范）：

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
./gradlew testDebugUnitTest --console=plain
```

### 2. 界面折叠控制与 ADB 联调指令

* 界面底部轻点 **`···`** 可展开调试栏（跳至下一幕 / 切回 2D / 重播）。
* 也可通过 ADB 广播直接操控：

```bash
adb shell am broadcast -a com.yidianmofa.starpool.DEMO_CMD --es cmd next         # 推进一步
adb shell am broadcast -a com.yidianmofa.starpool.DEMO_CMD --es cmd swim         # 模拟一次划水
adb shell am broadcast -a com.yidianmofa.starpool.DEMO_CMD --es cmd toggle_3dgs  # 切换 3DGS / 2D 水彩
adb shell am broadcast -a com.yidianmofa.starpool.DEMO_CMD --es cmd reset        # 重置回第一幕岸边
```

---

## 五、工程目录结构

```text
starpool/
├── app/src/main/java/com/yidianmofa/starpool/
│   ├── scene/
│   │   ├── GaussianSplatWorld.kt   # PICO 原生 Entity.load(PLY) 四幕 3DGS 世界
│   │   ├── WatercolorWorld.kt      # 360° 水彩穹顶、2D 保底场景与亮启光罩
│   │   ├── StageContent.kt         # 主 ECS 循环、PICO+visionOS 玻璃 HUD 与广播控制
│   │   ├── Creatures.kt / LightBeing.kt / WaterFx.kt / AssetLoader.kt
│   ├── state/                      # ExperienceState & StateMachine（12 态单一真相源）
│   ├── perception/                 # RoomScan & HandTracking（26 关节手势与兜底射线）
│   ├── interaction/                # SwimEngine / OrbGuide / EmbraceDetector
│   ├── audio/                      # 48kHz 立体声平滑交叉淡化音景
│   └── config/                     # Tuning 参数与色彩体系
├── app/src/main/assets/
│   ├── splats/                     # act1_shore_unified.ply / act2_shallow.ply / act2_deep.ply / act3_sanctuary.ply
│   ├── textures/                   # 360° 无缝天空球、水彩精灵贴图
│   ├── audio/                      # BGM 与 12 条立体声 SFX
│   └── models/                     # Tripo GLB 精模热替换槽位
├── tools/watercolor_to_3dgs.py     # Apple SHARP 2D->3DGS 与 Niantic SPZ 处理脚本
├── docs/                           # 策划开发文档与交接说明
└── art-assets/demo-captures-v3/    # 模拟器全流程验收截图
```
