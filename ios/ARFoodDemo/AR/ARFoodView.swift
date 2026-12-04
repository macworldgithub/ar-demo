import ARKit
import AVFoundation
import RealityKit
import SwiftUI
import UIKit

struct ARPermissionGateView: View {
    let dish: DishConfig
    let onBack: () -> Void
    let onFallbackTo3D: (String?) -> Void

    @State private var cameraStatus: AVAuthorizationStatus = AVCaptureDevice.authorizationStatus(for: .video)
    @State private var arRetryKey = 0

    var body: some View {
        Group {
            if !ARWorldTrackingConfiguration.isSupported {
                Fallback3DView(
                    dish: dish,
                    fallbackBanner: "ARKit world tracking is unavailable on this device",
                    onBack: onBack
                )
            } else {
                switch cameraStatus {
                case .authorized:
                    ARFoodView(
                        dish: dish,
                        onBack: onBack,
                        onOpen3DFallback: { onFallbackTo3D(nil) },
                        onRetryAR: { arRetryKey += 1 }
                    )
                    .id("\(dish.id)-\(arRetryKey)")

                case .notDetermined:
                    GatePromptCard(
                        title: "Camera Access Required",
                        bodyText: "Camera access is needed to detect your table and place \(dish.name) at true 1:1 scale.",
                        primaryLabel: "Allow Camera Access",
                        onPrimary: {
                            AVCaptureDevice.requestAccess(for: .video) { granted in
                                DispatchQueue.main.async {
                                    cameraStatus = granted ? .authorized : .denied
                                }
                            }
                        },
                        secondaryLabel: "View in 3D Instead",
                        onSecondary: { onFallbackTo3D("Camera permission skipped") },
                        onBack: onBack
                    )
                    .onAppear {
                        AVCaptureDevice.requestAccess(for: .video) { granted in
                            DispatchQueue.main.async {
                                cameraStatus = granted ? .authorized : .denied
                            }
                        }
                    }

                default:
                    GatePromptCard(
                        title: "Camera Access Required",
                        bodyText: "Camera permission was denied. Enable it in iPhone Settings to place \(dish.name) on your table, or switch to the 3D viewer.",
                        primaryLabel: "Open App Settings",
                        onPrimary: {
                            if let url = URL(string: UIApplication.openSettingsURLString) {
                                UIApplication.shared.open(url)
                            }
                        },
                        secondaryLabel: "View in 3D Instead",
                        onSecondary: { onFallbackTo3D("Camera permission skipped") },
                        onBack: onBack
                    )
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            cameraStatus = AVCaptureDevice.authorizationStatus(for: .video)
        }
    }
}

private struct GatePromptCard: View {
    let title: String
    let bodyText: String
    let primaryLabel: String
    let onPrimary: () -> Void
    let secondaryLabel: String
    let onSecondary: () -> Void
    let onBack: () -> Void

    var body: some View {
        ZStack {
            AppTheme.surfaceDark.ignoresSafeArea()

            VStack {
                HStack {
                    Button(action: onBack) {
                        Text("← Menu")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(AppTheme.cardBg)
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .stroke(Color.white.opacity(0.14), lineWidth: 1)
                            )
                    }
                    .buttonStyle(.plain)
                    Spacer()
                }
                Spacer()
            }
            .padding(24)

            VStack(spacing: 14) {
                Text(title)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(.white)
                    .multilineTextAlignment(.center)
                Text(bodyText)
                    .font(.system(size: 14))
                    .foregroundColor(AppTheme.mutedText)
                    .multilineTextAlignment(.center)

                Button(action: onPrimary) {
                    Text(primaryLabel)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(AppTheme.accentOrange)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain)
                .padding(.top, 4)

                Button(action: onSecondary) {
                    Text(secondaryLabel)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(Color.white.opacity(0.22), lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
            }
            .padding(24)
            .background(AppTheme.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(Color.white.opacity(0.10), lineWidth: 1)
            )
            .padding(.horizontal, 24)
        }
    }
}

struct ARFoodView: View {
    let dish: DishConfig
    let onBack: () -> Void
    let onOpen3DFallback: () -> Void
    let onRetryAR: () -> Void

    @State private var selectedPortion: DishPortion
    @State private var selectedPlateColor: PlateColor = .classic
    @State private var currentYawRad: Float
    @State private var resetTrigger = 0

    @State private var isModelLoading = true
    @State private var modelLoadError: String?
    @State private var sessionError: String?
    @State private var trackingHint: String?
    @State private var hasDetectedPlane = false
    @State private var isPlaced = false
    @State private var isTrackingLost = false

    init(
        dish: DishConfig,
        onBack: @escaping () -> Void,
        onOpen3DFallback: @escaping () -> Void,
        onRetryAR: @escaping () -> Void
    ) {
        self.dish = dish
        self.onBack = onBack
        self.onOpen3DFallback = onOpen3DFallback
        self.onRetryAR = onRetryAR
        _selectedPortion = State(initialValue: dish.defaultPortion())
        _currentYawRad = State(initialValue: dish.defaultRotationYDeg * .pi / 180.0)
    }

    private var statusText: String {
        if let sErr = sessionError { return sErr }
        if let mErr = modelLoadError { return mErr }
        if isModelLoading { return "Loading 3D dish model..." }
        if isTrackingLost { return "Tracking paused — point camera back at the table" }
        if isPlaced { return "Drag dish to move • Twist with 2 fingers to rotate" }
        if let hint = trackingHint { return hint }
        if hasDetectedPlane { return "Surface ready — tap the table to place dish" }
        return "Slowly sweep camera over a flat table"
    }

    var body: some View {
        ZStack {
            ARTabletopContainer(
                dish: dish,
                selectedPortion: selectedPortion,
                selectedPlateColor: selectedPlateColor,
                yawRad: currentYawRad,
                resetTrigger: resetTrigger,
                onYawChanged: { currentYawRad = $0 },
                onModelStateChanged: { loading, error in
                    isModelLoading = loading
                    modelLoadError = error
                },
                onSessionStateChanged: { hasPlane, placed, lost, hint, error in
                    hasDetectedPlane = hasPlane
                    isPlaced = placed
                    isTrackingLost = lost
                    trackingHint = hint
                    if let error {
                        sessionError = error
                    }
                }
            )
            .ignoresSafeArea()

            VStack {
                VStack(spacing: 8) {
                    HStack {
                        Button(action: onBack) {
                            Text("← Menu")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(AppTheme.cardBg)
                                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                                        .stroke(Color.white.opacity(0.14), lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)

                        Spacer()

                        Button(action: onOpen3DFallback) {
                            Text("3D View")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(AppTheme.cardBg)
                                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                                        .stroke(Color.white.opacity(0.14), lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)
                    }

                    StatusBanner(
                        text: statusText,
                        isLoading: isModelLoading,
                        isError: sessionError != nil || modelLoadError != nil
                    )

                    if sessionError != nil {
                        HStack(spacing: 10) {
                            Button {
                                sessionError = nil
                                onRetryAR()
                            } label: {
                                Text("Retry AR")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(.white)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 10)
                                    .background(AppTheme.accentOrange)
                                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            }
                            .buttonStyle(.plain)

                            Button(action: onOpen3DFallback) {
                                Text("3D Viewer")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(.white)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 10)
                                    .background(AppTheme.chipBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.top, 2)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)

                Spacer()

                DishControlPanel(
                    dish: dish,
                    selectedPortion: selectedPortion,
                    selectedPlateColor: selectedPlateColor,
                    showActionButtons: isPlaced,
                    scaleBadgeLabel: "Ø \(selectedPortion.diameterCm) cm • True 1:1",
                    onPortionSelected: { selectedPortion = $0 },
                    onPlateColorSelected: { selectedPlateColor = $0 },
                    onRotateClick: {
                        currentYawRad += .pi / 4.0
                    },
                    onResetClick: {
                        currentYawRad = dish.defaultRotationYDeg * .pi / 180.0
                        selectedPortion = dish.defaultPortion()
                        resetTrigger += 1
                    }
                )
                .padding(.horizontal, 16)
                .padding(.bottom, 14)
            }

            if !isPlaced && !isModelLoading && sessionError == nil && modelLoadError == nil {
                ScanningCoachOverlay(hasDetectedPlane: hasDetectedPlane)
                    .allowsHitTesting(false)
            }

            if isPlaced && isTrackingLost {
                VStack(spacing: 10) {
                    ProgressView()
                        .tint(AppTheme.accentOrange)
                    Text("Restoring table lock…")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.white)
                    Text("Aim back at the table with good lighting")
                        .font(.system(size: 12))
                        .foregroundColor(AppTheme.mutedText)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 22)
                .padding(.vertical, 16)
                .background(AppTheme.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .stroke(AppTheme.accentOrange.opacity(0.5), lineWidth: 1)
                )
                .allowsHitTesting(false)
            }
        }
    }
}

private struct ScanningCoachOverlay: View {
    let hasDetectedPlane: Bool
    @State private var pulse = false

    var body: some View {
        let ringColor = hasDetectedPlane ? AppTheme.accentOrange : Color.white.opacity(0.78)
        VStack(spacing: 10) {
            ZStack {
                Circle()
                    .stroke(ringColor, lineWidth: 3)
                    .frame(width: 82, height: 82)
                    .scaleEffect(pulse ? 1.08 : 0.86)
                Circle()
                    .fill(ringColor.opacity(0.25))
                    .frame(width: 20, height: 20)
                    .scaleEffect(pulse ? 1.08 : 0.86)
            }
            .animation(.easeInOut(duration: 1.2).repeatForever(autoreverses: true), value: pulse)
            .onAppear { pulse = true }

            Text(hasDetectedPlane ? "Tap anywhere on the highlighted surface" : "Move phone gently side-to-side to scan table")
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.white)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(AppTheme.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .stroke(Color.white.opacity(0.12), lineWidth: 1)
                )
        }
        .padding(.bottom, 80)
    }
}

private struct ARTabletopContainer: UIViewRepresentable {
    let dish: DishConfig
    let selectedPortion: DishPortion
    let selectedPlateColor: PlateColor
    let yawRad: Float
    let resetTrigger: Int
    let onYawChanged: (Float) -> Void
    let onModelStateChanged: (Bool, String?) -> Void
    let onSessionStateChanged: (Bool, Bool, Bool, String?, String?) -> Void

    final class Coordinator: NSObject, ARSessionDelegate {
        weak var arView: ARView?
        var dish: DishConfig
        var selectedPortion: DishPortion
        var yawRad: Float
        var onYawChanged: (Float) -> Void
        var onModelStateChanged: (Bool, String?) -> Void
        var onSessionStateChanged: (Bool, Bool, Bool, String?, String?) -> Void

        var pivotEntity = Entity()
        var modelEntity: Entity?
        var dishAnchor: AnchorEntity?
        var loadTask: Task<Void, Never>?

        var lastResetTrigger = 0
        var lastDiameterMeters: Float = -1
        var lastPlateColor: PlateColor?

        var hasDetectedPlane = false
        var isTrackingLost = false
        var trackingLostSince: CFTimeInterval = 0
        var isDragging = false
        var dragOffsetX: Float = 0
        var dragOffsetZ: Float = 0

        init(
            dish: DishConfig,
            selectedPortion: DishPortion,
            yawRad: Float,
            onYawChanged: @escaping (Float) -> Void,
            onModelStateChanged: @escaping (Bool, String?) -> Void,
            onSessionStateChanged: @escaping (Bool, Bool, Bool, String?, String?) -> Void
        ) {
            self.dish = dish
            self.selectedPortion = selectedPortion
            self.yawRad = yawRad
            self.onYawChanged = onYawChanged
            self.onModelStateChanged = onModelStateChanged
            self.onSessionStateChanged = onSessionStateChanged
        }

        func loadModel(plateColor: PlateColor) {
            loadTask?.cancel()
            modelEntity?.removeFromParent()
            modelEntity = nil
            DispatchQueue.main.async {
                self.onModelStateChanged(true, nil)
            }

            guard let url = dish.usdzURL() else {
                DispatchQueue.main.async {
                    self.onModelStateChanged(
                        false,
                        "Missing USDZ model (\(self.dish.usdzResourceName).usdz). Run ios/setup-mac.sh first."
                    )
                }
                return
            }

            loadTask = Task { @MainActor in
                do {
                    let entity = try await loadDishEntityAsync(url: url)
                    guard !Task.isCancelled else { return }
                    applyTrueScale(to: entity, targetDiameterMeters: selectedPortion.diameterMeters)
                    applyPlateColor(
                        to: entity,
                        ceramicKeyword: dish.ceramicMaterialKeyword,
                        supportsPlateColor: dish.supportsPlateColor,
                        plateColor: plateColor
                    )
                    lastDiameterMeters = selectedPortion.diameterMeters
                    lastPlateColor = plateColor
                    pivotEntity.orientation = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
                    pivotEntity.addChild(entity)
                    modelEntity = entity
                    onModelStateChanged(false, nil)
                } catch {
                    if !Task.isCancelled {
                        onModelStateChanged(false, error.localizedDescription)
                    }
                }
            }
        }

        func resetPlacement() {
            dishAnchor?.removeFromParent()
            dishAnchor = nil
            isTrackingLost = false
            trackingLostSince = 0
            isDragging = false
            pivotEntity.orientation = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
            DispatchQueue.main.async {
                self.onSessionStateChanged(self.hasDetectedPlane, false, false, nil, nil)
            }
        }

        @objc func handleTap(_ recognizer: UITapGestureRecognizer) {
            guard dishAnchor == nil, !isTrackingLost, modelEntity != nil, let arView else { return }
            let location = recognizer.location(in: arView)
            let results = arView.raycast(from: location, allowing: .existingPlaneGeometry, alignment: .horizontal)
            guard let first = results.first else { return }

            let pos = SIMD3<Float>(
                first.worldTransform.columns.3.x,
                first.worldTransform.columns.3.y,
                first.worldTransform.columns.3.z
            )
            let anchor = AnchorEntity(world: pos)
            if let model = modelEntity {
                applyTrueScale(to: model, targetDiameterMeters: selectedPortion.diameterMeters)
                lastDiameterMeters = selectedPortion.diameterMeters
            }
            pivotEntity.orientation = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
            anchor.addChild(pivotEntity)
            arView.scene.addAnchor(anchor)
            dishAnchor = anchor
            DispatchQueue.main.async {
                self.onSessionStateChanged(self.hasDetectedPlane, true, false, nil, nil)
            }
        }

        @objc func handlePan(_ recognizer: UIPanGestureRecognizer) {
            guard let anchor = dishAnchor, !isTrackingLost, let arView else {
                isDragging = false
                return
            }
            let loc = recognizer.location(in: arView)

            switch recognizer.state {
            case .began:
                guard let hit = arView.raycast(from: loc, allowing: .existingPlaneGeometry, alignment: .horizontal).first else {
                    return
                }
                let hx = hit.worldTransform.columns.3.x
                let hz = hit.worldTransform.columns.3.z
                let ap = anchor.position(relativeTo: nil)
                let dist = hypot(hx - ap.x, hz - ap.z)
                let maxGrabRadius = selectedPortion.diameterMeters * 0.75 + 0.06
                if dist <= maxGrabRadius {
                    dragOffsetX = ap.x - hx
                    dragOffsetZ = ap.z - hz
                    isDragging = true
                }
            case .changed:
                guard isDragging,
                      let hit = arView.raycast(from: loc, allowing: .existingPlaneGeometry, alignment: .horizontal).first else {
                    return
                }
                let t = hit.worldTransform.columns.3
                anchor.position = SIMD3<Float>(t.x + dragOffsetX, t.y, t.z + dragOffsetZ)
            case .ended, .cancelled, .failed:
                isDragging = false
            default:
                break
            }
        }

        @objc func handleRotation(_ recognizer: UIRotationGestureRecognizer) {
            guard dishAnchor != nil, !isTrackingLost else { return }
            if recognizer.state == .began || recognizer.state == .changed {
                yawRad -= Float(recognizer.rotation)
                recognizer.rotation = 0
                pivotEntity.orientation = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
                let updated = yawRad
                DispatchQueue.main.async {
                    self.onYawChanged(updated)
                }
            }
        }

        // MARK: - ARSessionDelegate

        func session(_ session: ARSession, didUpdate frame: ARFrame) {
            let planesPresent = frame.anchors.contains { anchor in
                guard let plane = anchor as? ARPlaneAnchor else { return false }
                return plane.alignment == .horizontal
            }

            let trackingNormal: Bool
            let hint: String?
            switch frame.camera.trackingState {
            case .normal:
                trackingNormal = true
                hint = nil
            case .limited(let reason):
                trackingNormal = false
                switch reason {
                case .excessiveMotion: hint = "Move phone more slowly"
                case .insufficientFeatures: hint = "Point at a textured table surface"
                case .relocalizing: hint = "Relocalizing table…"
                default: hint = "Keep phone pointed at the table"
                }
            case .notAvailable:
                trackingNormal = false
                hint = "Camera tracking initializing…"
            }

            var changed = false
            if hasDetectedPlane != planesPresent {
                hasDetectedPlane = planesPresent
                changed = true
            }

            if let anchor = dishAnchor {
                if trackingNormal {
                    trackingLostSince = 0
                    if isTrackingLost {
                        isTrackingLost = false
                        anchor.isEnabled = true
                        changed = true
                    }
                } else {
                    let now = CACurrentMediaTime()
                    if trackingLostSince == 0 {
                        trackingLostSince = now
                    } else if now - trackingLostSince >= 1.5 && !isTrackingLost {
                        isTrackingLost = true
                        anchor.isEnabled = false
                        changed = true
                    }
                }
            } else {
                trackingLostSince = 0
                if isTrackingLost {
                    isTrackingLost = false
                    changed = true
                }
                changed = true
            }

            if changed {
                let placed = dishAnchor != nil
                let lost = isTrackingLost
                let hasPlane = hasDetectedPlane
                DispatchQueue.main.async {
                    self.onSessionStateChanged(hasPlane, placed, lost, hint, nil)
                }
            }
        }

        func session(_ session: ARSession, didFailWithError error: Error) {
            DispatchQueue.main.async {
                self.onSessionStateChanged(
                    self.hasDetectedPlane,
                    self.dishAnchor != nil,
                    self.isTrackingLost,
                    nil,
                    error.localizedDescription.isEmpty ? "AR session interrupted. Retry AR or switch to 3D view." : error.localizedDescription
                )
            }
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(
            dish: dish,
            selectedPortion: selectedPortion,
            yawRad: yawRad,
            onYawChanged: onYawChanged,
            onModelStateChanged: onModelStateChanged,
            onSessionStateChanged: onSessionStateChanged
        )
    }

    func makeUIView(context: Context) -> ARView {
        let arView = ARView(frame: .zero, cameraMode: .ar, automaticallyConfigureSession: false)
        context.coordinator.arView = arView
        arView.session.delegate = context.coordinator

        let config = ARWorldTrackingConfiguration()
        config.planeDetection = [.horizontal]
        config.environmentTexturing = .automatic
        config.isLightEstimationEnabled = true
        config.isAutoFocusEnabled = false
        arView.session.run(config, options: [.resetTracking, .removeExistingAnchors])

        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleTap(_:)))
        let pan = UIPanGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handlePan(_:)))
        pan.minimumNumberOfTouches = 1
        pan.maximumNumberOfTouches = 1
        let rotate = UIRotationGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleRotation(_:)))
        arView.addGestureRecognizer(tap)
        arView.addGestureRecognizer(pan)
        arView.addGestureRecognizer(rotate)

        context.coordinator.loadModel(plateColor: selectedPlateColor)
        return arView
    }

    func updateUIView(_ uiView: ARView, context: Context) {
        let coord = context.coordinator
        coord.selectedPortion = selectedPortion

        if coord.lastResetTrigger != resetTrigger {
            coord.lastResetTrigger = resetTrigger
            coord.yawRad = yawRad
            coord.resetPlacement()
        }

        if abs(coord.yawRad - yawRad) > 1e-4 {
            coord.yawRad = yawRad
            coord.pivotEntity.orientation = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
        }

        if let model = coord.modelEntity {
            if abs(coord.lastDiameterMeters - selectedPortion.diameterMeters) > 1e-5 {
                applyTrueScale(to: model, targetDiameterMeters: selectedPortion.diameterMeters)
                coord.lastDiameterMeters = selectedPortion.diameterMeters
            }
            if coord.lastPlateColor != selectedPlateColor {
                applyPlateColor(
                    to: model,
                    ceramicKeyword: dish.ceramicMaterialKeyword,
                    supportsPlateColor: dish.supportsPlateColor,
                    plateColor: selectedPlateColor
                )
                coord.lastPlateColor = selectedPlateColor
            }
        }
    }

    static func dismantleUIView(_ uiView: ARView, coordinator: Coordinator) {
        coordinator.loadTask?.cancel()
        coordinator.loadTask = nil
        uiView.session.pause()
        uiView.scene.anchors.removeAll()
    }
}
