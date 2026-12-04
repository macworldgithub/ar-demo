import SwiftUI

private enum AppRoute: Equatable {
    case menu
    case ar(DishConfig)
    case preview3D(DishConfig, reason: String?)
}

@main
struct ARFoodDemoApp: App {
    @State private var dishes: [DishConfig] = DishRepository.loadDishes()
    @State private var route: AppRoute = .menu

    var body: some Scene {
        WindowGroup {
            Group {
                switch route {
                case .menu:
                    MenuView(
                        dishes: dishes,
                        onViewInAR: { dish in route = .ar(dish) },
                        onViewIn3D: { dish in route = .preview3D(dish, reason: nil) }
                    )
                case .ar(let dish):
                    ARPermissionGateView(
                        dish: dish,
                        onBack: { route = .menu },
                        onFallbackTo3D: { reason in
                            route = .preview3D(dish, reason: reason)
                        }
                    )
                case .preview3D(let dish, let reason):
                    Fallback3DView(
                        dish: dish,
                        fallbackBanner: reason,
                        onBack: { route = .menu }
                    )
                }
            }
            .preferredColorScheme(.dark)
        }
    }
}
