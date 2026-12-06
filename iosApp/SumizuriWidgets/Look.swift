import SwiftUI
import WidgetKit

extension Color {
    init(argb: Int) {
        self.init(
            .sRGB,
            red: Double((argb >> 16) & 0xFF) / 255,
            green: Double((argb >> 8) & 0xFF) / 255,
            blue: Double(argb & 0xFF) / 255,
            opacity: Double((argb >> 24) & 0xFF) / 255
        )
    }
}

// The look of the theme in the light or dark mode of the system.
struct Look {
    let snapshot: Snapshot
    let scheme: ColorScheme

    private var colors: Snapshot.Colors { scheme == .dark ? snapshot.dark : snapshot.light }
    var page: Color { Color(argb: colors.page) }
    var card: Color { Color(argb: colors.card) }
    var text: Color { Color(argb: colors.text) }
    var muted: Color { Color(argb: colors.muted) }
    var accent: Color { Color(argb: colors.accent) }
    var faint: Color { Color(argb: colors.faint) }

    // The fonts the theme chose for its headings and its text, Inter when it chose none.
    func heading(_ size: CGFloat, _ weight: Font.Weight) -> Font { face(snapshot.headingFont, size, weight) }

    func font(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font { face(snapshot.font, size, weight) }

    private func face(_ family: String, _ size: CGFloat, _ weight: Font.Weight) -> Font {
        let heavy = weight == .bold || weight == .semibold
        switch family {
        case "":
            let face = weight == .bold ? "Bold" : weight == .semibold ? "SemiBold" : weight == .medium ? "Medium" : "Regular"
            return .custom("Inter-\(face)", fixedSize: size)
        case "serif": return .system(size: size, weight: weight, design: .serif)
        case "mono": return .system(size: size, weight: weight, design: .monospaced)
        case "dyslexic": return .custom(heavy ? "OpenDyslexic-Bold" : "OpenDyslexic-Regular", fixedSize: size)
        default: return .system(size: size, weight: weight)
        }
    }
}

// The page of the theme behind a widget, with its background standing still.
struct Page: View {
    let look: Look
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let size = family == .systemSmall ? "small" : family == .systemMedium ? "medium" : "large"
        ZStack {
            look.page
            if let picture = Snapshot.picture("backdrop-\(look.scheme == .dark ? "dark" : "light")-\(size).png") {
                Image(uiImage: picture).resizable().scaledToFill()
            }
        }
    }
}

// The corners the theme gives a cover, which may differ from one corner to the next.
struct ThemeShape: Shape {
    let corners: Snapshot.Corners

    func path(in rect: CGRect) -> Path {
        let most = min(rect.width, rect.height) / 2
        func radius(_ value: CGFloat) -> CGFloat { corners.pill ? most : min(value, most) }
        return UnevenRoundedRectangle(
            topLeadingRadius: radius(corners.topLeft),
            bottomLeadingRadius: radius(corners.bottomLeft),
            bottomTrailingRadius: radius(corners.bottomRight),
            topTrailingRadius: radius(corners.topRight)
        ).path(in: rect)
    }
}

// A quiet line in the middle, such as when nothing was read yet or the app is locked.
struct Note: View {
    let text: String
    let look: Look

    var body: some View {
        Text(text)
            .font(look.font(13))
            .foregroundStyle(look.muted)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
