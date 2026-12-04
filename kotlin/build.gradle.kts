// Top-level build file — versi yang dipakai di sini semuanya sudah rilis
// dan saling cocok (AGP 8.5.2 + Kotlin 2.0.20). Kalau Android Studio
// menawarkan upgrade, jangan langsung ikut — starter ini diuji dengan
// kombinasi di bawah.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("com.google.devtools.ksp") version "2.0.20-1.0.25" apply false
}
