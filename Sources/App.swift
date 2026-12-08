import AppKit
import SwiftUI

@main
struct GrabbyApp: App {

    @StateObject private var prefs = Prefs.shared
    @StateObject private var downloads = DownloadManager()
    @StateObject private var clipboard = ClipboardWatcher()
    @StateObject private var model = AppModel()
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    init() {
        GFont.register()
    }

    var body: some Scene {
        Window("Grabby", id: "main") {
            RootView()
                .environmentObject(prefs)
                .environmentObject(downloads)
                .environmentObject(clipboard)
                .environmentObject(model)
                .frame(minWidth: 840, minHeight: 640)
                .onAppear { clipboard.start() }
        }
        .windowStyle(.hiddenTitleBar)
        .defaultSize(width: 1040, height: 780)
        .windowResizability(.contentMinSize)
        .commands {
            CommandGroup(replacing: .newItem) {}
            CommandGroup(replacing: .appSettings) {
                Button("Settings…") { model.tab = .settings }
                    .keyboardShortcut(",", modifiers: .command)
            }
            CommandGroup(after: .pasteboard) {
                Divider()
                Button("Grab Link from Clipboard") {
                    model.tab = .home
                    model.pasteAndFetch()
                }
                .keyboardShortcut("v", modifiers: [.command, .shift])
            }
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
