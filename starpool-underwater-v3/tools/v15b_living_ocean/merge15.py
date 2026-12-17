for stale in ['SchoolingBoids15.kt', 'MarineWildlife15.kt', 'OceanDynamics15.kt']:
    (kt / 'v3' / stale).unlink(missing_ok=True)
for f in [
    'FloraLayout15.kt', 'OceanMediumField15.kt', 'FluidBoids15.kt',
    'OceanDirector15.kt', 'OceanLife15.kt', 'OceanAudio15.kt',
    'StarPoolDirector15.kt', 'SpatialPortalInput15.kt',
]:
    shutil.copy2(p / f, kt / 'v3' / f)

shutil.copy2(p / 'EnvironmentBuilderV3_15.kt', kt / 'v3/EnvironmentBuilderV3.kt')
shutil.copy2(p / 'HomeStage15.kt', kt / 'content/HomeStage.kt')
shutil.copy2(p / 'LaunchActivity15.kt', kt / 'platform/LaunchActivity.kt')
shutil.copy2(p / 'OceanDynamics15Test.kt', tests.parent / 'OceanDynamics15Test.kt')

# Keep sealed R28 bundle for Scene 1 (Shallow Reef) alongside Sea03 bundle in stage/app/src/main/assets
for bn in ['underwater-v2.bundle', 'underwater-v2.scenes.json']:
    r28_src = src / 'app/src/main/assets' / bn
    r28_dst = stage / 'app/src/main/assets' / bn.replace('underwater-v2', 'underwater-r28')
    shutil.copy2(r28_src, r28_dst)

raw_dir = stage / 'app/src/main/res/raw'
raw_dir.mkdir(parents=True, exist_ok=True)
for og in ['sea03_shallow_bgm.ogg', 'sea03_ambient.ogg', 'sea03_cue.ogg']:
    shutil.copy2(p / 'audio_cache' / og, raw_dir / og)

icon_dir = p / 'icon_cache'
res_draw = stage / 'app/src/main/res/drawable'
res_mip = stage / 'app/src/main/res/mipmap-xxxhdpi'
for ic in ['icon_3d_layer_0.png', 'icon_3d_layer_1.png', 'icon_3d_sdf_0.png', 'icon_3d_sdf_1.png', 'ic_launcher_foreground.png']:
    if (icon_dir / ic).is_file():
        shutil.copy2(icon_dir / ic, res_draw / ic)
if (icon_dir / 'ic_spatial_launcher.png').is_file():
    shutil.copy2(icon_dir / 'ic_spatial_launcher.png', res_mip / 'ic_spatial_launcher.png')

models_cache = p / 'models_cache'
for mc in ['s03_whale_rigged.glb', 's03_wisp.glb', 's03_wisp_shallow.glb']:
    if (models_cache / mc).is_file():
        shutil.copy2(models_cache / mc, asset / mc)

edit(kt / 'platform/SpatialApplication.kt', {
    'launch(::mainApp)': 'registerActivityLifecycleCallbacks(com.yidianmofa.starpool.underwater.v3.OceanAudio15)\n        launch(::mainApp)',
})
