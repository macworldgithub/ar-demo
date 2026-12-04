"""Headless Blender script to batch-convert .glb models into .usdz for iOS RealityKit."""

import os
import sys

import bpy


def main() -> None:
    if "--" not in sys.argv:
        raise SystemExit("Usage: blender --background --python convert_glb_to_usdz.py -- <input_dir> <output_dir> [--force]")
    args = sys.argv[sys.argv.index("--") + 1 :]
    if len(args) < 2:
        raise SystemExit("Expected <input_dir> <output_dir> [--force]")

    input_dir = os.path.abspath(args[0])
    output_dir = os.path.abspath(args[1])
    force = "--force" in args[2:]

    os.makedirs(output_dir, exist_ok=True)
    glb_files = sorted(f for f in os.listdir(input_dir) if f.lower().endswith(".glb"))
    if not glb_files:
        raise SystemExit(f"No .glb files found in {input_dir}")

    for fname in glb_files:
        src = os.path.join(input_dir, fname)
        dst = os.path.join(output_dir, os.path.splitext(fname)[0] + ".usdz")
        if not force and os.path.exists(dst) and os.path.getmtime(dst) >= os.path.getmtime(src):
            print(f"[skip] {os.path.basename(dst)} is up to date")
            continue

        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.ops.import_scene.gltf(filepath=src)
        bpy.ops.wm.usd_export(
            filepath=dst,
            export_materials=True,
            export_textures=True,
        )
        print(f"[ok] {fname} -> {os.path.basename(dst)}")


if __name__ == "__main__":
    main()
