import SwiftUI
import WidgetKit

// The titles read last, each a cover that opens the reader where the person left off.
struct ContinueWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "continue", provider: Provider()) { ContinueView(entry: $0) }
            .configurationDisplayName("widget.continue")
            .description("widget.continue.hint")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
            .contentMarginsDisabled()
    }
}

private struct ContinueView: View {
    let entry: Entry
    @Environment(\.colorScheme) private var scheme
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let look = Look(snapshot: entry.snapshot, scheme: scheme)
        page(look)
            .containerBackground(for: .widget) { Page(look: look) }
            // A small widget has one place to tap, which is its one title. A tap elsewhere just opens the app.
            .widgetURL(family == .systemSmall ? entry.snapshot.reading.first.flatMap { URL(string: $0.link) } : nil)
    }

    // A small widget with a cover gives all of itself to it.
    @ViewBuilder
    private func page(_ look: Look) -> some View {
        let first = entry.notice == nil && !entry.snapshot.locked ? entry.snapshot.reading.first : nil
        if family == .systemSmall, let item = first, let cover = item.cover.flatMap(Snapshot.picture) {
            Poster(item: item, cover: cover, look: look)
        } else {
            content(look).padding(12)
        }
    }

    @ViewBuilder
    private func content(_ look: Look) -> some View {
        let snapshot = entry.snapshot
        if let notice = entry.notice {
            Note(text: notice, look: look)
        } else if snapshot.locked {
            Note(text: snapshot.words.locked, look: look)
        } else if snapshot.reading.isEmpty {
            Note(text: snapshot.words.empty, look: look)
        } else if family == .systemSmall {
            Cell(item: snapshot.reading[0], look: look)
        } else {
            VStack(alignment: .leading, spacing: 8) {
                if family == .systemLarge {
                    Text(snapshot.words.reading).font(look.heading(15, .semibold)).foregroundStyle(look.text)
                }
                row(Array(snapshot.reading.prefix(family == .systemLarge ? 3 : 4)), of: family == .systemLarge ? 3 : 4, look)
                if family == .systemLarge {
                    let rest = Array(snapshot.reading.dropFirst(3).prefix(3))
                    if !rest.isEmpty { row(rest, of: 3, look) }
                }
            }
        }
    }

    // Fewer titles than places leave the rest empty, so a cover keeps its size.
    private func row(_ items: [Snapshot.Item], of places: Int, _ look: Look) -> some View {
        HStack(alignment: .top, spacing: 8) {
            ForEach(0..<places, id: \.self) { index in
                if index < items.count, let url = URL(string: items[index].link) {
                    Link(destination: url) { Cell(item: items[index], look: look) }
                } else {
                    Color.clear
                }
            }
        }
    }
}

private struct Cell: View {
    let item: Snapshot.Item
    let look: Look

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            // The cover takes the height that is left and keeps its 2 by 3 shape.
            Color.clear
                .aspectRatio(2 / 3, contentMode: .fit)
                .overlay {
                    if let name = item.cover, let picture = Snapshot.picture(name) {
                        Image(uiImage: picture).resizable().widgetAccentedRenderingModeIfAvailable().scaledToFill()
                    } else {
                        look.card
                    }
                }
                .clipShape(ThemeShape(corners: look.snapshot.cover))
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            Text(item.name).font(look.font(11, .medium)).foregroundStyle(look.text).lineLimit(1)
            Text(item.line).font(look.font(10)).foregroundStyle(look.muted).lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// The cover from edge to edge at the full width, with the name over its lower part.
private struct Poster: View {
    let item: Snapshot.Item
    let cover: UIImage
    let look: Look

    var body: some View {
        ZStack(alignment: .bottomLeading) {
            Color.clear.overlay {
                Image(uiImage: shaded).resizable().widgetAccentedRenderingModeIfAvailable().scaledToFill()
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(item.name).font(look.font(12, .semibold)).foregroundStyle(.white).lineLimit(1)
                Text(item.line).font(look.font(10)).foregroundStyle(.white.opacity(0.8)).lineLimit(1)
            }
            .padding(12)
        }
    }

    // The shade is part of the picture, since a clear or tinted home screen would paint a drawn one white.
    private var shaded: UIImage {
        let side = cover.size.width
        let format = UIGraphicsImageRendererFormat()
        format.scale = cover.scale
        format.opaque = true
        return UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format).image { context in
            cover.draw(at: .zero)
            let colors = [UIColor.clear.cgColor, UIColor.black.withAlphaComponent(0.85).cgColor] as CFArray
            guard let gradient = CGGradient(colorsSpace: nil, colors: colors, locations: nil) else { return }
            context.cgContext.drawLinearGradient(gradient, start: CGPoint(x: 0, y: side * 0.5), end: CGPoint(x: 0, y: side), options: [])
        }
    }
}

private extension Image {
    // A tinted home screen keeps the colors of a cover.
    @ViewBuilder
    func widgetAccentedRenderingModeIfAvailable() -> some View {
        if #available(iOS 18.0, *) {
            self.widgetAccentedRenderingMode(.fullColor)
        } else {
            self
        }
    }
}
