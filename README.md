# Nocta Launcher
1. Buka folder ini di Android Studio (install NDK + CMake dari SDK Manager), Build > Build APK.
2. Install, buka, "Pilih APK Minecraft" (APK 0.14.3 punya lu sendiri), tunggu restart, "Main".
3. Mod: <Android/data/com.nocta.launcher/files/mods>/scripts/*.js dan native/*.so
Cara kerja: lib armeabi-v7a + dex APK game digabung ke classloader launcher (GameInjector).
