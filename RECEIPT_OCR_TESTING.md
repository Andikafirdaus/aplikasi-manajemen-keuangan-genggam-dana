# Tahap 6.16 — Scan Struk Pengeluaran

Branch feature/receipt-ocr dari main lokal 5876755 (Tahap 6.15).
Agen tidak menjalankan download, Gradle Sync, build, tes, emulator, atau deploy.
Pengguna perlu Gradle Sync untuk dependency bundled com.google.mlkit:text-recognition:16.0.1 melalui Version Catalog.
Gradle/AGP/Kotlin/JDK tidak diupgrade. Room, payload transaksi, dan Firestore Rules tidak berubah.

## Perilaku

- Scan tersedia pada form Pengeluaran, termasuk edit; kamera Activity Result TakePicture dan satu gambar PickVisualMedia (Photo Picker, fallback sistem sesuai AndroidX).
- Tidak meminta akses galeri luas atau izin kamera karena memakai aplikasi kamera eksternal.
- Kamera memakai FileProvider non-exported yang hanya mengekspos cache receipt-camera.
- OCR Latin bundled diproses di perangkat. Tidak ada unggah, log foto/teks OCR, atau penyimpanan teks mentah.
- Nominal/tanggal/toko ditawarkan per kolom melalui Pakai hasil scan. Tidak ada kolom ditimpa otomatis, termasuk kolom manual yang telah diisi.
- Pengguna tetap memeriksa/mengoreksi form, memilih dompet/kategori, dan menekan Simpan sendiri.
- Parser konservatif: label total saja; subtotal/pajak/diskon/tunai/kembalian dikecualikan. Konflik total dan tanggal ambigu memerlukan input manual.
- Tanggal numerik yyyy-MM-dd dan dd-MM-yyyy (juga slash/titik) didukung. Tahun 2 digit atau urutan hari/bulan ambigu tidak ditebak. Jam form dipertahankan.
- Nama toko hanya saran dari baris awal; format struk lain dapat memerlukan catatan manual. Rincian item belum diproses.
- Foto kamera dihapus setelah OCR sukses/gagal atau pembatalan/keluar form. Output terputus akibat process kill dibersihkan saat scan kamera berikutnya setelah berumur >24 jam; galeri asli tidak dihapus.

## Checklist manual

- [ ] Gradle Sync dan build sendiri, lalu buka Tambah → Pengeluaran. Pemasukan/Transfer tidak menawarkan Scan Struk.
- [ ] Kamera: Ambil Foto struk jelas, kembali ke form, terlihat status OCR dan review. Tidak ada transaksi tersimpan otomatis.
- [ ] Galeri: pilih satu gambar. Tidak ada permintaan izin akses seluruh galeri. Ulangi dengan gambar berotasi.
- [ ] Struk TOTAL Rp45.000 / TUNAI Rp50.000 / KEMBALI Rp5.000: saran total Rp45.000. Ulangi dengan Rp45.000,00, SUBTOTAL, PAJAK, dan DISKON.
- [ ] TOTAL BAYAR/GRAND TOTAL mendapat pengenalan. Dua label total dengan nilai berbeda ditandai konflik tanpa tombol memakai nominal.
- [ ] Tanggal 2026-12-13 atau 13/12/2026 dikenali; 03/04/2026 dan tahun 2 digit ditandai manual. Periksa jam tetap WIB dari form.
- [ ] Isi nominal, tanggal, catatan secara manual dahulu, lalu scan: semua nilai tetap sampai tombol Pakai hasil scan pada kolom terkait ditekan.
- [ ] Pakai nominal hasil scan lalu koreksi menjadi nominal lain di form sebelum Simpan; pilih dompet/kategori dan pastikan Riwayat menyimpan nominal koreksi.
- [ ] Foto buram, gambar bukan struk, atau total tanpa label: pesan gagal/tidak pasti, tetap dapat mengisi manual dan Simpan.
- [ ] Batal kamera/galeri dan Back saat OCR: tidak crash, isian manual tetap; file kamera sementara dibersihkan. Foto galeri asli tetap ada.
- [ ] Perangkat tanpa aplikasi kamera atau gagal membaca URI: pesan ramah dan alur manual tetap tersedia.
- [ ] Rotasi saat kamera terbuka, saat OCR, dan sesudah review: tidak crash atau memakai hasil pada transaksi lain. Bila review hilang setelah rotasi, scan dapat diulang; form tetap sumber data.
- [ ] Cek cache receipt-camera setelah selesai/batal; tidak ada foto aktif tertinggal. Uji offline setelah install bundled untuk memastikan OCR tidak memerlukan unduhan model.
- [ ] Pastikan retry simpan, saldo tidak cukup, edit/hapus transaksi, anggaran dan navigasi lama tetap berfungsi.
