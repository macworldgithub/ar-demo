#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
ANDROID_ASSETS="$REPO_ROOT/app/src/main/assets"
RES_DIR="$SCRIPT_DIR/ARFoodDemo/Resources"
MODELS_OUT="$RES_DIR/Models"

echo "==> Syncing dishes.json from Android assets..."
mkdir -p "$MODELS_OUT"
cp "$ANDROID_ASSETS/dishes.json" "$RES_DIR/dishes.json"

# Remove stale .usdz files whose .glb was deleted on Android
for usdz in "$MODELS_OUT"/*.usdz; do
  [ -e "$usdz" ] || continue
  base="$(basename "$usdz" .usdz)"
  if [ ! -f "$ANDROID_ASSETS/models/$base.glb" ]; then
    echo "Removing stale $base.usdz"
    rm -f "$usdz"
  fi
done

echo "==> Converting GLB models to USDZ..."
BLENDER_BIN=""
if [ -x "/Applications/Blender.app/Contents/MacOS/Blender" ]; then
  BLENDER_BIN="/Applications/Blender.app/Contents/MacOS/Blender"
elif command -v blender >/dev/null 2>&1; then
  BLENDER_BIN="$(command -v blender)"
fi

if [ -n "$BLENDER_BIN" ]; then
  "$BLENDER_BIN" --background --python "$SCRIPT_DIR/convert_glb_to_usdz.py" -- \
    "$ANDROID_ASSETS/models" "$MODELS_OUT"
elif command -v usd_from_gltf >/dev/null 2>&1; then
  for glb in "$ANDROID_ASSETS/models"/*.glb; do
    base="$(basename "$glb" .glb)"
    out="$MODELS_OUT/$base.usdz"
    if [ ! -f "$out" ] || [ "$glb" -nt "$out" ]; then
      usd_from_gltf "$glb" "$out"
      echo "[ok] $base.glb -> $base.usdz"
    fi
  done
else
  echo ""
  echo "No CLI GLB->USDZ converter found (Blender or usd_from_gltf)."
  echo "Choose either option:"
  echo "  1) Install Blender:   brew install --cask blender && ./setup-mac.sh"
  echo "  2) Or convert $ANDROID_ASSETS/models/*.glb in Apple Reality Converter"
  echo "     and save the 19 .usdz files into: $MODELS_OUT"
  echo ""
fi

echo "==> Checking XcodeGen..."
if ! command -v xcodegen >/dev/null 2>&1; then
  if command -v brew >/dev/null 2>&1; then
    echo "Installing xcodegen via Homebrew..."
    brew install xcodegen
  else
    echo "Please install Homebrew + XcodeGen (brew install xcodegen), then run: xcodegen generate"
    exit 1
  fi
fi

cd "$SCRIPT_DIR"
xcodegen generate

echo ""
echo "Done! Next steps on your MacBook:"
echo "  1. Open: open \"$SCRIPT_DIR/ARFoodDemo.xcodeproj\""
echo "  2. In Xcode -> ARFoodDemo target -> Signing & Capabilities, select your Apple Team."
echo "  3. Connect your iPhone (or register its UDID in Apple Developer portal for Ad-Hoc .ipa)."
echo "  4. Press Run (Cmd+R) or Product -> Archive -> Distribute App -> Release Testing (Ad Hoc)."
