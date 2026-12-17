import SwiftUI
import UserNotifications
import UIKit

struct AlertsHomeView: View {
    @State private var authorization = "Checking notification permission…"
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 18) {
                Image(systemName: "bell.badge.fill").font(.system(size: 34)).foregroundStyle(ParkMateTheme.accent)
                Text("Stay informed").font(.system(size: 30, weight: .bold, design: .rounded)).foregroundStyle(ParkMateTheme.ink)
                Text("ParkMate can notify you about new visitor chats, parking reports and important account updates.")
                    .foregroundStyle(ParkMateTheme.muted)
                HStack {
                    Text("Notification permission")
                    Spacer()
                    Text(authorization).font(.caption.weight(.semibold)).foregroundStyle(ParkMateTheme.accent)
                }.padding(16).background(.white, in: RoundedRectangle(cornerRadius: 16))
                Button {
                    Task { await enableNotifications() }
                } label: {
                    HStack { Spacer(); if busy { ProgressView().tint(.white) }; Text("Enable notifications").fontWeight(.semibold); Spacer() }
                        .padding(16).foregroundStyle(.white).background(ParkMateTheme.accent, in: RoundedRectangle(cornerRadius: 16))
                }.disabled(busy)
                if let error { Text(error).font(.footnote).foregroundStyle(.red) }
                Text("iOS shows notification banners and sounds according to your device settings. Urgent/critical alert behavior is subject to Apple's permissions and entitlements.")
                    .font(.caption).foregroundStyle(ParkMateTheme.muted)
                Spacer()
            }.padding(22).frame(maxWidth: .infinity, alignment: .leading).background(ParkMateTheme.canvas)
                .navigationTitle("Alerts").navigationBarTitleDisplayMode(.inline)
                .task { await refreshAuthorization() }
        }
    }

    private func refreshAuthorization() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        switch settings.authorizationStatus {
        case .authorized, .provisional, .ephemeral: authorization = "Allowed"
        case .denied: authorization = "Blocked in Settings"
        case .notDetermined: authorization = "Not enabled"
        @unknown default: authorization = "Unknown"
        }
    }

    private func enableNotifications() async {
        busy = true
        defer { busy = false }
        do {
            let granted = try await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
            if granted {
                await MainActor.run { UIApplication.shared.registerForRemoteNotifications() }
                authorization = "Allowed"
                error = nil
            } else {
                authorization = "Not allowed"
                error = "Enable ParkMate notifications in iPhone Settings to receive alerts."
            }
        } catch {
            self.error = error.localizedDescription
        }
    }
}
