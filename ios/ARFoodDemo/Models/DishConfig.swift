import Foundation
import SwiftUI
import UIKit

struct DishPortion: Codable, Identifiable, Hashable {
    let id: String
    let label: String
    let diameterCm: Int

    var diameterMeters: Float {
        Float(diameterCm) / 100.0
    }
}

struct DishConfig: Codable, Identifiable, Hashable {
    let id: String
    let name: String
    let subtitle: String
    let description: String
    let priceLabel: String
    let caloriesLabel: String
    let modelAssetPath: String
    let defaultDiameterCm: Int
    let defaultRotationYDeg: Float
    let ceramicMaterialKeyword: String?
    let supportsPlateColor: Bool
    let portions: [DishPortion]

    var usdzResourceName: String {
        let filename = (modelAssetPath as NSString).lastPathComponent
        return (filename as NSString).deletingPathExtension
    }

    func usdzURL() -> URL? {
        Bundle.main.url(forResource: usdzResourceName, withExtension: "usdz", subdirectory: "Models")
            ?? Bundle.main.url(forResource: usdzResourceName, withExtension: "usdz")
    }

    func defaultPortion() -> DishPortion {
        portions.first(where: { $0.diameterCm == defaultDiameterCm })
            ?? portions.first
            ?? DishPortion(id: "regular", label: "Regular", diameterCm: defaultDiameterCm)
    }
}

enum PlateColor: String, CaseIterable, Identifiable {
    case classic = "Classic"
    case porcelain = "White"
    case obsidian = "Black"
    case terracotta = "Terracotta"
    case cobalt = "Cobalt"
    case matcha = "Matcha"
    case ochre = "Gold"

    var id: String { rawValue }
    var label: String { rawValue }

    var hex: UInt {
        switch self {
        case .classic: return 0xE6E4DF
        case .porcelain: return 0xF5F5F2
        case .obsidian: return 0x23262B
        case .terracotta: return 0xC4573B
        case .cobalt: return 0x2A528A
        case .matcha: return 0x6D8B68
        case .ochre: return 0xD6A23E
        }
    }

    var metallic: Float { 0.0 }

    var roughness: Float {
        switch self {
        case .classic: return 0.12
        case .porcelain: return 0.14
        case .obsidian: return 0.42
        case .terracotta: return 0.38
        case .cobalt: return 0.15
        case .matcha: return 0.30
        case .ochre: return 0.24
        }
    }

    var color: Color {
        Color(
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0
        )
    }

    var uiColor: UIColor {
        UIColor(
            red: CGFloat((hex >> 16) & 0xFF) / 255.0,
            green: CGFloat((hex >> 8) & 0xFF) / 255.0,
            blue: CGFloat(hex & 0xFF) / 255.0,
            alpha: 1.0
        )
    }
}

enum DishRepository {
    static func loadDishes() -> [DishConfig] {
        guard let url = Bundle.main.url(forResource: "dishes", withExtension: "json") else {
            return [defaultFallbackDish()]
        }
        do {
            let data = try Data(contentsOf: url)
            let decoded = try JSONDecoder().decode([DishConfig].self, from: data)
            return decoded.isEmpty ? [defaultFallbackDish()] : decoded
        } catch {
            return [defaultFallbackDish()]
        }
    }

    private static func defaultFallbackDish() -> DishConfig {
        DishConfig(
            id: "yakisoba-noodles",
            name: "Yakisoba Fried Noodles",
            subtitle: "Wok-seared wheat noodles, crisp cabbage & tare glaze",
            description: "Classic Japanese street-style stir-fried yakisoba noodles.",
            priceLabel: "$14.50",
            caloriesLabel: "620 kcal",
            modelAssetPath: "models/dish.glb",
            defaultDiameterCm: 26,
            defaultRotationYDeg: 0,
            ceramicMaterialKeyword: "Ceramic",
            supportsPlateColor: true,
            portions: [
                DishPortion(id: "small", label: "Small", diameterCm: 20),
                DishPortion(id: "regular", label: "Regular", diameterCm: 26),
                DishPortion(id: "large", label: "Large", diameterCm: 32)
            ]
        )
    }
}
