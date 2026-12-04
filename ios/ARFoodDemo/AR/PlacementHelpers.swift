import Combine
import Foundation
import RealityKit
import UIKit

@MainActor
func loadDishEntityAsync(url: URL) async throws -> Entity {
    try await withCheckedThrowingContinuation { continuation in
        var cancellable: AnyCancellable?
        var completed = false
        cancellable = Entity.loadAsync(contentsOf: url)
            .receive(on: DispatchQueue.main)
            .sink(
                receiveCompletion: { completion in
                    if case .failure(let error) = completion, !completed {
                        completed = true
                        continuation.resume(throwing: error)
                    }
                    cancellable?.cancel()
                },
                receiveValue: { entity in
                    if !completed {
                        completed = true
                        continuation.resume(returning: entity)
                    }
                }
            )
    }
}

/// Scales [entity] so its horizontal footprint (`max(widthX, depthZ)`) equals [targetDiameterMeters],
/// centers X/Z on `(0, 0)`, and places the bottom flush on `y = 0`.
func applyTrueScale(to entity: Entity, targetDiameterMeters: Float) {
    entity.scale = .one
    entity.position = .zero
    let bounds = entity.visualBounds(relativeTo: entity.parent)
    let horizExtent = max(bounds.extents.x, bounds.extents.z, 1e-4)
    let s = targetDiameterMeters / horizExtent
    entity.scale = SIMD3<Float>(repeating: s)
    let c = bounds.center
    entity.position = SIMD3<Float>(
        -c.x * s,
        -bounds.min.y * s,
        -c.z * s
    )
}

/// Scales [entity] so its largest 3D half-extent equals [targetMaxHalfExtentMeters]
/// and centers all three axes on `(0, 0, 0)` for bounded 3D preview framing.
func applyPreviewScale(to entity: Entity, targetMaxHalfExtentMeters: Float) {
    entity.scale = .one
    entity.position = .zero
    let bounds = entity.visualBounds(relativeTo: entity.parent)
    let maxHalf = max(bounds.extents.x, bounds.extents.y, bounds.extents.z) * 0.5
    let s = targetMaxHalfExtentMeters / max(maxHalf, 1e-4)
    entity.scale = SIMD3<Float>(repeating: s)
    let c = bounds.center
    entity.position = SIMD3<Float>(
        -c.x * s,
        -c.y * s,
        -c.z * s
    )
}

/// Updates only the ceramic plate PBR material (if the dish specifies one) using dielectric parameters.
func applyPlateColor(
    to entity: Entity,
    ceramicKeyword: String?,
    supportsPlateColor: Bool,
    plateColor: PlateColor
) {
    guard supportsPlateColor, let keyword = ceramicKeyword?.trimmingCharacters(in: .whitespacesAndNewlines), !keyword.isEmpty else {
        return
    }
    updateCeramicMaterials(in: entity, keyword: keyword, plateColor: plateColor)
}

private func updateCeramicMaterials(in entity: Entity, keyword: String, plateColor: PlateColor) {
    if let modelEntity = entity as? ModelEntity, var model = modelEntity.model {
        let nodeMatches = modelEntity.name.localizedCaseInsensitiveContains(keyword)
        var changed = false
        let updatedMaterials: [RealityKit.Material] = model.materials.map { mat in
            let matNameMatches = (mat as? PhysicallyBasedMaterial)?.name?.localizedCaseInsensitiveContains(keyword) == true
            guard nodeMatches || matNameMatches else { return mat }
            changed = true
            var pbr = (mat as? PhysicallyBasedMaterial) ?? PhysicallyBasedMaterial()
            pbr.baseColor = .init(tint: plateColor.uiColor)
            pbr.metallic = .init(floatLiteral: plateColor.metallic)
            pbr.roughness = .init(floatLiteral: plateColor.roughness)
            return pbr
        }
        if changed {
            model.materials = updatedMaterials
            modelEntity.model = model
        }
    }
    for child in entity.children {
        updateCeramicMaterials(in: child, keyword: keyword, plateColor: plateColor)
    }
}
