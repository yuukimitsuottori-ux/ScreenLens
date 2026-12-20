# ScreenLens — Auto Screen Translator untuk Android

Terjemahkan teks apa pun di layar (game, chat, manga/webtoon, aplikasi asing) dan tampilkan hasilnya
**tepat di atas teks aslinya** lewat tombol melayang.

## Fitur
- **Satu klik**: tekan Mulai → langsung terjemah otomatis (mode otomatis aktif secara default)
- **Tile Pengaturan Cepat** "ScreenLens": mulai/berhenti dari mana saja tanpa buka aplikasi (tambahkan lewat edit Pengaturan Cepat)
- Tombol melayang: **ketuk** = terjemahkan ulang seketika, **tahan** = nyalakan/matikan mode otomatis, **seret** = pindah posisi
- Mode otomatis dengan interval 1,5–8 detik; berhenti memproses kalau layar tidak berubah
- OCR on-device (ML Kit): Latin, Mandarin, Jepang, Korea
- Deteksi bahasa per blok teks + terjemahan on-device (offline setelah model diunduh)
- Warna latar & warna teks hasil terjemahan menyesuaikan area aslinya, ukuran font otomatis muat di kotak
- UI Jetpack Compose (Material 3), mode gelap/terang

## Build
1. Buka folder ini di **Android Studio (Koala/2024.1+)**, tunggu Gradle sync.
   (Gradle wrapper di-download otomatis oleh Android Studio.)
2. Jalankan di HP fisik (Android 7.0+ / API 24+). Emulator bisa, tapi capture layar kadang tidak stabil.
3. Di aplikasi: **Siapkan model offline** (butuh internet sekali) → **Mulai** → izinkan overlay, notifikasi, dan
   perekaman layar.

## Arsitektur
| File | Fungsi |
|---|---|
| `MainActivity.kt` | UI Compose: pilih bahasa, mode otomatis, izin, start/stop |
| `TranslatorService.kt` | Foreground service: MediaProjection → capture → OCR → terjemah → overlay |
| `OcrEngine.kt` | ML Kit text recognition (Latin/Mandarin/Jepang/Korea) |
| `TranslationEngine.kt` | ML Kit language-id + translate, cache translator per pasangan bahasa |
| `ResultsOverlayView.kt` | Menggambar hasil + auto-fit font |
| `FloatingButton.kt` | Tombol melayang dengan gesture |

## Keterbatasan yang perlu diketahui
- Saat capture, tombol & overlay disembunyikan ±0,2 detik supaya tidak ikut terbaca OCR → di mode otomatis
  ada kedipan singkat tiap siklus. Naikkan interval kalau terasa mengganggu.
- Bahasa sumber yang bisa di-OCR: aksara Latin + Mandarin/Jepang/Korea. Rusia/Arab/Hindi/Thai hanya bisa jadi bahasa tujuan.
- Aplikasi dengan `FLAG_SECURE` (m-banking, sebagian app streaming) tampil hitam saat direkam — itu pembatasan Android.
- Android selalu menampilkan dialog persetujuan perekaman layar setiap kali dimulai (aturan sistem, tidak bisa dilewati), jadi "satu klik" = satu tekan Mulai + satu konfirmasi sistem.
