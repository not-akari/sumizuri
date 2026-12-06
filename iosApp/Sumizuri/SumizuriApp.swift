import SwiftUI
import Shared
import WidgetKit

// The app opens the screen written in Kotlin and hands it the links and the files the system opens the app with.
@main
struct SumizuriApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        IosApp.shared.widgetsChanged = { WidgetCenter.shared.reloadAllTimelines() }
    }

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                .onOpenURL { url in
                    if url.isFileURL {
                        openFile(url)
                    } else {
                        IosApp.shared.open(link: url.absoluteString)
                    }
                }
        }
    }

    // A file opened with the app, such as a .sumizuri file from Files or a chat, is copied where the app may read it later, then goes to the import page.
    private func openFile(_ url: URL) {
        let allowed = url.startAccessingSecurityScopedResource()
        defer { if allowed { url.stopAccessingSecurityScopedResource() } }
        let target = FileManager.default.temporaryDirectory.appendingPathComponent(url.lastPathComponent)
        try? FileManager.default.removeItem(at: target)
        guard (try? FileManager.default.copyItem(at: url, to: target)) != nil else { return }
        IosApp.shared.openFile(path: target.path)
    }
}

// Tells iOS which sides the screen may take, as the app keeps them, so a video can hold the screen on its side.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        UIInterfaceOrientationMask(rawValue: UInt(IosApp.shared.screenSides))
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
