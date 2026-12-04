# AR Food Dishes — iOS Build Guide (SwiftUI + RealityKit + ARKit)

Native iOS companion app (`iOS 16.0+`) sharing the exact same dish catalog (`app/src/main/assets/dishes.json`) and 19 food models as the Android app.

## Features
- **Menu:** Dark restaurant dish cards with prices, calories, portion counts, **View in AR**, and **3D View**.
- **AR Tabletop View:** Horizontal plane detection, tap-to-place at true `1:1` real-world scale, 1-finger drag, 2-finger twist rotation, ceramic plate glaze switching (`Yakisoba`), fixed camera focus, and a 1.5s tracking-loss grace period for close-up inspection.
- **Bounded 3D View:** Orbit 360°, bounded `0.65x`–`1.85x` pinch-to-zoom inside the stage between header and bottom controls, warm 3/4 key + soft fill lighting, portion sizing, and Reset.

## Setup & Build on Your MacBook

1. **Pull the repo** on your MacBook:
   ```bash
   git clone https://github.com/macworldgithub/ar-demo.git
   cd ar-demo/ios
   ```
2. **Install Blender (for automatic `.glb` → `.usdz` conversion) & XcodeGen**, then run the setup script:
   ```bash
   brew install --cask blender
   brew install xcodegen
   chmod +x setup-mac.sh
   ./setup-mac.sh
   ```
   *(Prefer Apple's free **Reality Converter** app instead of Blender? Export all `.glb` files from `app/src/main/assets/models/` as `.usdz` into `ios/ARFoodDemo/Resources/Models/` and run `./setup-mac.sh`.)*
3. **Open in Xcode:**
   ```bash
   open ARFoodDemo.xcodeproj
   ```
4. **Sign & Deploy (with your UDID / MacBook):**
   - Select the `ARFoodDemo` target → **Signing & Capabilities** → pick your **Team**.
   - **Direct iPhone install:** Plug in the iPhone (or select it wirelessly) and press **Run (`Cmd+R`)**.
   - **Shareable `.ipa` for a registered UDID:** Register the tester's UDID in your Apple Developer portal → **Product → Archive → Distribute App → Custom → Release Testing (Ad Hoc)**.
