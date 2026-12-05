PIW TTS REVISI — SUMBER PROYEK

Fitur:
- Komentar, Gift, Join, Follow: ON/OFF terpisah.
- Kolom template ucapan per fitur.
- Pilihan gender suara Wanita/Pria per fitur.
- Kecepatan, volume, jeda antarbacaan per fitur.
- Preview TTS khusus setiap fitur.
- Koneksi TikTok LIVE memakai username.
- Floating button PT dengan izin tampil di atas aplikasi lain.

PENTING:
1. Ekstrak ZIP ini.
2. Upload/replace seluruh isi folder proyek ke repository GitHub PITI-TTS.
3. Pastikan file Gradle Wrapper (gradlew, gradlew.bat, folder gradle/wrapper) tetap ada di repository. ZIP ini berisi source dan workflow; salin file wrapper dari repository lama bila belum ada.
4. Buka Actions > Build PIW TTS APK > Run workflow.
5. Jika build gagal, kirim screenshot error pertama yang berwarna merah.

Catatan teknis:
- Pemilihan Pria/Wanita memakai label preferensi. Hasil suara yang benar-benar terdengar bergantung pada voice yang tersedia pada mesin TTS Android; dukungan pemilihan gender eksplisit berbeda antar perangkat.
- TikTokLiveJava adalah library tidak resmi/reverse-engineered dan koneksi/event TikTok dapat berubah.
- Suara dari TTS Android tidak otomatis dijamin masuk ke audio siaran TikTok. Uji dari akun penonton lain.
