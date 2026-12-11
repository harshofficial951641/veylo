# Installing Veylo for a user

Only perform installation when the user asks for it. This is a native Android TV app. There is no server to deploy.

1. Use this repository from https://github.com/harshofficial951641/veylo. Work in its root. Do not build the source to install it.
2. If you cannot run commands on the user’s computer, give them the direct APK link in README.md and the three manual steps. Do not claim an install.
3. Use Python 3.9 or newer. Windows uses py -3. macOS and Linux use python3. No pip install. If adb is missing, use Google’s official Platform-Tools linked in README.md. The installer also recognizes a platform-tools folder beside install.py.
4. Run adb devices. Use only a TV the user identifies. For zero devices, ask them to enable debugging and show the TV connection address. Use adb connect with that address. If pairing is required, use adb pair with the separate pairing port and let the user enter the code locally. Wait for authorization on the TV. Never scan the network.
5. Run the matching command. For multiple devices append --serial followed by the exact selected TV serial. Never guess. The script performs its own preflight.

Windows

```powershell
py -3 install.py
```

macOS and Linux

```sh
python3 install.py
```

6. A successful result means Android accepted the launch. Ask the user to confirm the picture and remote. Report any failure verbatim after removing private details. Do not retry checksum or signature failures by bypassing checks or uninstalling anything.
7. Leave the default Home, stock apps and permissions alone. Never disable a package, grant privileged access, automate prompts, flash firmware or use root. For removal requests follow README.md and explain the loss of Veylo preferences first.

If Python is unavailable but adb works, download [the pinned APK](https://github.com/harshofficial951641/veylo/releases/download/v1.0.0-beta.2/Veylo.apk), compare its SHA-256 to Veylo.apk.sha256, and verify the authorized target is Android TV API 26 or newer. Only then use these commands with the actual serial.

```sh
adb -s SERIAL install -r Veylo.apk
adb -s SERIAL shell pm path com.harsh.veylo
adb -s SERIAL shell am start -W -n com.harsh.veylo/.MainActivity
```
