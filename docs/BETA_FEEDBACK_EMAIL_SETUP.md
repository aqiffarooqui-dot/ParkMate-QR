# ParkMate Beta Feedback Email Setup

ParkMate writes every signed-in user's beta report to the private `betaFeedbackReports` Firestore collection. The Admin Center reads that collection directly.

A Cloud Function creates a deterministic document in the `mail` collection for each report, addressed to `aqiffarooqui@gmail.com`. The function deliberately queues email instead of embedding SMTP credentials in the app or repository.

## One-time Firebase setup required for actual email delivery

1. In Firebase Console for project `parkmate-qr`, open **Extensions**.
2. Install the official **Trigger Email from Firestore** extension (`firebase/firestore-send-email`).
3. Set its Firestore collection to `mail`.
4. Configure a real SMTP connection URI and a verified sender address. Gmail SMTP can use a Google App Password if the sending Google account has 2-Step Verification and App Passwords enabled. Never use your normal Google password.
5. If the extension offers recipient allow-list restrictions, allow `aqiffarooqui@gmail.com`.
6. Send a test report from ParkMate and verify that the email arrives. The matching report will also be visible in **Admin Center → Beta feedback** even if email delivery is not configured yet.

The app does not claim that an email was delivered merely because a report was saved. Until the extension and SMTP settings are configured, reports remain safely stored in the Admin Center and the email document remains queued in Firestore's `mail` collection.
