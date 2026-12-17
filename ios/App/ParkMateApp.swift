import SwiftUI

@main
struct ParkMateApp: App {
    @UIApplicationDelegateAdaptor(ParkMateAppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ParkMateRootView()
                .preferredColorScheme(.light)
        }
    }
}
