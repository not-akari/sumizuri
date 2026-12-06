import SwiftUI
import WidgetKit

// What the app leaves for the widgets, with the names the Kotlin side writes them under.
struct Snapshot: Decodable {
    struct Colors: Decodable { let page, card, text, muted, accent, onAccent, faint: Int }
    struct Corners: Decodable { let topLeft, topRight, bottomRight, bottomLeft: CGFloat; let pill: Bool }
    struct Item: Decodable, Identifiable { let id: Int; let name, line, link: String; let cover: String? }
    struct Words: Decodable { let reading, empty, locked, year, streak, today: String }

    let light, dark: Colors
    let cover: Corners
    let font, headingFont: String
    let locked: Bool
    let words: Words
    let reading: [Item]
    let days: [String: Int]

    static var folder: URL? {
        guard let own = Bundle.main.object(forInfoDictionaryKey: "SumizuriAppGroup") as? String else { return nil }
        // AltStore and SideStore rename the group for the account that signs, and write the new name here.
        let renamed = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String]
        let group = renamed?.first { $0.hasPrefix(own) } ?? own
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?.appendingPathComponent("widgets")
    }

    // Until the app has written once, the first theme with nothing read.
    static let empty = Snapshot(
        light: Colors(page: 0xFFEEEFF2, card: 0xFFE2E3E7, text: 0xFF18191A, muted: 0xFF65666A, accent: 0xFF343A4A, onAccent: 0xFFF3F4F5, faint: 0x12000000),
        dark: Colors(page: 0xFF0F1114, card: 0xFF22242A, text: 0xFFE7E7E8, muted: 0xFF9C9D9F, accent: 0xFFE8E0B0, onAccent: 0xFF1C1B15, faint: 0x12FFFFFF),
        cover: Corners(topLeft: 10, topRight: 10, bottomRight: 10, bottomLeft: 10, pill: false),
        font: "",
        headingFont: "",
        locked: false,
        words: Words(reading: "", empty: "", locked: "", year: "", streak: "", today: ""),
        reading: [],
        days: [:]
    )

    // Nil until the app has written once.
    static func load() -> Snapshot? {
        guard let file = folder?.appendingPathComponent("widgets.json"),
              let data = try? Data(contentsOf: file)
        else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: data)
    }

    static func picture(_ name: String) -> UIImage? {
        folder.flatMap { UIImage(contentsOfFile: $0.appendingPathComponent(name).path) }
    }
}

struct Entry: TimelineEntry {
    let date: Date
    let snapshot: Snapshot
    // Why there is nothing to show, when the app has left nothing.
    let notice: String?

    init(date: Date, loaded: Snapshot?) {
        self.date = date
        snapshot = loaded ?? .empty
        // A sideloading tool that drops the shared folder leaves the widgets with no way to hear from the app.
        notice = loaded != nil ? nil : String(localized: Snapshot.folder == nil ? "widget.unavailable" : "widget.open")
    }
}

// The app asks for a reload when it has written, and midnight moves today along on its own.
struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry { Entry(date: .now, loaded: .empty) }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(Entry(date: .now, loaded: .load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let snapshot = Snapshot.load()
        // Added as a calendar day, since a day when the clocks change is not 24 hours long.
        let start = Calendar.current.startOfDay(for: .now)
        let midnight = (Calendar.current.date(byAdding: .day, value: 1, to: start) ?? start.addingTimeInterval(86_400)).addingTimeInterval(60)
        completion(Timeline(entries: [Entry(date: .now, loaded: snapshot), Entry(date: midnight, loaded: snapshot)], policy: .atEnd))
    }
}
