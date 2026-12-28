import SwiftUI
import FirebaseCore
import FirebaseAuth

@main
struct ParkMateApp: App {
    @StateObject private var session = AuthSession()

    init() {
        if Bundle.main.url(forResource: "GoogleService-Info", withExtension: "plist") != nil {
            FirebaseApp.configure()
        }
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(session)
                .preferredColorScheme(session.isDarkMode ? .dark : .light)
        }
    }
}

@MainActor
final class AuthSession: ObservableObject {
    @Published var user: User?
    @Published var errorMessage: String?
    @Published var isLoading = false
    @Published var isDarkMode = true
    @Published var configurationMissing = FirebaseApp.app() == nil

    private var authListener: AuthStateDidChangeListenerHandle?

    init() {
        guard FirebaseApp.app() != nil else { return }
        user = Auth.auth().currentUser
        authListener = Auth.auth().addStateDidChangeListener { [weak self] _, user in
            self?.user = user
        }
    }

    func signIn(email: String, password: String) async {
        await authenticate { try await Auth.auth().signIn(withEmail: email, password: password) }
    }

    func createAccount(email: String, password: String) async {
        await authenticate { try await Auth.auth().createUser(withEmail: email, password: password) }
    }

    private func authenticate(_ operation: () async throws -> AuthDataResult) async {
        guard !configurationMissing else {
            errorMessage = "Firebase iOS setup is required. Add GoogleService-Info.plist to the iOS app target."
            return
        }
        isLoading = true
        errorMessage = nil
        defer { isLoading = false }
        do {
            let result = try await operation()
            user = result.user
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func signOut() {
        do {
            try Auth.auth().signOut()
            user = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    deinit {
        if let authListener { Auth.auth().removeStateDidChangeListener(authListener) }
    }
}

struct RootView: View {
    @EnvironmentObject private var session: AuthSession

    var body: some View {
        Group {
            if session.user != nil {
                HomeView()
            } else {
                SignInView()
            }
        }
        .tint(Color(red: 0.91, green: 0.13, blue: 0.16))
    }
}

struct SignInView: View {
    @EnvironmentObject private var session: AuthSession
    @State private var email = ""
    @State private var password = ""
    @State private var isCreatingAccount = false

    var body: some View {
        ZStack {
            Color(uiColor: .systemBackground).ignoresSafeArea()
            VStack(alignment: .leading, spacing: 22) {
                Spacer()
                Text("PARKMATE").font(.system(size: 14, weight: .bold, design: .rounded)).tracking(4)
                    .foregroundStyle(.red)
                Text("Your parking.\nUnder control.")
                    .font(.system(size: 38, weight: .semibold, design: .rounded))
                Text("A smarter companion for every drive.")
                    .foregroundStyle(.secondary)
                VStack(spacing: 14) {
                    TextField("Email address", text: $email)
                        .textContentType(.emailAddress).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                        .padding().background(.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14))
                    SecureField("Password", text: $password)
                        .textContentType(isCreatingAccount ? .newPassword : .password)
                        .padding().background(.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 14))
                    Button {
                        Task {
                            if isCreatingAccount { await session.createAccount(email: email, password: password) }
                            else { await session.signIn(email: email, password: password) }
                        }
                    } label: {
                        HStack {
                            if session.isLoading { ProgressView().tint(.white) }
                            Text(isCreatingAccount ? "Create account" : "Sign in").fontWeight(.semibold)
                        }
                        .frame(maxWidth: .infinity).padding()
                        .background(Color(red: 0.91, green: 0.13, blue: 0.16), in: Capsule())
                        .foregroundStyle(.white)
                    }
                    .disabled(session.isLoading || email.isEmpty || password.isEmpty)
                    Button(isCreatingAccount ? "Already have an account? Sign in" : "New to ParkMate? Create account") {
                        isCreatingAccount.toggle()
                    }.font(.footnote)
                }
                if session.configurationMissing {
                    Text("Setup pending: the ParkMate iOS app must be registered in Firebase and its GoogleService-Info.plist added before sign-in can work.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                if let error = session.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(.red)
                }
                Spacer()
                Text("PARKMATE QR • BETA").font(.caption2).tracking(2).foregroundStyle(.tertiary)
            }
            .padding(28)
        }
    }
}

struct HomeView: View {
    @EnvironmentObject private var session: AuthSession

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 18) {
                Text("Good to see you").font(.title2.weight(.semibold))
                Text(session.user?.email ?? "ParkMate driver").foregroundStyle(.secondary)
                Text("Your garage and parking companion are coming online.")
                    .font(.title3).padding(20)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 20))
                Toggle("Tesla Night theme", isOn: $session.isDarkMode)
                Spacer()
                Button("Sign out", role: .destructive) { session.signOut() }
            }
            .padding()
            .navigationTitle("ParkMate")
        }
    }
}
