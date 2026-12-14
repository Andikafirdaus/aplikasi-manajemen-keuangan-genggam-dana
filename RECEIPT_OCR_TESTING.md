# Tahap 6.16 — Scan Struk Pengeluaran

Branch feature/receipt-ocr dari main lokal 5876755 (Tahap 6.15).
Agen tidak menjalankan download, Gradle Sync, build, tes, emulator, atau deploy.
Pengguna perlu Gradle Sync untuk dependency bundled com.google.mlkit:text-recognition:16.0.1 melalui Version Catalog.
Gradle/AGP/Kotlin/JDK tidak diupgrade. Room, payload transaksi, dan Firestore Rules tidak berubah.

## Pratinjau foto sementara

- Kartu Scan Struk menampilkan bitmap yang sedang diproses selama OCR (tinggi 120 dp).
- Dialog Review hasil scan menampilkan foto di atas Nominal (tinggi 160 dp), foto utuh dengan ContentScale.Fit dan rasio asli; konten dialog tetap dapat digulir.
- Konfirmasi crop memperbarui pratinjau ke bitmap hasil crop. Batal crop mempertahankan foto dan draft review sebelumnya.
- Pratinjau hanya referensi bitmap di memori, tanpa decode/unduh ulang atau lampiran transaksi. Referensi dilepas saat ganti foto/tutup hasil/keluar halaman.
- [ ] Pilih foto galeri dan ambil foto kamera: setelah decode, thumbnail terlihat selama OCR; dialog menampilkan foto yang sama.
- [ ] Uji foto potret panjang/lanskap dan layar kecil: foto tidak terpotong/distorsi; kolom dan tombol tetap dapat dijangkau dengan scroll.
- [ ] Buka crop lalu Batal: foto dan draft tetap. Konfirmasi crop: thumbnail OCR dan foto dialog menampilkan hasil potongan.
- [ ] Koreksi kolom, Batal dan Pakai hasil scan tetap mengikuti perilaku sebelumnya; Simpan tidak menambahkan foto ke dokumen transaksi.

## Review dialog terbaru

Setelah OCR sukses, dialog Review hasil scan terbuka dengan Nominal (format Rupiah), Tanggal (dd/MM/yyyy), dan Catatan yang bisa diedit. Nilai OCR yang tidak tersedia tetap kosong. Satu tombol Pakai hasil scan memvalidasi seluruh kolom terisi, lalu menerapkannya sekaligus; kolom kosong mempertahankan form sebelumnya. Batal/Back menutup dialog tanpa mengubah form. Jam form dipertahankan. Dompet/kategori dan Simpan tetap manual. Tombol crop tetap ada jika nominal/tanggal belum pasti; pembatalan crop mempertahankan draft review. Instruksi lama tentang penerapan per kolom di bawah digantikan oleh alur dialog ini.

Checklist tambahan (belum dijalankan agen):
- [ ] Scan struk Indomaret yang sama: dialog otomatis berisi Rp25.500 dan 13/12/2026. Form di belakang belum berubah.
- [ ] Koreksi Catatan di dialog, tekan Batal: semua nilai form lama tetap.
- [ ] Buka review lagi, koreksi Catatan/nominal/tanggal, tekan Pakai hasil scan: ketiganya diterapkan sekaligus dan jam form tidak berubah.
- [ ] Kosongkan salah satu/semua kolom: kolom form terkait mempertahankan nilai lama.
- [ ] Nominal 0/overflow, tanggal tidak valid, dan catatan >250 karakter menahan penerapan; tidak ada perubahan parsial pada form.
- [ ] OCR yang kehilangan nominal/tanggal menampilkan kolom kosong yang bisa diisi manual; crop tetap tersedia. Buka crop, ubah kotak, Batal: draft dialog dan form tetap.
- [ ] Setelah hasil diterapkan, pilih dompet/kategori lalu Simpan sendiri; tidak ada transaksi otomatis.

## Perilaku

- Scan tersedia pada form Pengeluaran, termasuk edit; kamera Activity Result TakePicture dan satu gambar PickVisualMedia (Photo Picker, fallback sistem sesuai AndroidX).
- Tidak meminta akses galeri luas atau izin kamera karena memakai aplikasi kamera eksternal.
- Kamera memakai FileProvider non-exported yang hanya mengekspos cache receipt-camera.
- OCR Latin bundled diproses di perangkat. Tidak ada unggah, log foto/teks OCR, atau penyimpanan teks mentah.
- Nominal/tanggal/toko ditawarkan per kolom melalui Pakai hasil scan. Tidak ada kolom ditimpa otomatis, termasuk kolom manual yang telah diisi.
- Pengguna tetap memeriksa/mengoreksi form, memilih dompet/kategori, dan menekan Simpan sendiri.
- Parser konservatif: label total saja; subtotal/pajak/diskon/tunai/kembalian dikecualikan. Konflik total dan tanggal ambigu memerlukan input manual.
- Tanggal numerik yyyy-MM-dd dan dd-MM-yyyy (juga slash/titik) didukung. Pola dd.MM.yy-HH:mm memakai tahun 2000–2099, termasuk kode transaksi sesudah jam; urutan hari/bulan ambigu tetap manual. Jam form dipertahankan.
- Koma ribuan didukung jika pengelompokan valid (25,500); 25.500 dan 25.500,00 tetap didukung. Pecahan nonnol ditolak.
- Setelah foto dibuka, OCR berjalan langsung. Jika total/tanggal belum pasti atau OCR gagal, Potong foto & scan ulang membuka crop lokal dengan kotak seleksi yang bisa digeser dan ditarik sudutnya langsung di atas foto. Batal tidak mengubah saran maupun form. Foto disimpan sebagai bitmap di memori selama review; hasil kamera sementara dihapus setelah decode, crop tidak menulis file baru.

## Regresi parser dan scan ulang

- Jalankan sendiri unit test `com.genggamdana.receipts.ReceiptParserTest` di Android Studio, atau `gradlew.bat :app:testDebugUnitTest --tests com.genggamdana.receipts.ReceiptParserTest` dari C:\Android_App.
- Contoh regresi: `13.12.26-06:09/4.6.2`, `TOTAL BELANJA : 25,500`, `TUNAI : 30,000`, `KEMBALI : 4,500` harus memberi Rp25.500 dan 13 Desember 2026.
- Pilih/ambil foto yang sebagian tidak terbaca → tunggu OCR → Potong foto & scan ulang → sesuaikan area → Batal; pastikan saran lama dan isian manual tetap.
- Buka crop lagi pada foto yang sama: geser kotak seleksi atau tarik empat sudut; area luar kotak diredupkan. Konfirmasi → OCR ulang tanpa membuka galeri/kamera → pakai saran per kolom, koreksi manual, Simpan. Foto asli galeri tidak berubah.
- Uji foto potret dengan ruang kosong kiri/kanan dan foto lanskap dengan ruang kosong atas/bawah: batas crop harus mengikuti area gambar, bukan container. Crop hanya satu area berteks yang diketahui, periksa `bitmap` pada breakpoint OCR untuk memastikan hasil potongan tepat.

## Investigasi Indomaret — membutuhkan bukti OCR dari HP

Tidak ada foto atau hasil ML Kit dari perangkat yang tersedia pada workspace saat investigasi ini. Belum dapat dipastikan apakah label/nominal hilang, salah dikenali, atau terpisah antarblok. Parser tetap tidak menebak nominal.

1. Di C:\Android_App\app\src\main\java\com\genggamdana\ui\receipts\ReceiptScanSection.kt, pasang breakpoint baris 100 (statement `suggestion = withContext...`), sesudah `recognizer.process(...).await()` baris 97. Nonaktifkan opsi Log evaluated expression; gunakan breakpoint biasa, bukan logpoint.
2. Pilih foto Indomaret. Saat berhenti, periksa `bitmap` (View Bitmap / width / height), `result.text`, `result.textBlocks`. Untuk tiap block, buka `text`, `boundingBox`, `lines`; untuk tiap line buka `text`, `boundingBox`, `cornerPoints`, `elements`; untuk element buka `text` dan `boundingBox`.
3. Cari TOTAL BELANJA dan token nominal secara terpisah. Catat indeks block/line serta koordinat kiri/atas/kanan/bawah label dan nominal, juga baris TUNAI/KEMBALI terdekat. Jangan hanya mengandalkan `result.text`: ML Kit dapat mengeluarkan kolom kiri dan kanan dalam block berbeda.
4. Ulangi breakpoint setelah crop pada foto yang sama. Periksa bitmap crop serta posisi token dalam koordinat crop. Bandingkan apakah token hilang karena batas crop, masih salah terbaca, atau hanya urutan blok berbeda.
5. Di C:\Android_App\app\src\main\java\com\genggamdana\ui\receipts\ReceiptParser.kt, breakpoint baris 25 memeriksa `line`, `tail`, `values`, `next` (setelah next dideklarasikan di baris 27); breakpoint baris 35 memeriksa `candidates`, `uncertainAmount`, `lines`. Saat breakpoint sebelum deklarasi, lakukan Step Over dahulu.
6. Bagikan hanya potongan token label/nominal yang relevan, urutan block/line dan bounding box sebelum/sesudah crop; redaksi data pribadi. Jangan unggah foto atau seluruh teks OCR mentah.

Bukti lanjutan dari debugger pengguna: TOTAL BELANJA : dan 25,500 terbaca benar, tetapi nominal jauh di akhir result.text meski sejajar di foto. ReceiptScanSection sekarang meneruskan teks/bounding box baris dan elemen dari textBlocks. Parser mengaitkan angka di kanan pada baris visual yang sama dengan toleransi kemiringan kecil (sekitar 2 derajat, dibatasi berdasarkan tinggi baris). Kandidat yang lebih cocok/nyaris seri dengan label lain, beberapa kandidat, posisi hilang, pecahan, atau total bertentangan tetap manual. Tidak ada fallback berdasarkan urutan teks bila data posisi tersedia.

Tes `linksTotalAcrossDistantBlocksUsingVisualPositionNotTextOrder` mereproduksi pola terkonfirmasi dengan koordinat sintetis (bukan klaim bounding box persis dari HP), termasuk nominal pengecoh dan urutan dibalik. Tes tambahan mencakup kandidat milik DISKON/TUNAI/KEMBALI/ANDA HEMAT, posisi ambigu, konflik total dan elemen pada satu baris. Jalankan ReceiptParserTest sendiri; tes belum dijalankan agen. Pada HP, ulangi foto Indomaret sebelum/sesudah crop dan pastikan saran Rp25.500, tanggal tetap 13 Desember 2026, jam form tetap, dan penerapan hasil tetap per kolom. Breakpoint sebelum parser sekarang dapat dipasang pada statement `ReceiptParser.parse(result.text, positionedLines)` untuk memeriksa positionedLines tanpa logging.
- Uji gagal OCR pada gambar yang masih bisa dibuka, foto berotasi, batal crop dengan Back, dan tutup hasil scan; pastikan tidak ada file crop/teks OCR tersimpan.
- Nama toko hanya saran dari baris awal; format struk lain dapat memerlukan catatan manual. Rincian item belum diproses.
- Foto kamera dihapus setelah OCR sukses/gagal atau pembatalan/keluar form. Output terputus akibat process kill dibersihkan saat scan kamera berikutnya setelah berumur >24 jam; galeri asli tidak dihapus.

## Checklist manual

- [ ] Gradle Sync dan build sendiri, lalu buka Tambah → Pengeluaran. Pemasukan/Transfer tidak menawarkan Scan Struk.
- [ ] Kamera: Ambil Foto struk jelas, kembali ke form, terlihat status OCR dan review. Tidak ada transaksi tersimpan otomatis.
- [ ] Galeri: pilih satu gambar. Tidak ada permintaan izin akses seluruh galeri. Ulangi dengan gambar berotasi.
- [ ] Struk TOTAL Rp45.000 / TUNAI Rp50.000 / KEMBALI Rp5.000: saran total Rp45.000. Ulangi dengan Rp45.000,00, SUBTOTAL, PAJAK, dan DISKON.
- [ ] TOTAL BAYAR/GRAND TOTAL mendapat pengenalan. Dua label total dengan nilai berbeda ditandai konflik tanpa tombol memakai nominal.
- [ ] Tanggal 2026-12-13, 13/12/2026 dan 13.12.26-06:09/4.6.2 dikenali; 03/04/2026 dan tahun 2 digit di luar pola timestamp yang didukung ditandai manual. Periksa jam tetap WIB dari form.
- [ ] Isi nominal, tanggal, catatan secara manual dahulu, lalu scan: semua nilai tetap sampai tombol Pakai hasil scan pada kolom terkait ditekan.
- [ ] Pakai nominal hasil scan lalu koreksi menjadi nominal lain di form sebelum Simpan; pilih dompet/kategori dan pastikan Riwayat menyimpan nominal koreksi.
- [ ] Foto buram, gambar bukan struk, atau total tanpa label: pesan gagal/tidak pasti, tetap dapat mengisi manual dan Simpan.
- [ ] Batal kamera/galeri dan Back saat OCR: tidak crash, isian manual tetap; file kamera sementara dibersihkan. Foto galeri asli tetap ada.
- [ ] Perangkat tanpa aplikasi kamera atau gagal membaca URI: pesan ramah dan alur manual tetap tersedia.
- [ ] Rotasi saat kamera terbuka, saat OCR, dan sesudah review: tidak crash atau memakai hasil pada transaksi lain. Bila review hilang setelah rotasi, scan dapat diulang; form tetap sumber data.
- [ ] Cek cache receipt-camera setelah selesai/batal; tidak ada foto aktif tertinggal. Uji offline setelah install bundled untuk memastikan OCR tidak memerlukan unduhan model.
- [ ] Pastikan retry simpan, saldo tidak cukup, edit/hapus transaksi, anggaran dan navigasi lama tetap berfungsi.
