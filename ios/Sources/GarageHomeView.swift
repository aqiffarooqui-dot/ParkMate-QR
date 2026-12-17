import SwiftUI
import FirebaseFirestore
import CoreImage.CIFilterBuiltins

struct ParkMateVehicle: Identifiable {
    let id: String
    var registration: String
    var type: String
    var makeModel: String
    var color: String
    var displayName: String
    var notes: String
    var qrToken: String?
    var qrDisabled: Bool
    var contactPhone: String
    var showPhone: Bool
    var showCall: Bool
    var showSms: Bool
    var showWhatsApp: Bool

    init(id: String, data: [String: Any]) {
        self.id = id
        registration = data["registration"] as? String ?? ""
        type = data["type"] as? String ?? "Car"
        makeModel = data["makeModel"] as? String ?? ""
        color = data["color"] as? String ?? ""
        displayName = data["displayName"] as? String ?? ""
        notes = data["notes"] as? String ?? ""
        qrToken = data["qrToken"] as? String
        qrDisabled = data["qrDisabled"] as? Bool ?? false
        contactPhone = data["contactPhone"] as? String ?? ""
        showPhone = data["showPhone"] as? Bool ?? false
        showCall = data["showCall"] as? Bool ?? false
        showSms = data["showSms"] as? Bool ?? false
        showWhatsApp = data["showWhatsApp"] as? Bool ?? false
    }

    var publicData: [String: Any] {
        var data: [String: Any] = [
            "vehicleId": id, "ownerUid": "", "registration": registration,
            "type": type, "makeModel": makeModel, "color": color,
            "showPhone": showPhone, "showCall": showCall,
            "showSms": showSms, "showWhatsApp": showWhatsApp,
            "updatedAt": Int64(Date().timeIntervalSince1970 * 1000)
        ]
        if (showPhone || showCall || showSms || showWhatsApp) && !contactPhone.isEmpty {
            data["contactPhone"] = contactPhone
        }
        return data
    }
}

@MainActor
final class GarageStore: ObservableObject {
    @Published var vehicles: [ParkMateVehicle] = []
    @Published var error: String?
    private var listener: ListenerRegistration?
    private let db = Firestore.firestore()

    func listen(uid: String) {
        listener?.remove()
        listener = db.collection("users").document(uid).collection("vehicles")
            .addSnapshotListener { [weak self] snapshot, error in
                Task { @MainActor in
                    if let error { self?.error = error.localizedDescription; return }
                    self?.vehicles = snapshot?.documents.map { ParkMateVehicle(id: $0.documentID, data: $0.data()) } ?? []
                    self?.vehicles.sort { $0.registration < $1.registration }
                }
            }
    }

    func stop() { listener?.remove(); listener = nil }

    func save(uid: String, vehicle: ParkMateVehicle?, registration: String, type: String, makeModel: String, color: String, phone: String, showCall: Bool, showSms: Bool, showWhatsApp: Bool) async throws {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let id = vehicle?.id ?? UUID().uuidString
        let token = vehicle?.qrToken ?? UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        let values: [String: Any] = [
            "registration": registration.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(),
            "type": type, "makeModel": makeModel, "color": color,
            "displayName": vehicle?.displayName ?? "", "notes": vehicle?.notes ?? "",
            "qrToken": token, "qrDisabled": vehicle?.qrDisabled ?? false,
            "contactPhone": phone.trimmingCharacters(in: .whitespacesAndNewlines),
            "showPhone": showCall || showSms || showWhatsApp,
            "showCall": showCall, "showSms": showSms, "showWhatsApp": showWhatsApp,
            "createdAt": now, "updatedAt": now
        ]
        let ref = db.collection("users").document(uid).collection("vehicles").document(id)
        try await ref.setData(values, merge: true)
        if vehicle?.qrDisabled != true {
            var publicData = values.filter { ["registration","type","makeModel","color","contactPhone","showPhone","showCall","showSms","showWhatsApp","updatedAt"].contains($0.key) }
            publicData["vehicleId"] = id
            publicData["ownerUid"] = uid
            try await db.collection("publicVehicles").document(token).setData(publicData)
        }
    }

    func setQrEnabled(uid: String, vehicle: ParkMateVehicle, enabled: Bool) async throws {
        guard let token = vehicle.qrToken else { return }
        let ref = db.collection("users").document(uid).collection("vehicles").document(vehicle.id)
        if enabled {
            var data = vehicle.publicData
            data["ownerUid"] = uid
            try await db.collection("publicVehicles").document(token).setData(data)
        } else {
            try await db.collection("publicVehicles").document(token).delete()
        }
        try await ref.updateData(["qrDisabled": !enabled, "updatedAt": Int64(Date().timeIntervalSince1970 * 1000)])
    }

    func regenerateQr(uid: String, vehicle: ParkMateVehicle) async throws {
        let newToken = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        if let old = vehicle.qrToken, !vehicle.qrDisabled {
            try await db.collection("publicVehicles").document(old).delete()
        }
        let ref = db.collection("users").document(uid).collection("vehicles").document(vehicle.id)
        try await ref.updateData(["qrToken": newToken, "qrDisabled": false, "updatedAt": Int64(Date().timeIntervalSince1970 * 1000)])
        var data = vehicle.publicData
        data["ownerUid"] = uid
        try await db.collection("publicVehicles").document(newToken).setData(data)
    }

    func delete(uid: String, vehicle: ParkMateVehicle) async throws {
        if let token = vehicle.qrToken, !vehicle.qrDisabled {
            try await db.collection("publicVehicles").document(token).delete()
        }
        try await db.collection("users").document(uid).collection("vehicles").document(vehicle.id).delete()
    }
}

struct GarageHomeView: View {
    let uid: String
    @StateObject private var store = GarageStore()
    @State private var showEditor = false
    @State private var editing: ParkMateVehicle?
    @State private var qrVehicle: ParkMateVehicle?
    @State private var status: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    VStack(alignment: .leading, spacing: 5) {
                        Text("PARKMATE").font(.caption.bold()).tracking(2).foregroundStyle(ParkMateTheme.accent)
                        Text("Your garage").font(.system(size: 32, weight: .bold, design: .rounded)).foregroundStyle(ParkMateTheme.ink)
                        Text("Your vehicles, QR codes and parking in one place.").font(.subheadline).foregroundStyle(ParkMateTheme.muted)
                    }
                    HStack(spacing: 12) {
                        metric("Vehicles", value: "\(store.vehicles.count)", icon: "car.side.fill")
                        metric("Active QR", value: "\(store.vehicles.filter { $0.qrToken != nil && !$0.qrDisabled }.count)", icon: "qrcode")
                    }
                    HStack {
                        Text("MY VEHICLES").font(.caption.bold()).tracking(1.3).foregroundStyle(ParkMateTheme.muted)
                        Spacer()
                        Button { editing = nil; showEditor = true } label: { Label("Add vehicle", systemImage: "plus").font(.subheadline.bold()) }
                    }
                    if store.vehicles.isEmpty {
                        ContentUnavailableView("Your garage is empty", systemImage: "car.side", description: Text("Add your first vehicle to create its permanent ParkMate QR."))
                            .frame(maxWidth: .infinity).padding(.vertical, 25).background(.white, in: RoundedRectangle(cornerRadius: 22))
                    } else {
                        ForEach(store.vehicles) { vehicle in
                            VehicleCard(vehicle: vehicle, onQr: { qrVehicle = vehicle }, onEdit: { editing = vehicle; showEditor = true }, onToggleQr: {
                                Task { do { try await store.setQrEnabled(uid: uid, vehicle: vehicle, enabled: vehicle.qrDisabled) } catch { status = error.localizedDescription } }
                            }, onRegenerate: {
                                Task { do { try await store.regenerateQr(uid: uid, vehicle: vehicle); status = "A new QR code was created. The previous link is invalid." } catch { status = error.localizedDescription } }
                            }, onDelete: {
                                Task { do { try await store.delete(uid: uid, vehicle: vehicle); status = "Vehicle deleted." } catch { status = error.localizedDescription } }
                            })
                        }
                    }
                    if let error = store.error { Text(error).font(.footnote).foregroundStyle(.red) }
                    if let status { Text(status).font(.footnote).foregroundStyle(ParkMateTheme.muted) }
                }.padding(20)
            }
            .background(ParkMateTheme.canvas)
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showEditor) {
                VehicleEditorSheet(uid: uid, vehicle: editing, store: store)
            }
            .sheet(item: $qrVehicle) { vehicle in QrPreviewSheet(vehicle: vehicle) }
        }
        .onAppear { store.listen(uid: uid) }
        .onDisappear { store.stop() }
    }

    private func metric(_ title: String, value: String, icon: String) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Image(systemName: icon).foregroundStyle(ParkMateTheme.accent)
            Text(value).font(.system(size: 26, weight: .bold, design: .rounded)).foregroundStyle(ParkMateTheme.ink)
            Text(title).font(.caption).foregroundStyle(ParkMateTheme.muted)
        }.frame(maxWidth: .infinity, alignment: .leading).padding(17).background(.white, in: RoundedRectangle(cornerRadius: 20))
    }
}

private struct VehicleCard: View {
    let vehicle: ParkMateVehicle
    let onQr: () -> Void
    let onEdit: () -> Void
    let onToggleQr: () -> Void
    let onRegenerate: () -> Void
    let onDelete: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 13) {
            HStack {
                Image(systemName: vehicle.type == "Bike" || vehicle.type == "Scooter" ? "bicycle" : "car.side.fill")
                    .font(.title2).foregroundStyle(ParkMateTheme.accent).frame(width: 48, height: 48).background(ParkMateTheme.canvas, in: RoundedRectangle(cornerRadius: 14))
                VStack(alignment: .leading, spacing: 3) {
                    Text(vehicle.registration).font(.headline).foregroundStyle(ParkMateTheme.ink)
                    Text([vehicle.makeModel, vehicle.color].filter { !$0.isEmpty }.joined(separator: " · ")).font(.caption).foregroundStyle(ParkMateTheme.muted)
                }
                Spacer()
                Menu {
                    Button("Edit vehicle", systemImage: "pencil", action: onEdit)
                    Button("View QR code", systemImage: "qrcode", action: onQr)
                    Button(vehicle.qrDisabled ? "Enable QR" : "Disable QR", systemImage: "power", action: onToggleQr)
                    Button("Regenerate QR", systemImage: "arrow.clockwise", role: .destructive, action: onRegenerate)
                    Button("Delete vehicle", systemImage: "trash", role: .destructive, action: onDelete)
                } label: { Image(systemName: "ellipsis").font(.title3).foregroundStyle(ParkMateTheme.muted).padding(8) }
            }
            HStack {
                Label(vehicle.qrDisabled ? "QR disabled" : (vehicle.qrToken == nil ? "QR not created" : "QR active"), systemImage: "qrcode")
                    .font(.caption.weight(.semibold)).foregroundStyle(vehicle.qrDisabled ? .orange : .green)
                Spacer()
                Button("View QR", action: onQr).font(.caption.bold()).disabled(vehicle.qrToken == nil || vehicle.qrDisabled)
            }
        }.padding(16).background(.white, in: RoundedRectangle(cornerRadius: 22))
    }
}

private struct VehicleEditorSheet: View {
    let uid: String
    let vehicle: ParkMateVehicle?
    @ObservedObject var store: GarageStore
    @Environment(\.dismiss) private var dismiss
    @State private var registration = ""
    @State private var type = "Car"
    @State private var makeModel = ""
    @State private var color = ""
    @State private var phone = ""
    @State private var showCall = false
    @State private var showSms = false
    @State private var showWhatsApp = false
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        NavigationStack {
            Form {
                Section("Vehicle details") {
                    TextField("Registration number", text: $registration).textInputAutocapitalization(.characters)
                    Picker("Vehicle type", selection: $type) { ForEach(["Car","Bike","Scooter","Other"], id: \.self) { Text($0) } }
                    TextField("Make and model", text: $makeModel)
                    TextField("Color", text: $color)
                }
                Section("Visitor contact (optional)") {
                    TextField("Phone number", text: $phone).keyboardType(.phonePad)
                    Toggle("Allow calls", isOn: $showCall)
                    Toggle("Allow SMS", isOn: $showSms)
                    Toggle("Allow WhatsApp", isOn: $showWhatsApp)
                    Text("Contact actions stay hidden unless you enable them.").font(.caption).foregroundStyle(.secondary)
                }
                if let error { Text(error).foregroundStyle(.red) }
            }
            .navigationTitle(vehicle == nil ? "Add vehicle" : "Edit vehicle")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(busy ? "Saving…" : "Save") {
                        Task {
                            busy = true
                            do {
                                try await store.save(uid: uid, vehicle: vehicle, registration: registration, type: type, makeModel: makeModel, color: color, phone: phone, showCall: showCall, showSms: showSms, showWhatsApp: showWhatsApp)
                                dismiss()
                            } catch { self.error = error.localizedDescription }
                            busy = false
                        }
                    }.disabled(busy || registration.trimmingCharacters(in: .whitespaces).isEmpty || makeModel.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear {
                guard let vehicle else { return }
                registration = vehicle.registration; type = vehicle.type; makeModel = vehicle.makeModel
                color = vehicle.color; phone = vehicle.contactPhone
                showCall = vehicle.showCall; showSms = vehicle.showSms; showWhatsApp = vehicle.showWhatsApp
            }
        }
    }
}

private struct QrPreviewSheet: View {
    let vehicle: ParkMateVehicle
    @Environment(\.dismiss) private var dismiss
    private let context = CIContext()
    private let filter = CIFilter.qrCodeGenerator()

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if let token = vehicle.qrToken, let image = qrImage(for: "https://parkmate-qr.web.app/v/\(token)") {
                    Image(uiImage: image).interpolation(.none).resizable().scaledToFit().frame(width: 240, height: 240).padding(18).background(.white, in: RoundedRectangle(cornerRadius: 18))
                    Text(vehicle.registration).font(.title2.bold())
                    Text("Scan to view the public ParkMate vehicle page.").font(.footnote).foregroundStyle(ParkMateTheme.muted).multilineTextAlignment(.center)
                    ShareLink(item: URL(string: "https://parkmate-qr.web.app/v/\(token)")!) { Label("Share QR link", systemImage: "square.and.arrow.up") }
                } else {
                    ContentUnavailableView("QR unavailable", systemImage: "qrcode", description: Text("Enable or regenerate this vehicle's QR from the garage menu."))
                }
                Spacer()
            }.padding(24).frame(maxWidth: .infinity).background(ParkMateTheme.canvas)
                .navigationTitle("Vehicle QR").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
    }

    private func qrImage(for value: String) -> UIImage? {
        filter.message = Data(value.utf8)
        filter.correctionLevel = "H"
        guard let output = filter.outputImage?.transformed(by: CGAffineTransform(scaleX: 10, y: 10)),
              let cgImage = context.createCGImage(output, from: output.extent) else { return nil }
        return UIImage(cgImage: cgImage)
    }
}
