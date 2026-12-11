<!-- Modified for Veylo by Harsh Jain, 2026. Based on Hume Launcher by Petrobot (Apache-2.0). -->
# Veylo

Made by **Harsh Jain** · Based on [Hume Launcher](https://github.com/petrobot-admin/hume-launcher) by Petrobot.

A cinematic home screen for Android TV and Google TV. Choose an app with the remote, see previews where available, and keep the original launcher installed.

**[Download Veylo.apk](https://github.com/harshofficial951641/veylo/releases/download/v1.0.0-beta.2/Veylo.apk)** · [Release notes](https://github.com/harshofficial951641/veylo/releases/tag/v1.0.0-beta.2) · [Install with an AI agent](AGENTS.md) · [Remove Veylo](#remove-veylo)

Android TV 8.0+ · Beta 2 · **Physical TV testing pending**, including Airtel Xstream. Some boxes block sideloading or reserve the Home button.

## Give this to your AI agent

> Install Veylo from https://github.com/harshofficial951641/veylo on my Android TV. Read AGENTS.md first. Use the signed release, verify the checksum, install and launch. Keep my existing Home default and system apps. Ask me for any on-TV approvals.

## Just install the APK

1. Download [Veylo.apk](https://github.com/harshofficial951641/veylo/releases/download/v1.0.0-beta.2/Veylo.apk) and transfer it to the TV by USB or a file transfer app.
2. Open the APK in your TV file manager. If Android asks, allow this specific app to install unknown apps, confirm Install, then turn that permission back off.
3. Open **Veylo** from Apps. Use the arrow keys and OK. Hold OK for app options. Press Back to close a panel.

Home stays under Android’s control. If Android asks which launcher to use, choose your previous one to keep it. To change it later, try **Veylo → Settings → System → Home Screen**. Some TVs only allow opening Veylo from Apps. Skip optional permissions to try the launcher.

## Install from a computer

Use Python 3.9+ and [Google Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools). Put the extracted platform-tools folder beside install.py or put adb on PATH. No pip packages, build tools or GitHub login needed.

Connect the TV over USB debugging or use the wireless debugging screen on a trusted network. Approve the computer on the TV. For wireless pairing use the pairing port first, then the separate connection port shown on the main debugging screen. Older TVs may offer only network debugging. Skip pairing on those sets and use the connection address they show.

```sh
adb pair TV_IP:PAIR_PORT
adb connect TV_IP:CONNECT_PORT
adb devices
```

Replace the sample addresses with the ones shown on your TV. Enter the temporary code locally when adb asks. Clone this repository or extract the [source ZIP](https://github.com/harshofficial951641/veylo/archive/refs/heads/main.zip), then run one command inside the folder.

**Windows**

```powershell
py -3 install.py
```

**macOS or Linux**

```sh
python3 install.py
```

The installer checks the pinned APK hash, identifies a single authorized TV, installs with data preserved, and asks Android to open Veylo. Turn debugging off afterwards if you enabled it for this install.

| Situation | What to do |
| --- | --- |
| Check the download without a TV | Append `--verify-only` |
| Check the TV without installing | Append `--check` |
| Multiple devices | Append `--serial SERIAL` using the exact TV entry from `adb devices` |
| Already have the APK | Append `--apk Veylo.apk` |
| Unauthorized or offline | Wake the TV, verify the address and approve the computer |
| Signature conflict or downgrade | Stop. Keep the installed version and its data. Check the release source |
| No previews | Open an installed streaming app directly. Availability varies by provider, region and network |
| Locked-down TV | Use the original launcher if installation is blocked |

## Remove Veylo

If you selected Veylo as Home, restore the original launcher in Android settings first. Turn off any optional Veylo accessibility or device admin access you enabled. In Android Settings → Apps → Veylo, choose Uninstall. This removes Veylo’s local settings. The separate TV Home package and your streaming apps stay installed.

## What is included

- A six-app glass dock, visible focus outline, search, profiles, Control Center and motion preferences.
- An offline ocean wallpaper. Online previews use third-party catalogs and artwork services. The default JustWatch feed is unofficial. Search and online suggestions can send queries or requests to providers.
- Optional Watch Next, weather, sleep and Home-button features depend on TV permissions. Presentation mode can serve a local web interface when enabled. External streaming apps and AirPlay receivers are separate installs.

## Development

Native Java, no Gradle. Use JDK 17, Android SDK Platform 34 and Build Tools 34.0.0. Set JAVA_HOME and ANDROID_HOME. Run `bash build.sh` for a local debug-signed build on Linux or macOS with zip installed. For release signing, set RELEASE_KEYSTORE, RELEASE_KEY_ALIAS and RELEASE_KEYSTORE_PASS outside the checkout. On Windows run `./build.ps1` with those variables set. A different signing key cannot update the public APK. Run `python -m unittest -v` for installer tests.

Derived from [Hume Launcher](https://github.com/petrobot-admin/hume-launcher/tree/19bd8b1fa2d535929c768e6e197a9f464e89f953) by Petrobot. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Independent project. Provider names and marks belong to their owners.
