"""
Underwater World V3 — Modular Spatial Editor ShaderGraphMaterial USDA Builder.
Generates Sources/Scenes/V2Materials.usda pointing cleanly at Sources/Assets/Shaders/v3/*.glsl.
Every material exposes decoupled control parameters (`causticsEnabled`, per-creature `phase`, `swimFreq`, `turnBend`)
so LookDev tests 1–7 and full scene V3 can toggle and validate each module independently.
"""
import os

SCENE_PATH = "/Users/simon/WorkBuddy/spaces/2026_11_23_23-04-04/starpool-underwater-v2/app-proj/editor-asset/UnderwaterContent/Sources/Scenes/V2Materials.usda"


def custom_fn_node(mat_path, node_name, glsl_rel, func_name, inputs, outputs):
    reorder = ['"inputs:sourceFile"', '"inputs:functionName"']
    lines = []
    for pname, utype, conn, default_val in inputs:
        reorder.append(f'"inputs:{pname}"')
        if default_val is not None:
            lines.append(f"            {utype} inputs:{pname} = {default_val}")
        else:
            lines.append(f"            {utype} inputs:{pname}")
        if conn:
            lines.append(f"            {utype} inputs:{pname}.connect = <{conn}>")
    for pname, utype in outputs:
        reorder.append(f'"outputs:{pname}"')
        lines.append(f"            {utype} outputs:{pname}")

    props_str = ", ".join(reorder)
    body = "\n".join(lines)
    return f'''        def NodeGraph "{node_name}" (
            customData = {{
                bool isCustomFunction = 1
            }}
        )
        {{
            reorder properties = [{props_str}]
            string inputs:functionName = "{func_name}"
            string inputs:functionName.connect = None
            asset inputs:sourceFile = @{glsl_rel}@
            asset inputs:sourceFile.connect = None
{body}
        }}
'''


def build_sky_mat():
    mp = "/Root/Mat_UnderwaterSky"
    fn = custom_fn_node(
        mp, "SkyFn", "../Assets/Shaders/v3/v3_water.glsl", "v3SkyFrag",
        [
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_UnderwaterSky" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550001"
        }}
    )
    {{
        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex

        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
{fn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/SkyFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_ocean_surface_mat():
    mp = "/Root/Mat_OceanSurface"
    vfn = custom_fn_node(
        mp, "OceanVertFn", "../Assets/Shaders/v3/v3_water.glsl", "v3OceanSurfaceVert",
        [
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
        ],
        [("outOffset", "float3")],
    )
    ffn = custom_fn_node(
        mp, "OceanFragFn", "../Assets/Shaders/v3/v3_water.glsl", "v3OceanSurfaceFrag",
        [
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_OceanSurface" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550002"
        }}
    )
    {{
        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex.connect = <{mp}/GeometryModifier.outputs:out>

        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{vfn}
        def Shader "GeometryModifier" {{
            uniform token info:id = "ND_realitykit_geometrymodifier_2_0_vertexshader"
            float3 inputs:modelPositionOffset.connect = <{mp}/OceanVertFn.outputs:outOffset>
            token outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/OceanFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_seabed_sand_mat():
    mp = "/Root/Mat_SeabedSand"
    ffn = custom_fn_node(
        mp, "SandFragFn", "../Assets/Shaders/v3/v3_seabed.glsl", "v3SeabedSandFrag",
        [
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 1, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("causticsEnabled", "float", f"{mp}.inputs:causticsEnabled", "1.0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_SeabedSand" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "BACK"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550003"
        }}
    )
    {{
        float inputs:causticsEnabled = 1.0

        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex

        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/SandFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_rock_mat():
    mp = "/Root/Mat_OceanRock"
    ffn = custom_fn_node(
        mp, "RockFragFn", "../Assets/Shaders/v3/v3_rock.glsl", "v3OceanRockFrag",
        [
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0.5, 1.0)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 1, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("causticsEnabled", "float", f"{mp}.inputs:causticsEnabled", "1.0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_OceanRock" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "BACK"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550004"
        }}
    )
    {{
        float inputs:causticsEnabled = 1.0

        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex

        def Shader "UV1" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 1
            float2 outputs:out
        }}
        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/RockFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_godrays_mat():
    mp = "/Root/Mat_GodRays"
    ffn = custom_fn_node(
        mp, "GodRayFragFn", "../Assets/Shaders/v3/v3_water.glsl", "v3GodRaysFrag",
        [
            ("uv", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 0, 1)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_GodRays" (
        customData = {{
            string blendingMode = "ADD"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550005"
        }}
    )
    {{
        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex

        def Shader "UV0" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 0
            float2 outputs:out
        }}
        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/GodRayFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_seagrass_mat():
    mp = "/Root/Mat_Seagrass"
    vfn = custom_fn_node(
        mp, "SeagrassVertFn", "../Assets/Shaders/v3/v3_seagrass.glsl", "v3SeagrassVert",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0.5, 0.5)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
        ],
        [("outOffset", "float3")],
    )
    ffn = custom_fn_node(
        mp, "SeagrassFragFn", "../Assets/Shaders/v3/v3_seagrass.glsl", "v3SeagrassFrag",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0.5, 0.5)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 1, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("causticsEnabled", "float", f"{mp}.inputs:causticsEnabled", "1.0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_Seagrass" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550006"
        }}
    )
    {{
        float inputs:causticsEnabled = 1.0

        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex.connect = <{mp}/GeometryModifier.outputs:out>

        def Shader "UV0" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 0
            float2 outputs:out
        }}
        def Shader "UV1" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 1
            float2 outputs:out
        }}
        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{vfn}
        def Shader "GeometryModifier" {{
            uniform token info:id = "ND_realitykit_geometrymodifier_2_0_vertexshader"
            float3 inputs:modelPositionOffset.connect = <{mp}/SeagrassVertFn.outputs:outOffset>
            token outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/SeagrassFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_fish_mat():
    mp = "/Root/Mat_FishProcedural"
    vfn = custom_fn_node(
        mp, "FishVertFn", "../Assets/Shaders/v3/v3_fish.glsl", "v3FishVert",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0, 0)"),
            ("localPos", "float3", f"{mp}/LocalPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("swimFreq", "float", f"{mp}.inputs:swimFreq", "7.0"),
            ("phase", "float", f"{mp}.inputs:phase", "0"),
            ("turnBend", "float", f"{mp}.inputs:turnBend", "0"),
        ],
        [("outOffset", "float3")],
    )
    ffn = custom_fn_node(
        mp, "FishFragFn", "../Assets/Shaders/v3/v3_fish.glsl", "v3FishFrag",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0, 0)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 1, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("causticsEnabled", "float", f"{mp}.inputs:causticsEnabled", "1.0"),
        ],
        [("outColor", "color3f")],
    )
    return f'''    def Material "Mat_FishProcedural" (
        customData = {{
            string blendingMode = "OPAQUE"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550007"
        }}
    )
    {{
        float inputs:swimFreq = 7.0
        float inputs:phase = 0.0
        float inputs:turnBend = 0.0
        float inputs:causticsEnabled = 1.0

        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex.connect = <{mp}/GeometryModifier.outputs:out>

        def Shader "UV0" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 0
            float2 outputs:out
        }}
        def Shader "UV1" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 1
            float2 outputs:out
        }}
        def Shader "LocalPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "object"
            float3 outputs:out
        }}
        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{vfn}
        def Shader "GeometryModifier" {{
            uniform token info:id = "ND_realitykit_geometrymodifier_2_0_vertexshader"
            float3 inputs:modelPositionOffset.connect = <{mp}/FishVertFn.outputs:outOffset>
            token outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/FishFragFn.outputs:outColor>
            float inputs:opacity = 1
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def build_jelly_mat():
    mp = "/Root/Mat_JellyProcedural"
    vfn = custom_fn_node(
        mp, "JellyVertFn", "../Assets/Shaders/v3/v3_jellyfish.glsl", "v3JellyVert",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0, 0)"),
            ("localPos", "float3", f"{mp}/LocalPos.outputs:out", "(0, 0, 0)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("phase", "float", f"{mp}.inputs:phase", "0"),
        ],
        [("outOffset", "float3")],
    )
    ffn = custom_fn_node(
        mp, "JellyFragFn", "../Assets/Shaders/v3/v3_jellyfish.glsl", "v3JellyFrag",
        [
            ("uv0", "float2", f"{mp}/UV0.outputs:out", "(0, 0)"),
            ("uv1", "float2", f"{mp}/UV1.outputs:out", "(0, 0)"),
            ("worldPos", "float3", f"{mp}/WorldPos.outputs:out", "(0, 0, 0)"),
            ("worldNormal", "float3", f"{mp}/WorldNormal.outputs:out", "(0, 1, 0)"),
            ("camPos", "float3", f"{mp}/CamPos.outputs:out", "(0, 0, 0)"),
            ("time", "float", f"{mp}/Time.outputs:out", "0"),
            ("phase", "float", f"{mp}.inputs:phase", "0"),
        ],
        [("outColor", "color3f"), ("outOpacity", "float")],
    )
    return f'''    def Material "Mat_JellyProcedural" (
        customData = {{
            string blendingMode = "TRANSPARENT"
            string cullingMode = "NONE"
            string materialType = "SHADER_GRAPH"
            string shaderGraphGuid = "33333333-1111-4333-8444-555555550008"
        }}
    )
    {{
        float inputs:phase = 0.0

        token outputs:mtlx:surface.connect = <{mp}/UnlitSurface.outputs:out>
        token outputs:realitykit:vertex.connect = <{mp}/GeometryModifier.outputs:out>

        def Shader "UV0" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 0
            float2 outputs:out
        }}
        def Shader "UV1" {{
            uniform token info:id = "ND_texcoord_vector2"
            int inputs:index = 1
            float2 outputs:out
        }}
        def Shader "LocalPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "object"
            float3 outputs:out
        }}
        def Shader "WorldPos" {{
            uniform token info:id = "ND_position_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "WorldNormal" {{
            uniform token info:id = "ND_normal_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "CamPos" {{
            uniform token info:id = "ND_realitykit_cameraposition_vector3"
            string inputs:space = "world"
            float3 outputs:out
        }}
        def Shader "Time" {{
            uniform token info:id = "ND_time_float"
            float outputs:out
        }}
{vfn}
        def Shader "GeometryModifier" {{
            uniform token info:id = "ND_realitykit_geometrymodifier_2_0_vertexshader"
            float3 inputs:modelPositionOffset.connect = <{mp}/JellyVertFn.outputs:outOffset>
            token outputs:out
        }}
{ffn}
        def Shader "UnlitSurface" {{
            uniform token info:id = "ND_realitykit_unlit_surfaceshader"
            bool inputs:applyPostProcessToneMap = 1
            color3f inputs:color.connect = <{mp}/JellyFragFn.outputs:outColor>
            float inputs:opacity.connect = <{mp}/JellyFragFn.outputs:outOpacity>
            float inputs:opacityThreshold = 0
            token outputs:out
        }}
    }}
'''


def main():
    os.makedirs(os.path.dirname(SCENE_PATH), exist_ok=True)
    header = '''#usda 1.0
(
    customLayerData = {
        string Copyright = "PICO Underwater World V3.0"
        string RuntimeVersion = "Runtime V6.2.1.0.master.20260820"
        string Version = "Spatial Editor V6.2.0"
    }
    defaultPrim = "Root"
    metersPerUnit = 1
    upAxis = "Y"
)

def Xform "Root"
{
'''
    content = (
        header
        + build_sky_mat()
        + build_ocean_surface_mat()
        + build_seabed_sand_mat()
        + build_rock_mat()
        + build_godrays_mat()
        + build_seagrass_mat()
        + build_fish_mat()
        + build_jelly_mat()
        + "}\n"
    )
    with open(SCENE_PATH, "w", encoding="utf-8") as f:
        f.write(content)
    print(f"[V3] Wrote {SCENE_PATH} ({len(content)} bytes)")


if __name__ == "__main__":
    main()
