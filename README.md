<img src="screenshots/icon-512.png" width="96" alt="">

# Lens

Photos and video with a plain viewfinder, built on [Open Camera](https://opencamera.org.uk). For the [Mudita Kompakt](https://mudita.com/products/kompakt/) and other E Ink devices with Android 12 or later.

| | | | |
|---|---|---|---|
| ![Taking a photo](screenshots/1-photo.png) | ![Video](screenshots/2-video.png) | ![Settings](screenshots/3-settings.png) | ![Shutter and viewfinder settings](screenshots/4-more-settings.png) |

## Features

- **Photos and video:** one line above the shutter switches between them.
- **Modes:** Photo, Shadows, HDR, Night, Video and Code, each with a sentence saying what it does.
- **Flash and focus:** automatic, off or a steady light; tap to focus, pinch to zoom.
- **Read codes:** point at a QR code or barcode, or share a picture of one to Lens.
- **Last picture:** one press opens it in Pictures or your gallery.
- **For other apps:** they can ask Lens to scan a code or take a photo or video.
- **Settings:** picture and video size, self-timer, grid, dark mode, SD card and more.

Everything it does, in detail: [the guide](docs/GUIDE.md).

## Good to know

- No front camera, RAW, panorama, bracketing or manual controls.
- On a Kompakt, the switch on the left side can turn the camera off.

## Install

Download [shashinki.apk](https://github.com/wanderwildwood/shashinki/releases/latest/download/shashinki.apk) and open it on the phone. For updates, use [InkWell](https://github.com/kongeskog/inkwell) or [Obtainium](https://github.com/ImranR98/Obtainium).

## Privacy

No internet permission, so nothing leaves the phone unless you send it. No account, no ads and no tracking. Location is written into photos only if you turn that on. The full list is in the [privacy policy](PRIVACY.md).

## Building

```
./gradlew assembleRelease
```

Without a signing key of your own in `signing/`, the APK comes out unsigned.

## Credits and license

[Open Camera](https://opencamera.org.uk) by Mark Harman (GPL-3.0-or-later, [source](https://sourceforge.net/p/opencamera/code/)) is the camera itself, with its AndroidX (Apache 2.0), Google Material Design icons (Apache 2.0) and sounds (CC0). New icons are [Material Symbols](https://fonts.google.com/icons) (Apache 2.0). Codes are read by [ZXing](https://github.com/zxing/zxing) (Apache 2.0), in a way that follows [QR & Barcode Scanner](https://github.com/wewewe718/QrAndBarcodeScanner) by wewewe718 (The Unlicense). Interface with Mudita's [MMD](https://github.com/mudita/MMD).

[GPL-3.0-or-later](LICENSE). Questions and ideas: [Discord](https://discord.gg/UMW8yJg7dQ).
