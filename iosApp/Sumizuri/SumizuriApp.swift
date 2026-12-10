import SwiftUI
import Shared
import WidgetKit

// The app opens the screen written in Kotlin and hands it the links and the files the system opens the app with.
@main
struct SumizuriApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        IosApp.shared.widgetsChanged = { WidgetCenter.shared.reloadAllTimelines() }
        IosApp.shared.turnScreen = { SumizuriApp.turnScreen() }
    }

    // Asks iOS 16 and newer to turn the window to the sides the app keeps now. Swift checks the version here, so iOS 15 still opens the app.
    private static func turnScreen() {
        guard #available(iOS 16.0, *),
              let scene = UIApplication.shared.connectedScenes.first(where: { $0 is UIWindowScene }) as? UIWindowScene
        else { return }
        scene.windows.first?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
        let sides = UIInterfaceOrientationMask(rawValue: UInt(IosApp.shared.screenSides))
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: sides))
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

// The action on the icon of the app on the home screen that opens safe mode, named in the Info.plist.
private let safeModeAction = "com.sumizuri.app.safe"

// Tells iOS which sides the screen may take, as the app keeps them, so a video can hold the screen on its side.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        UIInterfaceOrientationMask(rawValue: UInt(IosApp.shared.screenSides))
    }

    // A start from the safe mode action tells the app before its screen and library open.
    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        if options.shortcutItem?.type == safeModeAction {
            IosApp.shared.askedSafe = true
        }
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }
}

// Takes the safe mode action while the app is still open in the background. The library is open by then, so the next start is asked for safe mode and the app closes, to be opened again from the icon.
final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func windowScene(_ windowScene: UIWindowScene, performActionFor shortcutItem: UIApplicationShortcutItem, completionHandler: @escaping (Bool) -> Void) {
        guard shortcutItem.type == safeModeAction else {
            completionHandler(false)
            return
        }
        IosApp.shared.askSafeNextStart()
        completionHandler(true)
        exit(0)
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
