import RealityKit
import SwiftUI
import UIKit

struct Fallback3DView: View {
    let dish: DishConfig
    let fallbackBanner: String?
    let onBack: () -> Void

    @State private var selectedPortion: DishPortion
    @State private var selectedPlateColor: PlateColor = .classic
    @State private var yawRad: Float
    @State private var pitchRad: Float = 0
    @State private var zoomFactor: Float = 1.0
    @State private var dragStartYaw: Float = 0
    @State private var dragStartPitch: Float = 0
    @State private var pinchStartZoom: Float = 1.0
    @State private var isDragging = false
    @State private var isPinching = false

    @State private var isModelLoading = true
    @State private var modelLoadError: String?
    @State private var modelLoaded = false

    init(dish: DishConfig, fallbackBanner: String?, onBack: @escaping () -> Void) {
        self.dish = dish
        self.fallbackBanner = fallbackBanner
        self.onBack = onBack
        _selectedPortion = State(initialValue: dish.defaultPortion())
        _yawRad = State(initialValue: dish.defaultRotationYDeg * .pi / 180.0)
    }

    private var previewHalfExtent: Float {
        let defaultCm = max(dish.defaultPortion().diameterCm, 1)
        let ratio = min(max(Float(selectedPortion.diameterCm) / Float(defaultCm), 0.80), 1.08)
        return 0.105 * ratio
    }

    private var statusText: String {
        if let err = modelLoadError { return err }
        if isModelLoading { return "Loading 3D dish model..." }
        if let banner = fallbackBanner, !banner.isEmpty {
            return "\(banner) • Drag to orbit • Pinch to zoom"
        }
        return "Drag to orbit • Pinch to zoom"
    }

    var body: some View {
        VStack(spacing: 0) {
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

                    Text("Interactive 3D")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(AppTheme.accentOrange)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(AppTheme.cardBg)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .stroke(AppTheme.accentOrange.opacity(0.45), lineWidth: 1)
                        )
                }

                StatusBanner(
                    text: statusText,
                    isLoading: isModelLoading,
                    isError: modelLoadError != nil
                )
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 6)

            ZStack {
                Reality3DStageView(
                    dish: dish,
                    previewHalfExtent: previewHalfExtent,
                    selectedPlateColor: selectedPlateColor,
                    yawRad: yawRad,
                    pitchRad: pitchRad,
                    zoomFactor: zoomFactor,
                    onLoadingStateChanged: { loading, error, loaded in
                        isModelLoading = loading
                        modelLoadError = error
                        modelLoaded = loaded
                    }
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
                .contentShape(Rectangle())
                .simultaneousGesture(
                    DragGesture(minimumDistance: 2)
                        .onChanged { value in
                            if !isDragging {
                                isDragging = true
                                dragStartYaw = yawRad
                                dragStartPitch = pitchRad
                            }
                            let sens: Float = 0.0085
                            yawRad = dragStartYaw + Float(value.translation.width) * sens
                            pitchRad = min(max(dragStartPitch + Float(value.translation.height) * sens, -0.78), 0.95)
                        }
                        .onEnded { _ in
                            isDragging = false
                        }
                )
                .simultaneousGesture(
                    MagnificationGesture()
                        .onChanged { scale in
                            if !isPinching {
                                isPinching = true
                                pinchStartZoom = zoomFactor
                            }
                            let s = Float(scale)
                            if s.isFinite && s > 0 {
                                zoomFactor = min(max(pinchStartZoom * s, 0.65), 1.85)
                            }
                        }
                        .onEnded { _ in
                            isPinching = false
                        }
                )
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .clipped()

            DishControlPanel(
                dish: dish,
                selectedPortion: selectedPortion,
                selectedPlateColor: selectedPlateColor,
                showActionButtons: modelLoaded,
                scaleBadgeLabel: "Ø \(selectedPortion.diameterCm) cm • 3D Preview",
                onPortionSelected: { selectedPortion = $0 },
                onPlateColorSelected: { selectedPlateColor = $0 },
                onRotateClick: {
                    yawRad += .pi / 4.0
                },
                onResetClick: {
                    yawRad = dish.defaultRotationYDeg * .pi / 180.0
                    pitchRad = 0
                    zoomFactor = 1.0
                    selectedPortion = dish.defaultPortion()
                }
            )
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(
            LinearGradient(
                colors: [
                    Color(red: 0x1A / 255.0, green: 0x1F / 255.0, blue: 0x2B / 255.0),
                    Color(red: 0x0E / 255.0, green: 0x11 / 255.0, blue: 0x17 / 255.0)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()
        )
    }
}

private struct Reality3DStageView: UIViewRepresentable {
    let dish: DishConfig
    let previewHalfExtent: Float
    let selectedPlateColor: PlateColor
    let yawRad: Float
    let pitchRad: Float
    let zoomFactor: Float
    let onLoadingStateChanged: (Bool, String?, Bool) -> Void

    final class Coordinator {
        var arView: ARView?
        var pivotEntity = Entity()
        var modelEntity: Entity?
        var loadedDishId: String?
        var loadTask: Task<Void, Never>?
        var lastHalfExtent: Float = -1
        var lastPlateColor: PlateColor?
    }

    func makeCoordinator() -> Coordinator {
        Coordinator()
    }

    func makeUIView(context: Context) -> ARView {
        let arView = ARView(frame: .zero, cameraMode: .nonAR, automaticallyConfigureSession: false)
        arView.environment.background = .color(.clear)

        let stageAnchor = AnchorEntity(world: .zero)

        let camera = PerspectiveCamera()
        camera.camera.fieldOfViewInDegrees = 45
        camera.look(at: .zero, from: SIMD3<Float>(0, 0.19, 0.32), relativeTo: nil)
        stageAnchor.addChild(camera)

        // Warm 3/4 key + soft front-left fill + subtle rim matching AR View lighting
        let keyLight = DirectionalLight()
        keyLight.light.color = UIColor(red: 1.0, green: 0.98, blue: 0.95, alpha: 1.0)
        keyLight.light.intensity = 2200
        keyLight.shadow = DirectionalLightComponent.Shadow(maximumDistance: 2.0, depthBias: 0.002)
        keyLight.look(at: .zero, from: SIMD3<Float>(0.35, 0.82, 0.45), relativeTo: nil)
        stageAnchor.addChild(keyLight)

        let fillLight = DirectionalLight()
        fillLight.light.color = UIColor(red: 0.96, green: 0.97, blue: 1.0, alpha: 1.0)
        fillLight.light.intensity = 900
        fillLight.look(at: .zero, from: SIMD3<Float>(-0.55, 0.45, 0.70), relativeTo: nil)
        stageAnchor.addChild(fillLight)

        let rimLight = DirectionalLight()
        rimLight.light.color = UIColor(red: 1.0, green: 0.96, blue: 0.92, alpha: 1.0)
        rimLight.light.intensity = 550
        rimLight.look(at: .zero, from: SIMD3<Float>(0.0, 0.45, -0.80), relativeTo: nil)
        stageAnchor.addChild(rimLight)

        stageAnchor.addChild(context.coordinator.pivotEntity)
        arView.scene.addAnchor(stageAnchor)
        context.coordinator.arView = arView

        loadModelIfNeeded(context: context)
        return arView
    }

    func updateUIView(_ uiView: ARView, context: Context) {
        let coord = context.coordinator
        if coord.loadedDishId != dish.id {
            loadModelIfNeeded(context: context)
        }

        if let model = coord.modelEntity {
            if abs(coord.lastHalfExtent - previewHalfExtent) > 1e-5 {
                applyPreviewScale(to: model, targetMaxHalfExtentMeters: previewHalfExtent)
                coord.lastHalfExtent = previewHalfExtent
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

        let yawQ = simd_quatf(angle: yawRad, axis: SIMD3<Float>(0, 1, 0))
        let pitchQ = simd_quatf(angle: pitchRad, axis: SIMD3<Float>(1, 0, 0))
        coord.pivotEntity.orientation = pitchQ * yawQ
        coord.pivotEntity.scale = SIMD3<Float>(repeating: zoomFactor)
    }

    static func dismantleUIView(_ uiView: ARView, coordinator: Coordinator) {
        coordinator.loadTask?.cancel()
        coordinator.loadTask = nil
        uiView.scene.anchors.removeAll()
    }

    private func loadModelIfNeeded(context: Context) {
        let coord = context.coordinator
        coord.loadTask?.cancel()
        coord.loadedDishId = dish.id
        coord.modelEntity?.removeFromParent()
        coord.modelEntity = nil
        coord.lastHalfExtent = -1
        coord.lastPlateColor = nil

        DispatchQueue.main.async {
            onLoadingStateChanged(true, nil, false)
        }

        guard let url = dish.usdzURL() else {
            DispatchQueue.main.async {
                onLoadingStateChanged(
                    false,
                    "Missing USDZ model (\(dish.usdzResourceName).usdz). Run ios/setup-mac.sh first.",
                    false
                )
            }
            return
        }

        coord.loadTask = Task { @MainActor in
            do {
                let entity = try await loadDishEntityAsync(url: url)
                guard !Task.isCancelled, coord.loadedDishId == dish.id else { return }
                applyPreviewScale(to: entity, targetMaxHalfExtentMeters: previewHalfExtent)
                applyPlateColor(
                    to: entity,
                    ceramicKeyword: dish.ceramicMaterialKeyword,
                    supportsPlateColor: dish.supportsPlateColor,
                    plateColor: selectedPlateColor
                )
                coord.lastHalfExtent = previewHalfExtent
                coord.lastPlateColor = selectedPlateColor
                coord.pivotEntity.addChild(entity)
                coord.modelEntity = entity
                onLoadingStateChanged(false, nil, true)
            } catch {
                if !Task.isCancelled {
                    onLoadingStateChanged(false, error.localizedMessageOrDefault("Failed to load 3D dish model."), false)
                }
            }
        }
    }
}

private extension Error {
    func localizedMessageOrDefault(_ fallback: String) -> String {
        localizedDescription.isEmpty ? fallback : localizedDescription
    }
}
