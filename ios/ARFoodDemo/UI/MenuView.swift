import SwiftUI

struct MenuView: View {
    let dishes: [DishConfig]
    let onViewInAR: (DishConfig) -> Void
    let onViewIn3D: (DishConfig) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("TABLETOP AR MENU")
                        .font(.system(size: 11, weight: .bold))
                        .tracking(1.6)
                        .foregroundColor(AppTheme.accentOrange)
                    Text("Chef's Specials")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundColor(.white)
                    Text("Preview dishes at true 1:1 scale right on your table before ordering.")
                        .font(.system(size: 13))
                        .foregroundColor(AppTheme.mutedText)
                }
                .padding(.horizontal, 4)
                .padding(.top, 8)

                LazyVStack(spacing: 14) {
                    ForEach(dishes) { dish in
                        DishMenuCard(
                            dish: dish,
                            onViewInAR: { onViewInAR(dish) },
                            onViewIn3D: { onViewIn3D(dish) }
                        )
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
        .background(AppTheme.surfaceDark.ignoresSafeArea())
    }
}

private struct DishMenuCard: View {
    let dish: DishConfig
    let onViewInAR: () -> Void
    let onViewIn3D: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(dish.name)
                        .font(.system(size: 19, weight: .bold))
                        .foregroundColor(.white)
                    if !dish.subtitle.isEmpty {
                        Text(dish.subtitle)
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(AppTheme.accentOrange)
                    }
                }

                Spacer(minLength: 8)

                if !dish.priceLabel.isEmpty {
                    Text(dish.priceLabel)
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(AppTheme.chipBg)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(Color.white.opacity(0.10), lineWidth: 1)
                        )
                }
            }

            if !dish.description.isEmpty {
                Text(dish.description)
                    .font(.system(size: 13))
                    .foregroundColor(AppTheme.mutedText)
                    .lineSpacing(3)
            }

            let metaParts: [String] = {
                var parts = ["Default Ø \(dish.defaultDiameterCm) cm"]
                if dish.portions.count > 1 {
                    parts.append("\(dish.portions.count) portions")
                }
                if !dish.caloriesLabel.isEmpty {
                    parts.append(dish.caloriesLabel)
                }
                return parts
            }()

            Text(metaParts.joined(separator: " • "))
                .font(.system(size: 12))
                .foregroundColor(AppTheme.mutedText.opacity(0.85))

            HStack(spacing: 10) {
                Button(action: onViewInAR) {
                    Text("View in AR")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(AppTheme.accentOrange)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain)
                .frame(maxWidth: .infinity)

                Button(action: onViewIn3D) {
                    Text("3D View")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(Color.white.opacity(0.22), lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
                .frame(maxWidth: 132)
            }
            .padding(.top, 4)
        }
        .padding(18)
        .background(AppTheme.menuCardBg)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(Color.white.opacity(0.10), lineWidth: 1)
        )
    }
}
