import SwiftUI
import CoreLocation
import FirebaseFirestore

private struct ParkingVehicleChoice: Identifiable {
    let id: String
    let registration: String
}

@MainActor
final class ParkMateLocationManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var location: CLLocation?
    @Published var message: String?
    private let manager = CLLocationManager()

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    func capture() {
        switch manager.authorizationStatus {
        case .notDetermined:
            manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse:
            manager.requestLocation()
        case .denied, .restricted:
            message = "Allow location access in iPhone Settings to save your parking spot."
        @unknown default:
            message = "Location permission is not available."
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if manager.authorizationStatus == .authorizedAlways || manager.authorizationStatus == .authorizedWhenInUse {
            manager.requestLocation()
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        location = locations.last
        message = "Current location ready to save."
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        message = error.localizedDescription
    }
}

struct ParkingHistoryView: View {
    let uid: String
    @StateObject private var locator = ParkMateLocationManager()
    @State private var vehicles: [ParkingVehicleChoice] = []
    @State private var selectedVehicle = ""
    @State private var records: [QueryDocumentSnapshot] = []
    @State private var busy = false
    @State private var message: String?
    private let db = Firestore.firestore()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    VStack(alignment: .leading, spacing: 5) {
                        Text("SMART PARKING").font(.caption.bold()).tracking(1.5).foregroundStyle(ParkMateTheme.accent)
                        Text("Parking history").font(.system(size: 30, weight: .bold, design: .rounded)).foregroundStyle(ParkMateTheme.ink)
                        Text("Save your current spot and find it later. Your location history stays private to your account.")
                            .font(.subheadline).foregroundStyle(ParkMateTheme.muted)
                    }
                    if vehicles.isEmpty {
                        ContentUnavailableView("Add a vehicle first", systemImage: "car.side", description: Text("Your parking locations are saved against a vehicle in My Garage."))
                    } else {
                        VStack(alignment: .leading, spacing: 12) {
                            Picker("Vehicle", selection: $selectedVehicle) {
                                ForEach(vehicles) { item in Text(item.registration).tag(item.id) }
                            }.pickerStyle(.menu)
                            Button {
                                locator.capture()
                            } label: {
                                Label(busy ? "Saving location…" : "Save current parking location", systemImage: "location.fill")
                                    .font(.headline).frame(maxWidth: .infinity).padding(16)
                                    .foregroundStyle(.white).background(ParkMateTheme.accent, in: RoundedRectangle(cornerRadius: 16))
                            }.disabled(busy || selectedVehicle.isEmpty)
                        }.padding(16).background(.white, in: RoundedRectangle(cornerRadius: 20))
                    }
                    if let message = locator.message ?? message {
                        Text(message).font(.footnote).foregroundStyle(ParkMateTheme.muted)
                    }
                    Text("SAVED LOCATIONS").font(.caption.bold()).tracking(1.3).foregroundStyle(ParkMateTheme.muted)
                    if records.isEmpty {
                        ContentUnavailableView("No parking locations yet", systemImage: "map", description: Text("Your saved locations will appear here."))
                            .frame(maxWidth: .infinity).padding(.vertical, 20).background(.white, in: RoundedRectangle(cornerRadius: 20))
                    } else {
                        ForEach(records, id: \.documentID) { record in
                            let data = record.data()
                            let lat = data["latitude"] as? Double ?? 0
                            let lon = data["longitude"] as? Double ?? 0
                            let created = data["createdAt"] as? Int64 ?? 0
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    Image(systemName: "mappin.and.ellipse").foregroundStyle(ParkMateTheme.accent)
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(Date(timeIntervalSince1970: Double(created) / 1000), style: .date).font(.headline)
                                        Text(Date(timeIntervalSince1970: Double(created) / 1000), style: .time).font(.caption).foregroundStyle(ParkMateTheme.muted)
                                    }
                                    Spacer()
                                    Button(role: .destructive) {
                                        Task { await deleteLocation(record.documentID) }
                                    } label: { Image(systemName: "trash").padding(8) }
                                }
                                Text(String(format: "%.5f, %.5f", lat, lon)).font(.caption.monospaced()).foregroundStyle(ParkMateTheme.muted)
                                Link(destination: URL(string: "http://maps.apple.com/?ll=\(lat),\(lon)")!) {
                                    Label("Open in Maps", systemImage: "map").font(.caption.bold())
                                }
                            }.padding(16).background(.white, in: RoundedRectangle(cornerRadius: 18))
                        }
                    }
                }.padding(20)
            }
            .background(ParkMateTheme.canvas)
            .navigationTitle("Parking")
            .navigationBarTitleDisplayMode(.inline)
            .onChange(of: locator.location) { _, location in
                guard let location else { return }
                Task { await saveLocation(location) }
            }
            .onChange(of: selectedVehicle) { _, _ in listenHistory() }
            .onAppear { loadVehicles() }
        }
    }

    private func loadVehicles() {
        db.collection("users").document(uid).collection("vehicles").addSnapshotListener { snapshot, error in
            if let error { message = error.localizedDescription; return }
            vehicles = snapshot?.documents.map { ParkingVehicleChoice(id: $0.documentID, registration: $0.get("registration") as? String ?? "Vehicle") } ?? []
            if selectedVehicle.isEmpty { selectedVehicle = vehicles.first?.id ?? "" }
            listenHistory()
        }
    }

    private func listenHistory() {
        guard !selectedVehicle.isEmpty else { records = []; return }
        db.collection("users").document(uid).collection("vehicles").document(selectedVehicle)
            .collection("parkingHistory").order(by: "createdAt", descending: true).limit(to: 10)
            .addSnapshotListener { snapshot, error in
                if let error { message = error.localizedDescription; return }
                records = snapshot?.documents ?? []
            }
    }

    private func saveLocation(_ location: CLLocation) async {
        guard !selectedVehicle.isEmpty else { return }
        busy = true
        defer { busy = false }
        do {
            try await db.collection("users").document(uid).collection("vehicles").document(selectedVehicle)
                .collection("parkingHistory").addDocument(data: [
                    "latitude": location.coordinate.latitude,
                    "longitude": location.coordinate.longitude,
                    "accuracy": location.horizontalAccuracy,
                    "createdAt": Int64(Date().timeIntervalSince1970 * 1000)
                ])
            message = "Parking location saved securely."
        } catch { message = error.localizedDescription }
    }

    private func deleteLocation(_ id: String) async {
        do {
            try await db.collection("users").document(uid).collection("vehicles").document(selectedVehicle)
                .collection("parkingHistory").document(id).delete()
        } catch { message = error.localizedDescription }
    }
}
