import SwiftUI

enum AppTheme {
    static let accentOrange = Color(red: 1.0, green: 0x7A / 255.0, blue: 0x2F / 255.0)
    static let surfaceDark = Color(red: 0x11 / 255.0, green: 0x13 / 255.0, blue: 0x18 / 255.0)
    static let cardBg = Color(red: 0x14 / 255.0, green: 0x17 / 255.0, blue: 0x1F / 255.0, opacity: 0.88)
    static let menuCardBg = Color(red: 0x17 / 255.0, green: 0x1B / 255.0, blue: 0x24 / 255.0)
    static let chipBg = Color(red: 0x23 / 255.0, green: 0x28 / 255.0, blue: 0x34 / 255.0)
    static let mutedText = Color(red: 0xB3 / 255.0, green: 0xB9 / 255.0, blue: 0xC6 / 255.0)
    static let errorBg = Color(red: 0x6E / 255.0, green: 0x1B / 255.0, blue: 0x1B / 255.0, opacity: 0.90)
}

struct StatusBanner: View {
    let text: String
    let isLoading: Bool
    let isError: Bool

    var body: some View {
        HStack(spacing: 10) {
            if isLoading {
                ProgressView()
                    .tint(AppTheme.accentOrange)
                    .scaleEffect(0.85)
            }
            Text(text)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.white)
                .multilineTextAlignment(.center)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(isError ? AppTheme.errorBg : AppTheme.cardBg)
        .clipShape(Capsule())
        .overlay(
            Capsule().stroke(Color.white.opacity(0.14), lineWidth: 1)
        )
    }
}

struct DishControlPanel: View {
    let dish: DishConfig
    let selectedPortion: DishPortion
    let selectedPlateColor: PlateColor
    let showActionButtons: Bool
    let scaleBadgeLabel: String
    let onPortionSelected: (DishPortion) -> Unit
    let onPlateColorSelected: (PlateColor) -> Unit
    let onRotateClick: () -> Void
    let onResetClick: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(dish.name)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(2)

                    let meta = [dish.priceLabel, dish.caloriesLabel]
                        .filter { !$0.isEmpty }
                        .joined(separator: " • ")
                    if !meta.isEmpty {
                        Text(meta)
                            .font(.system(size: 12))
                            .foregroundColor(AppTheme.mutedText)
                    }
                }

                Spacer(minLength: 8)

                Text(scaleBadgeLabel)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(AppTheme.accentOrange)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 5)
                    .background(AppTheme.accentOrange.opacity(0.18))
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .stroke(AppTheme.accentOrange.opacity(0.6), lineWidth: 1)
                    )
            }

            if dish.portions.count > 1 {
                HStack(spacing: 8) {
                    ForEach(dish.portions) { portion in
                        let selected = portion == selectedPortion
                        Button {
                            onPortionSelected(portion)
                        } label: {
                            VStack(spacing: 2) {
                                Text(portion.label)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(.white)
                                Text("\(portion.diameterCm) cm")
                                    .font(.system(size: 11))
                                    .foregroundColor(selected ? Color.white.opacity(0.9) : AppTheme.mutedText)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(selected ? AppTheme.accentOrange : AppTheme.chipBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(selected ? AppTheme.accentOrange : Color.white.opacity(0.10), lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            if dish.supportsPlateColor {
                VStack(spacing: 8) {
                    HStack {
                        Text("Plate Glaze")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(AppTheme.mutedText)
                        Spacer()
                        Text(selectedPlateColor.label)
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(.white)
                    }

                    HStack {
                        ForEach(PlateColor.allCases) { plateColor in
                            let selected = plateColor == selectedPlateColor
                            Button {
                                onPlateColorSelected(plateColor)
                            } label: {
                                ZStack {
                                    Circle()
                                        .stroke(selected ? AppTheme.accentOrange : Color.white.opacity(0.18), lineWidth: selected ? 2 : 1)
                                        .frame(width: 34, height: 34)
                                    Circle()
                                        .fill(plateColor.color)
                                        .frame(width: 26, height: 26)
                                        .overlay(
                                            Circle().stroke(Color.white.opacity(0.25), lineWidth: 1)
                                        )
                                }
                            }
                            .buttonStyle(.plain)
                            if plateColor != PlateColor.allCases.last {
                                Spacer(minLength: 0)
                            }
                        }
                    }
                }
            }

            if showActionButtons {
                HStack(spacing: 8) {
                    Button(action: onRotateClick) {
                        Text("Rotate 45°")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(Color.white.opacity(0.25), lineWidth: 1)
                            )
                    }
                    .buttonStyle(.plain)

                    Button(action: onResetClick) {
                        Text("Reset")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(AppTheme.chipBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(16)
        .background(AppTheme.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(Color.white.opacity(0.12), lineWidth: 1)
        )
    }
}
