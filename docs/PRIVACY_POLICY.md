# Privacy Policy — WeAnimate

_Last updated: December 27, 2026_

> **Before publishing:** Replace `[DEVELOPER_NAME]` and `[CONTACT_EMAIL]` with your real details and host this page at a public HTTPS URL (e.g., GitHub Pages or your website), then enter that URL in Google Play Console → App content → Privacy policy.

**WeAnimate** ("the App") is operated by **[DEVELOPER_NAME]**. This Privacy Policy explains how the App handles your information.

## 1. Data We Process
- **Local Projects & Media:** Animations, drawings, imported images, reference media, audio tracks, and sound effects are stored locally on your device inside the App's private storage.
- **Audio / Microphone (`RECORD_AUDIO`):** Used only when you actively record a voiceover track inside the editor. Recordings remain on your device unless you explicitly export or back them up.
- **Selected Photos & Videos:** Media selection uses the Android system Photo Picker (`PickVisualMedia`). The App only accesses the specific items you choose and does not request broad photo or storage access.
- **Optional Google Sign-In & Cloud Backup:** If you choose to sign in with Google, Firebase Authentication processes your Google account identifier, display name, and email address to authenticate your private cloud space in Google Cloud Firestore. Projects, assets (including animated frames), and brush preferences you explicitly back up are stored under your private user account and are not accessible to other users.
- **AI Studio Features:** When you voluntarily use AI-powered asset or creative features, prompts you enter are sent securely over HTTPS via Firebase AI Logic to generate content for your project.
- **On-Device Image Processing:** Optional background removal uses on-device ML Kit Subject Segmentation to isolate foreground subjects.

## 2. How We Use Information
We use your information strictly to:
- Create, edit, render, and export your animations and backups.
- Authenticate your account and sync your cloud backups when signed in.
- Respond to prompts you submit to optional AI studio tools.

We **do not** sell your personal data and **do not** serve third-party ads or ad tracking SDKs.

## 3. Data Sharing
We share data only with service providers necessary to operate requested features:
- **Google Firebase (Authentication, Firestore, App Check, AI Logic)** for optional sign-in, private cloud sync, abuse prevention, and AI requests.
- **Apps you choose** when you manually share exported videos, GIFs, sprite sheets, `.weasset.json` packages, or `.weanim` backups via the Android share sheet.

## 4. Data Retention & Deletion
- Local data can be deleted anytime inside the App or by clearing App storage / uninstalling.
- Cloud backups can be deleted from inside the App's Cloud Backup sheet. To request deletion of your account and all associated cloud records, email **[CONTACT_EMAIL]** with the subject line "WeAnimate Data Deletion Request."

## 5. Children's Privacy
WeAnimate is a creative animation tool. Do not submit personal information for children under 13 (or the applicable age in your region) through optional cloud sign-in or AI prompts without verifiable parental consent.

## 6. Contact
Questions or privacy requests: **[CONTACT_EMAIL]**
