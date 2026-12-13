# Tahap 6.13 — Kelola Sumber Dana

Branch: feature/wallet-management, dari main lokal 35f0c62 (Tahap 6.12).
Build, tes otomatis, emulator, dan publikasi Rules tidak dijalankan oleh agen.
Tinjau dan publikasikan C:\Android_App\firestore.rules secara manual sebelum menguji fitur server.
Room kini versi 4 dengan MIGRATION_3_4; schema hasil KSP akan dihasilkan saat pengguna menjalankan build.

## Checklist manual

- [ ] Akun baru: onboarding masih menyimpan profil dan Cash serta provider terpilih secara atomik.
- [ ] Profil → Kelola Sumber Dana: nama, jenis, saldo berjalan, dan status benar; daftar Aktif dan Arsip terpisah.
- [ ] Tambah e-wallet yang belum dimiliki dengan saldo awal 125000: input tampil 125.000 saat mengetik; saldo dompet, Digital, dan Total Saldo naik Rp 125.000. Tidak ada transaksi baru; pemasukan dan Statistik tidak berubah.
- [ ] Tambah bank dengan saldo awal 0 berhasil. Input kosong/negatif/di luar rentang Long ditolak. Ketuk Simpan berulang: hanya satu dokumen dengan ID provider katalog.
- [ ] Provider aktif tidak bisa ditambahkan lagi. Provider arsip diarahkan ke Aktifkan kembali, bukan dibuat ulang.
- [ ] Buat transaksi pada e-wallet, lalu arsipkan saat saldo masih ada. Batalkan dialog dahulu untuk memastikan status tidak berubah; konfirmasi lalu pastikan ID, openingBalance, createdAt, dan transaksi tetap.
- [ ] Beranda: Total Saldo dan Digital tetap menghitung saldo arsip beserta transaksi lama; dompet hilang dari Sumber dana aktif. Kontribusi arsip ditampilkan, termasuk saldo negatif. Ikon mata menyembunyikan nominal kontribusi arsip juga.
- [ ] Riwayat tetap menampilkan nama dompet arsip. Pemasukan/pengeluaran dan Statistik tidak berubah hanya karena pengarsipan.
- [ ] Transaksi baru tidak menawarkan dompet arsip. Edit transaksi lama: boleh mempertahankan dompet arsip semula atau pindah ke dompet aktif, tetapi tidak ke dompet arsip lain. Ulangi dengan kategori kustom arsip yang sama.
- [ ] Aktifkan kembali: ID, saldo awal, waktu pembuatan, dan riwayat tetap; dompet muncul lagi pada form transaksi baru; tidak ada transaksi tambahan.
- [ ] Cash selalu aktif dan tidak memiliki aksi Arsipkan.
- [ ] Putus jaringan sebelum simpan: ketukan berulang diblokir saat busy; retry memakai payload yang sama. Bila konflik/status berubah, gunakan Muat data server dan periksa status untuk kembali ke daftar terbaru.
- [ ] Simulasikan simpan diakui server tetapi refresh gagal: muncul Coba ulang refresh saja; tombol tersebut tidak mengirim ulang write. Setelah refresh berhasil, daftar mencerminkan server.
- [ ] Tutup/buka aplikasi dan uji cache offline: seluruh dompet aktif/arsip tetap per UID. Logout/login UID lain tidak menampilkan dompet akun sebelumnya.
- [ ] Upgrade database versi 3 → 4: cache lama tetap ada dan dompet lama default aktif sebelum refresh.

## Pemeriksaan Rules oleh pengguna

- [ ] Pemilik UID yang onboarding selesai boleh membuat bank/e-wallet katalog dengan providerId sama dengan ID dokumen, type cocok, openingBalance integer >= 0, active true, createdAt server timestamp.
- [ ] Tolak UID lain, provider asing, type salah, saldo negatif, active false saat create, waktu palsu, dan field tambahan.
- [ ] Update bank/e-wallet hanya active boolean; perubahan openingBalance/providerId/type/createdAt dan penghapusan dokumen ditolak. Arsip Cash ditolak.
- [ ] Create transaksi dan perpindahan walletId ke arsip ditolak; update transaksi dengan walletId arsip semula diizinkan. Validasi kategori kustom dan field transaksi lain tetap berlaku.
