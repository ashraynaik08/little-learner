# Little Learner — Android preschool game

A cheerful, offline-first game for a 3-year-old, with big tap targets and these activities:
- Find a colour
- Count stars from 1 to 5
- Match objects to shapes across three pages
- Trace letters and numbers by finger
- Match an animal to its sound
- Find fruit and vegetables for a hungry cow, then sort produce into baskets
- Match six picture pairs by dragging a line between them
- Match counted picture groups to numbers from 1 to 10
- Find colours in two pages of six pictures, then match crayons to pictures

The home screen uses a simple two-column game menu. The child's name is collected at first launch (prefilled with Aashvi), saved on the device, and used by the teacher in prompts and feedback. An English text-to-speech teacher voice reads the prompts, praise, and retry messages, and repeats the current prompt after ten seconds without a touch. The app prefers an installed local English voice marked as female; available voice choices depend on the Android device. After three wrong answers, the teacher gives a hint. Correct fruit or vegetable choices animate to the cow and play a soft munch sound. New fruit and vegetable sorting pages use six mixed pictures and fruit/vegetable baskets. The fruit, vegetable, animal, colour, counting, and shape pictures are cropped from the supplied activity-book PDFs. Writing checks uppercase letters and numbers locally against a faint guide. The app has no ads, accounts, analytics, network permissions, or in-app purchases.

## Open and run
1. Install Android Studio (latest stable version).
2. Choose **Open** and select this `LittleLearnerAndroid` folder.
3. Allow Gradle sync to finish.
4. Connect your Android phone with USB debugging enabled, or create an emulator.
5. Press **Run**.

To create an APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Child-friendly details
- No ads, accounts, analytics, network permissions, or in-app purchases.
- Prompts and feedback are spoken, with a speaker button to hear the current prompt again.
- After three incorrect answers, the teacher offers a short spoken hint.
- The app works offline. The teacher voice uses an English voice installed on the device.

## Build environment
Android Studio with Android SDK 35 and JDK 17 recommended.

## Build an APK using only your Android phone

This project includes a GitHub Actions workflow at `.github/workflows/android-apk.yml`.
Push the contents of this project folder to the root of your GitHub repository, including the hidden `.github` folder. The workflow builds a debug APK on pushes to `main` and makes it available as an Actions artifact.

1. Sign in or create a GitHub account in your phone browser.
2. Upload or push these project files to the repository root (including the hidden `.github` folder).
3. Open the repository's **Actions** tab and select the newest **Build Little Learner APK** run.
4. When the workflow succeeds, open its run, download `LittleLearner-debug-apk`, and extract the ZIP.
5. Tap `app-debug.apk` on your phone and allow installation from your browser/files app if Android asks.

The APK is unsigned for Play Store distribution, but a debug APK can be installed directly for personal testing.
