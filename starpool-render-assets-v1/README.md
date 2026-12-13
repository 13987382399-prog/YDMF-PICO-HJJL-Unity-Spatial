# StarPool Render Assets v1

This package contains the currently approved element textures and scene image set for StarPool:

- `elements/`: 11 transparent 2048 × 2048 PNG assets, including the small crystal, mist-like light-being, and guide orb.
- `plates/`: four 4096 × 2048 main scene plates: SHORE, SHALLOW, DEEP, and SANCTUARY.
- `sky/`: four 8192 × 4096 equirectangular sky candidates for the same scenes.
- `manifest.csv` and `elements-manifest.csv`: asset inventories and metadata.

## Sky image status

The sky images meet the file dimensions and RGB PNG requirements, but their left/right boundaries have not passed wrap-seam review. A narrow pixel blend produced a visible seam, so that blend was discarded. Treat these four sky images as review candidates, not headset-ready seamless panoramas. The original scene files remain unmodified in this package.

## Not included

This is an image-asset handoff. It does not include a 3D scene implementation, panoramic-sky material integration, animation/interaction logic, audio, or a newly built APK. The existing V3.4 project uses a procedural sky shader and needs a texture-based 360° sky implementation plus a PICO scene-bundle rebuild to preview these images in-headset.
