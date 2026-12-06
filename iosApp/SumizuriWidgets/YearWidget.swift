import SwiftUI
import WidgetKit

// The year of reading as the profile draws it, with the streak and today.
struct YearWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "year", provider: Provider()) { YearView(entry: $0) }
            .configurationDisplayName("widget.year")
            .description("widget.year.hint")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
            .contentMarginsDisabled()
    }
}

// The days counted as the app counts them, in days since 1970 on the clock of the phone.
private struct Reading {
    let days: [String: Int]
    let today: Int
    // Counting Monday as 1.
    let weekday: Int

    init(days: [String: Int], date: Date) {
        self.days = days
        let offset = Double(TimeZone.current.secondsFromGMT(for: date))
        today = Int(floor((date.timeIntervalSince1970 + offset) / 86_400))
        // The first day of 1970 was a Thursday.
        weekday = (today + 3) % 7 + 1
    }

    func count(_ day: Int) -> Int { days[String(day)] ?? 0 }

    // A streak still counts when today has no reading yet but yesterday had.
    var streak: Int {
        var day = count(today) > 0 ? today : today - 1
        var run = 0
        while count(day) > 0 {
            run += 1
            day -= 1
        }
        return run
    }
}

private struct YearView: View {
    let entry: Entry
    @Environment(\.colorScheme) private var scheme
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let look = Look(snapshot: entry.snapshot, scheme: scheme)
        let reading = Reading(days: entry.snapshot.days, date: entry.date)
        Group {
            if let notice = entry.notice {
                Note(text: notice, look: look)
            } else if entry.snapshot.locked {
                Note(text: entry.snapshot.words.locked, look: look)
            } else {
                content(look, reading)
            }
        }
        .padding(14)
        .containerBackground(for: .widget) { Page(look: look) }
        .widgetURL(URL(string: "sumizuri://profile"))
    }

    @ViewBuilder
    private func content(_ look: Look, _ reading: Reading) -> some View {
        let words = entry.snapshot.words
        VStack(alignment: .leading, spacing: 8) {
            if family == .systemLarge {
                Text(words.year).font(look.heading(15, .semibold)).foregroundStyle(look.text)
            }
            HStack(alignment: .top, spacing: 12) {
                Figure(value: reading.streak, label: words.streak, look: look)
                Rectangle().fill(look.faint).frame(width: 1, height: 34)
                Figure(value: reading.count(reading.today), label: words.today, look: look)
            }
            Spacer(minLength: 0)
            if family == .systemLarge {
                // A tall widget shows the year as two halves, one over the other.
                Strip(reading: reading, weeks: 26, back: 26, look: look)
                Strip(reading: reading, weeks: 26, back: 0, look: look)
            } else {
                Strip(reading: reading, weeks: family == .systemSmall ? 13 : 30, back: 0, look: look)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

private struct Figure: View {
    let value: Int
    let label: String
    let look: Look

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("\(value)").font(look.heading(24, .bold)).foregroundStyle(look.text).lineLimit(1)
            Text(label).font(look.font(10)).foregroundStyle(look.muted).lineLimit(1).minimumScaleFactor(0.8)
        }
    }
}

// A column for each week, darker for a heavier day, ending some weeks before today.
private struct Strip: View {
    let reading: Reading
    let weeks: Int
    let back: Int
    let look: Look

    var body: some View {
        let start = reading.today - ((weeks + back - 1) * 7 + reading.weekday - 1)
        let end = min(reading.today, start + weeks * 7 - 1)
        let counts = (start...end).map(reading.count)
        // Shaded against the heaviest day on show, as the app does.
        let peak = max(1, counts.max() ?? 1)
        Canvas { context, size in
            let cell = size.width / CGFloat(weeks)
            let gap = cell * 0.18
            for (index, count) in counts.enumerated() {
                let box = CGRect(x: CGFloat(index / 7) * cell + gap / 2, y: CGFloat(index % 7) * cell + gap / 2, width: cell - gap, height: cell - gap)
                let ink = count == 0 ? look.faint : look.accent.opacity(0.25 + 0.75 * sqrt(Double(count) / Double(peak)))
                context.fill(Path(roundedRect: box, cornerRadius: cell * 0.2), with: .color(ink))
            }
        }
        .aspectRatio(CGFloat(weeks) / 7, contentMode: .fit)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
