import AppKit
import SwiftUI

@main
struct MediaDownloaderApp: App {

    @StateObject private var prefs = Prefs.shared
    @StateObject private var downloads = DownloadManager()
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(prefs)
                .environmentObject(downloads)
                .frame(minWidth: 720, minHeight: 560)
        }
        .defaultSize(width: 860, height: 700)
        .windowResizability(.contentMinSize)
        .commands {
            CommandGroup(replacing: .newItem) {}
        }

        Settings {
            SettingsView().environmentObject(prefs)
        }
    }
}

/// Keeps the app behaving like a normal single-window utility.
final class AppDelegate: NSObject, NSApplicationDelegate {

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        true
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.setActivationPolicy(.regular)
        NSApp.activate(ignoringOtherApps: true)
    }
}
