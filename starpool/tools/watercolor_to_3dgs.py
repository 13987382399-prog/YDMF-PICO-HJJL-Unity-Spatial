#!/usr/bin/env python3
"""
《星潭沉眠》平面水彩原画 -> 真 3DGS (.ply / PICO .spz) 自动化管线
基于 Apple SHARP (ml-sharp) 单图秒级 3D Gaussian Splatting + Niantic SPZ v2 (RDF->RUB) 压缩

用法:
  PYTHONPATH=/tmp/ml-sharp/src python3 tools/watercolor_to_3dgs.py
"""

from __future__ import annotations

import os
import subprocess
import sys
import time
from pathlib import Path

import numpy as np
from PIL import Image
import torch
import torch.nn.functional as F
from plyfile import PlyData, PlyElement

# 允许直接加载本地克隆的 Apple ml-sharp
SHARP_SRC = Path("/tmp/ml-sharp/src")
if SHARP_SRC.exists() and str(SHARP_SRC) not in sys.path:
    sys.path.insert(0, str(SHARP_SRC))

from sharp.models import PredictorParams, create_predictor
from sharp.utils import color_space as cs_utils
from sharp.utils.gaussians import (
    Gaussians3D,
    convert_rgb_to_spherical_harmonics,
    unproject_gaussians,
)

PROJ_ROOT = Path("/Users/simon/Library/CloudStorage/GoogleDrive-gxinxing2014@gmail.com/我的云端硬盘/pico 比赛/starpool")
ORIG_DIR = PROJ_ROOT / "art-assets" / "originals"
REFS_DIR = PROJ_ROOT / "art-assets" / "tripo-refs"
OUT_ASSETS_DIR = PROJ_ROOT / "app" / "src" / "main" / "assets" / "splats"
OUT_ART_DIR = PROJ_ROOT / "art-assets" / "3dgs"
TMP_PLY_DIR = Path("/tmp/starpool_3dgs_ply")
CHECKPOINT_PATH = Path("/tmp/sharp_cache/sharp_2572gikvuh.pt")
PLY_TO_SPZ_BIN = Path("/tmp/niantic-spz/build/ply_to_spz_pico")


def pick_device() -> torch.device:
    if torch.cuda.is_available():
        return torch.device("cuda")
    if hasattr(torch.backends, "mps") and torch.backends.mps.is_available():
        return torch.device("mps")
    return torch.device("cpu")


@torch.no_grad()
def run_sharp_predict(
    predictor: torch.nn.Module,
    rgb_np: np.ndarray,
    device: torch.device,
    fov_deg: float = 54.0,
) -> tuple[Gaussians3D, float, tuple[int, int]]:
    """对单张 RGB 平面图执行 Apple SHARP 前馈 3DGS 预测，返回 OpenCV RDF 坐标系的高斯点云。"""
    h, w, _ = rgb_np.shape
    f_px = float(w) / (2.0 * np.tan(np.deg2rad(fov_deg) * 0.5))
    internal_shape = (1536, 1536)

    image_pt = torch.from_numpy(rgb_np.copy()).float().to(device).permute(2, 0, 1) / 255.0
    disparity_factor = torch.tensor([f_px / float(w)], dtype=torch.float32, device=device)

    image_resized = F.interpolate(
        image_pt[None],
        size=(internal_shape[1], internal_shape[0]),
        mode="bilinear",
        align_corners=True,
    )

    gaussians_ndc = predictor(image_resized, disparity_factor)

    intrinsics = torch.tensor(
        [
            [f_px, 0.0, w / 2.0, 0.0],
            [0.0, f_px, h / 2.0, 0.0],
            [0.0, 0.0, 1.0, 0.0],
            [0.0, 0.0, 0.0, 1.0],
        ],
        dtype=torch.float32,
        device=device,
    )
    intrinsics_resized = intrinsics.clone()
    intrinsics_resized[0] *= internal_shape[0] / float(w)
    intrinsics_resized[1] *= internal_shape[1] / float(h)

    gaussians = unproject_gaussians(
        gaussians_ndc,
        torch.eye(4, dtype=torch.float32, device=device),
        intrinsics_resized,
        internal_shape,
    )
    return gaussians, f_px, (h, w)


def postprocess_and_export_ply(
    gaussians: Gaussians3D,
    f_px: float,
    image_shape: tuple[int, int],
    out_ply: Path,
    max_points: int = 200_000,
    target_median_z: float = 2.6,
    vignette_margin: float = 0.08,
    alpha_mask_img: np.ndarray | None = None,
    strip_white_bg: bool = False,
) -> dict:
    """
    面向 PICO Spatial SDK (OpenXR) 的 3DGS 后处理：
    1. 投影回原图 2D 坐标，可选剔除白底背景（用于 MR 透视洞口）并对边缘做椭圆羽化柔边
    2. 规范化度量深度（中位深度对齐 target_median_z，VR 双目舒适无压迫）
    3. 按视觉显著度（不透明度 × 投影尺寸）智能精简到 max_points，兼顾水彩笔触清晰度与 72fps
    4. 写入标准 3DGS 二进制 PLY（sRGB 色彩空间，OpenCV RDF 坐标系，后续由 Niantic SPZ 转 RUB）
    """
    h, w = image_shape
    xyz = gaussians.mean_vectors.flatten(0, 1).detach().cpu().numpy().astype(np.float32)
    scales = gaussians.singular_values.flatten(0, 1).detach().cpu().numpy().astype(np.float32)
    quats = gaussians.quaternions.flatten(0, 1).detach().cpu().numpy().astype(np.float32)
    colors_lin = gaussians.colors.flatten(0, 1).detach().cpu()
    colors_srgb = cs_utils.linearRGB2sRGB(colors_lin).numpy().astype(np.float32)
    opacities = gaussians.opacities.flatten(0, 1).detach().cpu().numpy().astype(np.float32)

    # 1. 基础合法性过滤：正深度、有限值、可见不透明度
    z = xyz[:, 2]
    valid = (
        np.isfinite(xyz).all(axis=1)
        & np.isfinite(scales).all(axis=1)
        & np.isfinite(quats).all(axis=1)
        & np.isfinite(opacities)
        & (z > 0.15)
        & (z < 60.0)
        & (opacities > 0.015)
        & (scales.min(axis=1) > 1e-6)
    )

    xyz = xyz[valid]
    scales = scales[valid]
    quats = quats[valid]
    colors_srgb = np.clip(colors_srgb[valid], 0.0, 1.0)
    opacities = np.clip(opacities[valid], 1e-4, 1.0 - 1e-4)

    # 2. 投影回原图像素坐标 (u_px, v_px) 与归一化坐标 (un, vn) in [-1, 1]
    u_px = (xyz[:, 0] / xyz[:, 2]) * f_px + (w * 0.5)
    v_px = (xyz[:, 1] / xyz[:, 2]) * f_px + (h * 0.5)
    un = (u_px / w) * 2.0 - 1.0
    vn = (v_px / h) * 2.0 - 1.0

    # 仅保留位于画面内（含极小容差）的高斯，去除飞点
    in_frame = (np.abs(un) <= 1.02) & (np.abs(vn) <= 1.02)

    # 可选：按透明遮罩剔除 MR 背景（用于岸边拱门透视融合真实房间）
    if alpha_mask_img is not None:
        mh, mw = alpha_mask_img.shape[:2]
        ui = np.clip((u_px / w * mw).astype(np.int32), 0, mw - 1)
        vi = np.clip((v_px / h * mh).astype(np.int32), 0, mh - 1)
        mask_val = alpha_mask_img[vi, ui] / 255.0
        in_frame &= mask_val > 0.35
        opacities = opacities * np.clip(mask_val, 0.0, 1.0)

    if strip_white_bg:
        # 剔除孤立极亮白纸/灰白外背景飞点
        lum = 0.299 * colors_srgb[:, 0] + 0.587 * colors_srgb[:, 1] + 0.114 * colors_srgb[:, 2]
        sat = colors_srgb.max(axis=1) - colors_srgb.min(axis=1)
        is_paper = (lum > 0.92) & (sat < 0.08)
        in_frame &= ~is_paper

    xyz = xyz[in_frame]
    scales = scales[in_frame]
    quats = quats[in_frame]
    colors_srgb = colors_srgb[in_frame]
    opacities = opacities[in_frame]
    un = un[in_frame]
    vn = vn[in_frame]

    # 3. 边缘柔和椭圆/超椭圆羽化（让 3DGS 无硬矩形边界，自然融入 360° 穹顶或真实房间）
    if vignette_margin > 0.0:
        # 超椭圆 p=4 保留画幅主体，仅柔化最外缘
        r_edge = np.power(np.abs(un) ** 4 + np.abs(vn) ** 4, 0.25)
        t = np.clip((1.0 - r_edge) / vignette_margin, 0.0, 1.0)
        feather = t * t * (3.0 - 2.0 * t)
        opacities = opacities * feather
        keep_f = opacities > 0.02
        xyz = xyz[keep_f]
        scales = scales[keep_f]
        quats = quats[keep_f]
        colors_srgb = colors_srgb[keep_f]
        opacities = opacities[keep_f]

    # 4. 去除超远异常深度拉丝飞点（裁剪至 98% 分位深度内）
    z_cur = xyz[:, 2]
    z_p02, z_p50, z_p98 = np.percentile(z_cur, [2, 50, 98])
    z_hi = min(z_p98 * 1.35, z_p50 * 4.5)
    keep_z = (z_cur >= max(0.2, z_p02 * 0.7)) & (z_cur <= z_hi)
    xyz = xyz[keep_z]
    scales = scales[keep_z]
    quats = quats[keep_z]
    colors_srgb = colors_srgb[keep_z]
    opacities = opacities[keep_z]

    # 5. 等比缩放使中位深度对齐 target_median_z（保持 SHARP 原生透视几何与比例零畸变）
    med_z = float(np.median(xyz[:, 2]))
    scale_factor = float(target_median_z / max(med_z, 0.25))
    xyz = xyz * scale_factor
    scales = scales * scale_factor

    # 6. 按屏幕贡献度精简到 max_points（确保 72fps 流畅且笔触饱满无空洞）
    n_before = len(xyz)
    if n_before > max_points:
        # 投影面积 × 不透明度作为视觉权重，保留最重要高斯并按稀疏度略微放大补偿防孔洞
        proj_area = (scales[:, 0] * scales[:, 1] + scales[:, 1] * scales[:, 2] + scales[:, 0] * scales[:, 2]) / (
            xyz[:, 2] ** 2 + 1e-4
        )
        importance = opacities * np.sqrt(np.maximum(proj_area, 1e-12))
        top_idx = np.argpartition(importance, -max_points)[-max_points:]
        xyz = xyz[top_idx]
        scales = scales[top_idx]
        quats = quats[top_idx]
        colors_srgb = colors_srgb[top_idx]
        opacities = opacities[top_idx]
        # 轻微膨胀补偿采样稀疏度（sqrt 保持面积守恒但封顶 1.28x 避免模糊）
        comp = float(min(1.26, np.sqrt(n_before / float(max_points)) * 0.78))
        scales = scales * comp

    # 单位四元数归一化（防止量化误差）
    q_norm = np.linalg.norm(quats, axis=1, keepdims=True)
    quats = quats / np.maximum(q_norm, 1e-8)

    # 7. 转换为标准 3DGS PLY 字段（SH0, log-scale, inverse-sigmoid opacity）
    sh0 = convert_rgb_to_spherical_harmonics(torch.from_numpy(colors_srgb)).numpy().astype(np.float32)
    opacities = np.clip(opacities, 1e-4, 1.0 - 1e-4)
    opacity_logits = np.log(opacities / (1.0 - opacities)).astype(np.float32)[:, None]
    scale_logits = np.log(np.clip(scales, 1e-5, 20.0)).astype(np.float32)

    # 写出标准 binary little-endian PLY（仅 vertex，完美兼容 Niantic loadSplatFromPly & PICO SDK）
    attrs = np.concatenate([xyz, sh0, opacity_logits, scale_logits, quats], axis=1)
    dtype_full = [
        ("x", "f4"), ("y", "f4"), ("z", "f4"),
        ("f_dc_0", "f4"), ("f_dc_1", "f4"), ("f_dc_2", "f4"),
        ("opacity", "f4"),
        ("scale_0", "f4"), ("scale_1", "f4"), ("scale_2", "f4"),
        ("rot_0", "f4"), ("rot_1", "f4"), ("rot_2", "f4"), ("rot_3", "f4"),
    ]
    structured = np.empty(len(attrs), dtype=dtype_full)
    for i, (name, _) in enumerate(dtype_full):
        structured[name] = attrs[:, i]

    out_ply.parent.mkdir(parents=True, exist_ok=True)
    PlyData([PlyElement.describe(structured, "vertex")], text=False).write(str(out_ply))

    return {
        "n_before": n_before,
        "n_after": len(attrs),
        "scale_factor": round(scale_factor, 3),
        "z_range": (round(float(xyz[:, 2].min()), 2), round(float(xyz[:, 2].max()), 2)),
        "x_range": (round(float(xyz[:, 0].min()), 2), round(float(xyz[:, 0].max()), 2)),
        "y_range": (round(float(xyz[:, 1].min()), 2), round(float(xyz[:, 1].max()), 2)),
    }


def convert_ply_to_spz(in_ply: Path, out_spz: Path) -> None:
    out_spz.parent.mkdir(parents=True, exist_ok=True)
    cmd = [str(PLY_TO_SPZ_BIN), str(in_ply), str(out_spz), "RDF", "2"]
    res = subprocess.run(cmd, capture_output=True, text=True, check=True)
    print("  [SPZ]", res.stdout.strip())


def main() -> None:
    if not CHECKPOINT_PATH.exists():
        raise FileNotFoundError(f"Missing Apple SHARP checkpoint at {CHECKPOINT_PATH}")
    if not PLY_TO_SPZ_BIN.exists():
        raise FileNotFoundError(f"Missing Niantic ply_to_spz_pico binary at {PLY_TO_SPZ_BIN}")

    device = pick_device()
    print(f"=== Apple SHARP 2D->3DGS Pipeline (device={device}) ===")
    t0 = time.time()
    state_dict = torch.load(str(CHECKPOINT_PATH), map_location="cpu", weights_only=True)
    predictor = create_predictor(PredictorParams())
    predictor.load_state_dict(state_dict)
    predictor.eval()
    predictor.to(device)
    print(f"Model loaded onto {device} in {time.time() - t0:.1f}s")

    OUT_ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    OUT_ART_DIR.mkdir(parents=True, exist_ok=True)
    TMP_PLY_DIR.mkdir(parents=True, exist_ok=True)

    # 1. 准备岸边山洞拱门 MR 遮罩（保留立体山洞石拱、藤蔓白花与洞内碧潭，剥离外围纯白背景，让真实房间透视围绕！）
    cave_rgba_path = PROJ_ROOT / "app" / "src" / "main" / "assets" / "textures" / "cave_arch_watercolor.png"
    cave_mask = None
    cave_rgb_src = None
    if cave_rgba_path.exists():
        im_c = Image.open(cave_rgba_path).convert("RGBA")
        # 合成柔和天蓝-水绿背景供 SHARP 理解拱门外轮廓深度，后处理再用精确 alpha 抠掉外背景
        bg = Image.new("RGBA", im_c.size, (235, 245, 242, 255))
        comp = Image.alpha_composite(bg, im_c).convert("RGB")
        cave_rgb_src = np.array(comp)
        cave_mask = np.array(im_c)[:, :, 3]

    jobs = [
        # Act 1 MR 岸边立体山洞拱门（精确去背景，悬浮在用户真实房间前，带真实 3DGS 岩石/藤蔓纵深！）
        {
            "name": "act1_cave_arch",
            "rgb_array": cave_rgb_src,
            "alpha_mask": cave_mask,
            "strip_white_bg": True,
            "fov_deg": 52.0,
            "max_points": 160_000,
            "target_median_z": 2.45,
            "vignette_margin": 0.0,
        },
        # Act 1 完整岸边水彩世界 3DGS（备用/沉浸岸边模式）
        {
            "name": "act1_shore_full",
            "src_path": ORIG_DIR / "01-山洞岸边.png",
            "fov_deg": 56.0,
            "max_points": 190_000,
            "target_median_z": 2.65,
            "vignette_margin": 0.11,
        },
        # Act 2 浅潭初见 3DGS（立体水彩水母 + 阳光波纹水面 + 飘荡水草 + 金色沙底焦散）
        {
            "name": "act2_shallow",
            "src_path": ORIG_DIR / "02-入水初见.png",
            "fov_deg": 58.0,
            "max_points": 210_000,
            "target_median_z": 2.85,
            "vignette_margin": 0.12,
        },
        # Act 2 深水溯游 3DGS（深蓝立体石阶峡谷 + 前景水草视差 + 银鱼群追光）
        {
            "name": "act2_deep",
            "src_path": ORIG_DIR / "03-深水溯游.png",
            "fov_deg": 58.0,
            "max_points": 210_000,
            "target_median_z": 2.95,
            "vignette_margin": 0.12,
        },
        # Act 3 秘境相拥 3DGS（立体垂藤石顶 + 苔藓礁石 + 丁达尔光柱 + 发光光之人形）
        {
            "name": "act3_sanctuary",
            "src_path": ORIG_DIR / "04-秘境相拥.png",
            "fov_deg": 56.0,
            "max_points": 220_000,
            "target_median_z": 2.75,
            "vignette_margin": 0.10,
        },
    ]

    for job in jobs:
        name = job["name"]
        t_img = time.time()
        if "rgb_array" in job and job["rgb_array"] is not None:
            rgb = job["rgb_array"]
        elif "src_path" in job and job["src_path"].exists():
            rgb = np.array(Image.open(job["src_path"]).convert("RGB"))
        else:
            print(f"[SKIP] {name}: missing source")
            continue

        print(f"\n>>> Predicting 3DGS for {name} ({rgb.shape[1]}x{rgb.shape[0]})...")
        gaussians, f_px, shape = run_sharp_predict(
            predictor, rgb, device, fov_deg=job["fov_deg"]
        )
        if device.type == "mps":
            torch.mps.synchronize()
        print(f"  SHARP forward pass done in {time.time() - t_img:.2f}s")

        tmp_ply = TMP_PLY_DIR / f"{name}.ply"
        stats = postprocess_and_export_ply(
            gaussians=gaussians,
            f_px=f_px,
            image_shape=shape,
            out_ply=tmp_ply,
            max_points=job["max_points"],
            target_median_z=job["target_median_z"],
            vignette_margin=job["vignette_margin"],
            alpha_mask_img=job.get("alpha_mask"),
            strip_white_bg=job.get("strip_white_bg", False),
        )
        print(f"  Postprocess: {stats}")

        out_spz = OUT_ART_DIR / f"{name}.spz"
        convert_ply_to_spz(tmp_ply, out_spz)

        # PICO Spatial SDK 6.3.4 实测 Entity.load(afd, ModelFormat.PLY) 100ms 级秒加载且渲染完整稳定，
        # 自动从 RUB 坐标系 SPZ 导出精简 14 字段（56B/点）高保真 .ply 直供 App 与外部查看器
        spz_to_ply_bin = PLY_TO_SPZ_BIN.parent / "spz_to_ply"
        tmp_rub_ply = TMP_PLY_DIR / f"{name}_rub.ply"
        subprocess.run([str(spz_to_ply_bin), str(out_spz), str(tmp_rub_ply)], check=True, capture_output=True)
        rub_ply = PlyData.read(str(tmp_rub_ply))
        v = rub_ply["vertex"].data
        keep_fields = [
            "x", "y", "z", "f_dc_0", "f_dc_1", "f_dc_2", "opacity",
            "scale_0", "scale_1", "scale_2", "rot_0", "rot_1", "rot_2", "rot_3",
        ]
        op = np.asarray(v["opacity"], dtype=np.float32)
        op = np.clip(np.where(np.isposinf(op), 10.0, np.where(np.isneginf(op), -10.0, op)), -10.0, 10.0)
        compact = np.empty(len(v), dtype=[(f, "f4") for f in keep_fields])
        for f in keep_fields:
            compact[f] = op if f == "opacity" else np.asarray(v[f], dtype=np.float32)

        if name != "act1_shore_full":
            out_asset_ply = OUT_ASSETS_DIR / f"{name}.ply"
            PlyData([PlyElement.describe(compact, "vertex")], text=False).write(str(out_asset_ply))
            (OUT_ART_DIR / f"{name}.ply").write_bytes(out_asset_ply.read_bytes())
            print(f"  Saved {out_asset_ply.name}: {out_asset_ply.stat().st_size / 1024:.0f} KB (RUB PLY) + {out_spz.stat().st_size / 1024:.0f} KB (SPZ)")
        else:
            print(f"  Archived {out_spz.name}: {out_spz.stat().st_size / 1024:.0f} KB")

        tmp_ply.unlink(missing_ok=True)
        tmp_rub_ply.unlink(missing_ok=True)

    print("\nALL 3DGS SPZ ASSETS GENERATED SUCCESSFULLY!")


if __name__ == "__main__":
    main()
