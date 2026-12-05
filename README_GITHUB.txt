PIW TTS — source project Android

PENTING:
- Ini source awal/MVP, bukan APK yang sudah diuji di HP.
- TikTokLiveJava adalah library komunitas tidak resmi. TikTok dapat mengubah sistem LIVE kapan saja.
- Kode menghubungkan username publik dan menangani comment, gift, follow, join sesuai event yang disediakan library.
- Build Android + library Java 16 perlu diverifikasi di GitHub Actions. Jika dependency tidak kompatibel dengan Android/D8, workflow akan memperlihatkan error; jangan anggap APK berhasil sebelum Actions hijau.
- TTS diputar dari speaker/audio perangkat. Android/TikTok tidak menjamin suara aplikasi masuk ke audio siaran LIVE. Tes dengan akun penonton kedua wajib.
- Pilihan suara bergantung pada voice engine yang terpasang. Empat suara bukan jaminan tersedia di semua HP.

LANGKAH GITHUB (dari HP):
1. Download ZIP source ini dan ekstrak.
2. Buka github.com lalu login.
3. Tekan tombol + > New repository.
4. Nama repository: PIW-TTS. Pilih Public atau Private, lalu Create repository.
5. Di halaman repository pilih Add file > Upload files.
6. Upload SEMUA ISI folder PIW_TTS (bukan folder PIW_TTS sebagai satu file). Pastikan settings.gradle dan app/ terlihat di halaman utama.
7. Tekan Commit changes.
8. Pilih tab Actions. Jika diminta, tekan "I understand my workflows, go ahead and enable them".
9. Pilih workflow "Build PIW TTS APK" lalu tekan Run workflow.
10. Tunggu sampai selesai. Hijau = build berhasil; merah = build gagal dan perlu diperbaiki dari log.
11. Buka hasil run yang hijau, cari bagian Artifacts, download PIW-TTS-debug-apk.
12. Ekstrak ZIP hasil Actions, lalu install app-debug.apk di Android. Izinkan instalasi dari sumber tersebut jika Android meminta.

CATATAN UPLOAD:
File .github/workflows/android.yml harus ikut ter-upload. GitHub menyembunyikan folder titik pada beberapa pemilih file Android. Jika tidak bisa memilih .github, gunakan GitHub website mode desktop atau upload ZIP melalui fitur yang mendukung folder tersembunyi.

Setelah APK terpasang:
- Masukkan username LIVE tanpa @, tekan Mulai.
- Jalankan LIVE publik dari akun tersebut.
- Tes komentar, gift, follow, join.
- Gunakan akun lain sebagai penonton untuk memeriksa apakah suara TTS terdengar di siaran.
