import Foundation
import Combine
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import FirebaseMessaging
import GoogleSignIn
import UIKit

@MainActor
final class AuthSession: ObservableObject {
    @Published private(set) var user: User?
    @Published private(set) var configured = false
    @Published var errorMessage: String?

    private var authListener: AuthStateDidChangeListenerHandle?

    init() {
        if FirebaseApp.app() == nil, Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
        }
        configured = FirebaseApp.app() != nil
        guard configured else { return }
        user = Auth.auth().currentUser
        authListener = Auth.auth().addStateDidChangeListener { [weak self] _, user in
            Task { @MainActor in
                self?.user = user
                if let user { await self?.syncProfile(user) }
            }
        }
    }

    deinit {
        if let authListener { Auth.auth().removeStateDidChangeListener(authListener) }
    }

    func signIn(email: String, password: String) async {
        do {
            _ = try await Auth.auth().signIn(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
            errorMessage = nil
        } catch { errorMessage = error.localizedDescription }
    }

    func createAccount(email: String, password: String) async {
        do {
            _ = try await Auth.auth().createUser(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password)
            errorMessage = nil
        } catch { errorMessage = error.localizedDescription }
    }

    func resetPassword(email: String) async {
        do {
            try await Auth.auth().sendPasswordReset(withEmail: email.trimmingCharacters(in: .whitespacesAndNewlines))
            errorMessage = "Password reset email sent."
        } catch { errorMessage = error.localizedDescription }
    }

    func signInWithGoogle() async {
        guard let controller = UIApplication.shared.connectedScenes
            .compactMap({ $0 as? UIWindowScene })
            .flatMap({ $0.windows })
            .first(where: \.isKeyWindow)?.rootViewController else {
            errorMessage = "Unable to open the Google sign-in window."
            return
        }
        do {
            let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: controller)
            guard let idToken = result.user.idToken?.tokenString else {
                errorMessage = "Google did not return an identity token."
                return
            }
            let credential = GoogleAuthProvider.credential(
                withIDToken: idToken,
                accessToken: result.user.accessToken.tokenString
            )
            _ = try await Auth.auth().signIn(with: credential)
            errorMessage = nil
        } catch { errorMessage = error.localizedDescription }
    }

    func signOut() {
        do {
            try Auth.auth().signOut()
            GIDSignIn.sharedInstance.signOut()
        } catch { errorMessage = error.localizedDescription }
    }

    private func syncProfile(_ user: User) async {
        let ref = Firestore.firestore().collection("userProfiles").document(user.uid)
        do {
            let snapshot = try await ref.getDocument()
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            var values: [String: Any] = [
                "uid": user.uid,
                "email": user.email ?? "",
                "displayName": user.displayName ?? "",
                "updatedAt": now
            ]
            if !snapshot.exists { values["createdAt"] = now }
            try await ref.setData(values, merge: true)
        } catch {
            errorMessage = "Profile sync failed: \(error.localizedDescription)"
        }
    }
}
