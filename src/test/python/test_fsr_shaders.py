#!/usr/bin/env python3
"""Compile FSR and supersampling RCAS variants; requires glslangValidator, spirv-dis and spirv-val.

NV_gpu_shader5 must be tested on an NVIDIA driver: glslang does not support it.
The EXT and AMD variants exercise the same half-float compatibility helpers.
"""
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[3] / "src/main/resources/assets/renderscale/shaders"


def expand_imports(source, legacy=False):
    def include(match):
        if match[1] == "minecraft:globals.glsl":
            return "uniform vec2 ScreenSize;" if legacy else "layout(std140) uniform Globals { vec2 ScreenSize; };"
        included = (ROOT / "include" / match[1].split(":")[1]).read_text()
        # RenderPearl rewrites moj_import and shader interfaces only in the root source.
        assert "#moj_import" not in included, match[1]
        assert "uniform sampler" not in included and "out vec4 fragColor" not in included, match[1]
        return included

    return re.sub(r"#moj_import <([^>]+)>", include, source)


def check_legacy_shaders(directory):
    # The framebuffer renderer uses an ordinary screen-size uniform
    # and a uniform blend instead of strength permutations.
    for shader, sharpen, denoise in (("rgss", False, False), ("sgss", False, False),
                                      ("easu", False, False), ("rcas", False, False),
                                      ("rcas", True, False), ("rcas", True, True)):
        for precision, extension in (("fp32", 0), ("fp16-ext", 1), ("fp16-amd", 2)):
            grid = shader in ("rgss", "sgss")
            if extension and (sharpen or grid):
                continue
            suffix = "_fp16" if extension else ""
            source = expand_imports((ROOT / "core" / f"{shader}{suffix}.fsh").read_text(), legacy=True)
            header = (f"#version 450\n#define RENDERSCALE_FP16 {extension}\n" if extension else
                      "#version 330\n" if grid else "#version 420\n")
            if sharpen:
                header += "#define RENDERSCALE_SHARPNESS SharpeningStrength\n"
                source = source.replace("out vec4 fragColor;", "uniform float SharpeningStrength;\nout vec4 fragColor;")
            if denoise:
                header += "#define FSR_RCAS_DENOISE\n"
            source = header + source.split("\n", 1)[1]
            label = f"legacy-{shader}-{precision}-{sharpen}-{denoise}"
            path = Path(directory) / f"{label}.frag"
            path.write_text(source)
            subprocess.run(["glslangValidator", str(path)], check=True,
                           stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
            print(f"PASS {label}")


def main():
    for tool in ("glslangValidator", "spirv-dis", "spirv-val"):
        if not shutil.which(tool):
            raise SystemExit(f"Missing required tool: {tool}")
    variants = [(shader, None, False) for shader in ("easu", "rcas", "rgss", "sgss", "blit")]
    variants += [("rcas", strength, denoise)
                 for strength in (0.0, 0.5, 1.0) for denoise in (False, True)]
    with tempfile.TemporaryDirectory(prefix="renderscale-fsr-") as directory:
        check_legacy_shaders(directory)
        for shader, strength, denoise in variants:
            for precision, extension in (("fp32", 0), ("fp16-ext", 1), ("fp16-amd", 2)):
                if extension and shader not in ("easu", "rcas"):
                    continue
                for explicit_gather in (False, True):
                    label = f"{shader}-{precision}-{'explicit' if explicit_gather else 'native'}"
                    if strength is not None:
                        label += f"-sharpen-{strength}" + ("-denoise" if denoise else "")
                    suffix = "_fp16" if extension else ""
                    source = expand_imports((ROOT / "core" / f"{shader}{suffix}.fsh").read_text())
                    defines = f"\n#define RENDERSCALE_FP16 {extension}" if extension else ""
                    if explicit_gather:
                        defines += "\n#define RENDERSCALE_EXPLICIT_GATHER"
                    if strength is not None:
                        defines += f"\n#define RENDERSCALE_SHARPNESS {strength}"
                    if denoise:
                        defines += "\n#define FSR_RCAS_DENOISE"
                    version, body = source.split("\n", 1)
                    source = version + defines + "\n" + body
                    path = Path(directory) / f"{label}.frag"
                    binary = path.with_suffix(".spv")
                    path.write_text(source)
                    for target in ("opengl", "vulkan"):
                        if target == "vulkan" and extension == 2:
                            continue  # Vulkan uses the EXT arithmetic shader variant.
                        target_label = f"{target}-{label}"
                        flags = ["-G"] if target == "opengl" else ["-V", "--target-env", "vulkan1.2"]
                        subprocess.run([
                            "glslangValidator", *flags, "--auto-map-bindings", "--auto-map-locations",
                            "-o", str(binary), str(path),
                        ], check=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
                        validation = [] if target == "opengl" else ["--target-env", "vulkan1.2"]
                        subprocess.run(["spirv-val", *validation, str(binary)], check=True,
                                       stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
                        assembly = subprocess.check_output(["spirv-dis", str(binary)], text=True)
                        # Require real half arithmetic with no int16 or storage features;
                        # fallback must not require the Vulkan shaderFloat16 feature.
                        assert ("OpCapability Float16" in assembly) == bool(extension), target_label
                        assert ("OpTypeFloat 16" in assembly) == bool(extension), target_label
                        assert "OpCapability Int16" not in assembly, target_label
                        assert "OpCapability Storage" not in assembly, target_label
                        if shader == "rcas":
                            # The shared include must retain supersampling's strength blend.
                            assert (" FMix " in assembly) == (strength is not None), target_label
                        print(f"PASS {target_label}")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(error.stdout or str(error))
