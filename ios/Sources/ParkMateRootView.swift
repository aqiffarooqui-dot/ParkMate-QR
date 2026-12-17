import SwiftUI
import GoogleSignIn

struct ParkMateRootView: View {
    @State private var selectedTab = 0

    var body: some View {
        TabView(selection: $selectedTab) {
            GarageHomeView()
                .tabItem { Label("Garage", systemImage: "car.side.fill") }
                .tag(0)
            PlaceholderTab(title: "QR Studio", symbol: "qrcode")
                .tabItem { Label("QR", systemImage: "qrcode") }
                .tag(1)
            PlaceholderTab(title: "Parking", symbol: "location.fill")
                .tabItem { Label("Parking", systemImage: "location.fill") }
                .tag(2)
            PlaceholderTab(title: "Account", symbol: "person.crop.circle")
                .tabItem { Label("Account", systemImage: "person.crop.circle") }
                .tag(3)
        }
        .tint(ParkMateTheme.accent)
    }
}

private struct GarageHomeView: View {
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("PARKMATE")
                            .font(.caption.weight(.bold))
                            .tracking(2)
                            .foregroundStyle(ParkMateTheme.accent)
                        Text("Your garage")
                            .font(.system(size: 32, weight: .bold, design: .rounded))
                            .foregroundStyle(ParkMateTheme.ink)
                        Text("Your vehicles, QR codes and parking — all in one place.")
                            .font(.subheadline)
                            .foregroundStyle(ParkMateTheme.muted)
                    }

                    HStack(spacing: 12) {
                        SummaryTile(title: "Vehicles", value: "—", symbol: "car.side.fill")
                        SummaryTile(title: "Active QR", value: "—", symbol: "qrcode")
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        Text("MY VEHICLES")
                            .font(.caption.weight(.bold))
                            .tracking(1.3)
                            .foregroundStyle(ParkMateTheme.muted)
                        ContentUnavailableView(
                            "Your garage is ready",
                            systemImage: "car.side",
                            description: Text("Sign in to load your vehicles from your ParkMate account.")
                        )
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 22)
                        .background(.white, in: RoundedRectangle(cornerRadius: 24))
                    }
                }
                .padding(20)
            }
            .background(ParkMateTheme.canvas)
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}

private struct SummaryTile: View {
    let title: String
    let value: String
    let symbol: String

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Image(systemName: symbol)
                .font(.title3)
                .foregroundStyle(ParkMateTheme.accent)
            Text(value)
                .font(.system(size: 27, weight: .bold, design: .rounded))
                .foregroundStyle(ParkMateTheme.ink)
            Text(title)
                .font(.caption)
                .foregroundStyle(ParkMateTheme.muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(18)
        .background(.white, in: RoundedRectangle(cornerRadius: 22))
    }
}

private struct PlaceholderTab: View {
    let title: String
    let symbol: String

    var body: some View {
        NavigationStack {
            ContentUnavailableView(title, systemImage: symbol,
                                   description: Text("This section will connect to your ParkMate account in the next development phase."))
                .navigationTitle(title)
        }
    }
}
