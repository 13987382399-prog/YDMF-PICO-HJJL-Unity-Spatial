def edit(f,mapping):
 s=f.read_text()
 for old,new in mapping.items():
  assert old in s,old
  s=s.replace(old,new)
 f.write_text(s)
def replace_between(f,a,b,sub):
 s=f.read_text();i=s.index(a); j=s.index(b,i+len(a))
 f.write_text(s[:i]+sub+s[j:])
for f in ['app/src/main/res/values/strings.xml','app/src/main/java/com/yidianmofa/starpool/underwater/v3/SwimStepV3.kt','app/src/main/java/com/yidianmofa/starpool/underwater/v3/EnvironmentBuilderV3.kt','app/src/main/java/com/yidianmofa/starpool/underwater/content/HomeStage.kt','app/src/main/java/com/yidianmofa/starpool/underwater/platform/SpatialApplication.kt','app/src/test/java/com/yidianmofa/starpool/underwater/v3/SwimStepTest.kt']:
 shutil.copy2(src/f,stage/f)
strings=stage/'app/src/main/res/values/strings.xml'
edit(strings,{'StarPoolUnderwater':'星潭沉眠 · StarPool'})
home=kt/'content/HomeStage.kt'
replace_between(home,'                        // Full Underwater','                    }\n                }\n\n                bundle.close()',"""                        // SEA03: the headset pose remains native. No panorama and no scripted camera.
                        EnvironmentBuilderV3.buildBaseLightingAndSky({ world.addChild(it) }, bundle)
                        EnvironmentBuilderV3.addWaterSurface({ world.addChild(it) }, bundle)
                        EnvironmentBuilderV3.addSeabed({ world.addChild(it) }, bundle)
                        EnvironmentBuilderV3.addRocks({ world.addChild(it) }, bundle)
                        EnvironmentBuilderV3.addSeagrassForest({ world.addChild(it) }, bundle, depthBanksEnabled = false)
                        EnvironmentBuilderV3.addGodRays({ world.addChild(it) }, bundle)
                        shallows.spawn({ world.addChild(it) }, bundle)
""")
replace_between(home,'                    fishSystemV3.update(dt, t)','                }\n\n                else -> Unit','                    shallows.update(t,swim)\n')
edit(home,{'remember { SwimStepV3() }':'remember { SwimStepV3(true) }','val shallows = remember { ReefShoalV3() }':'val shallows = remember { com.yidianmofa.starpool.underwater.v3.SilverRun03() }','tr.setPosition(Vector3(swim.x, 0f, swim.z))':'tr.setPosition(Vector3(swim.x, -.115f*swim.z, swim.z))'})
edit(kt/'v3/SwimStepV3.kt',{'internal class SwimStepV3 {':'internal class SwimStepV3(private val deep:Boolean=false) {','forward * .2f':'forward * (if(deep) .60f else .20f)','(forward + ahead).coerceIn(-3, 3)':'if(deep) (forward + ahead).coerceIn(0, 7) else (forward + ahead).coerceIn(-3,3)','min(.05f, dt) * .48f':'min(.05f, dt) * (if(deep) .90f else .48f)'})
tests=stage/'app/src/test/java/com/yidianmofa/starpool/underwater/v3/SwimStepTest.kt'

shutil.copy2(p/'SilverRun03.kt',kt/'v3/SilverRun03.kt')
shutil.copy2(p/'Sea03Test.kt',tests.parent/'Sea03Test.kt')

overlayRoot=p/'motion'
exec((overlayRoot/'overlay.py').read_text())

exec((p/'merge07.py').read_text())

exec((p/'merge09.py').read_text())

exec((p/'merge15.py').read_text())
