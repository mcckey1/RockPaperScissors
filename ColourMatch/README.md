# Colour Match (Android)

Photograph an item of clothing, such as your suit, to capture its colour. Then photograph ties
while shopping to see whether they go with it.

## What it does

1. **Your suit**: take or choose a photo. The app finds the garment's main colour
   automatically. Tap the photo to pick an exact spot, or long-press and drag to fine-tune.
   The suit colour is saved, so it is still there when you open the app in the shop.
2. **Tie colours to look for**: suggestions based on colour theory
   (complementary, split-complementary, analogous, tonal) and classic menswear choices.
3. **Tie to check**: photograph a tie and get a 0–100 match score with a verdict
   (Great / Good / Bold / Not recommended), a preview drawing and the reasons behind the score.
4. **Correct for lighting**: shop lights are often yellow. Tap *Correct for lighting*, then tap
   something white in the same photo (a shirt or price tag) to remove the colour cast.
5. You can also type a hex colour code, for example from an online shop listing.

Colours are compared in CIE Lab using the CIEDE2000 difference formula. Picked colours use the
median of a small patch, which ignores stray threads and highlights.

## Install on your phone

Every push that changes `ColourMatch/` runs the **Colour Match Android app** GitHub Actions
workflow. To install:

1. Open the repository on GitHub → **Actions** → the latest *Colour Match Android app* run.
2. Download the **ColourMatch-apk** artifact (a zip) and unzip it to get `app-debug.apk`.
3. Copy it to your phone and open it. Allow "install unknown apps" when Android asks.

Requires Android 9 or newer.

## Build locally

Open the `ColourMatch` folder in Android Studio, or run:

```
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # colour-logic unit tests
```
