# Tahap 6.15 — Anggaran Bulanan

Branch feature/monthly-budget dari main cf793a8 (Tahap 6.14).
Build, tes, emulator, download dan publikasi Rules tidak dijalankan agen.

## Data dan migrasi

- Firestore: users/{uid}/budgets/{yyyy-MM}, tepat limitAmount, createdAt, updatedAt.
- Create memakai server timestamp pada kedua field waktu; update mempertahankan createdAt dan memperbarui updatedAt.
- Room versi 6, MIGRATION_5_6 membuat cached_budgets dengan primary key ownerUid + monthId tanpa menghapus tabel/data lama.
- exportSchema dan konfigurasi KSP yang ada tetap aktif; schema 6.json dihasilkan saat pengguna menjalankan build.
- Refresh anggaran terpisah dari saldo/transaksi; kegagalan mempertahankan cache. Logout membersihkan cache per UID.
- Terpakai memakai calculateMonthlyStatistics(...).expense, occurredAt dan batas bulan Asia/Jakarta. Tidak ada write ke transaksi/dompet.

## Checklist manual

- [ ] Tinjau dan Publish manual C:\Android_App\firestore.rules sebelum menguji write anggaran.
- [ ] Upgrade dari database versi 5 tanpa clear data; saldo, dompet arsip, transaksi lama dan transfer tetap tersedia. Periksa schema 6.json setelah build.
- [ ] Beranda: saat loading jangan tampilkan status pasti belum diatur. Setelah sinkron berhasil tanpa dokumen, tampil Atur anggaran.
- [ ] Buka Anggaran: awal bulan berjalan WIB, panah dan Back kembali ke Beranda. Form/dialog ditutup dulu sebelum keluar halaman; tab awal tetap tanpa panah.
- [ ] Atur batas Rp100.000 dengan pengeluaran Rp30.000: Batas Rp100.000, Terpakai Rp30.000, Sisa Rp70.000 di halaman dan Beranda.
- [ ] Tambah pengeluaran sampai Rp120.000: Sisa Rp0 dan Melebihi anggaran Rp20.000.
- [ ] Edit nominal/tanggal expense dan hapus expense: angka mengikuti hasil refresh transaksi; pemindahan expense lintas bulan mengubah kedua bulan.
- [ ] Transfer BRI → Cash dan pemasukan tidak menambah Terpakai; saldo awal juga tidak dihitung.
- [ ] Pilih bulan/tahun lain: anggaran independen. Ubah/hapus satu bulan tidak memengaruhi bulan lain, transaksi, maupun saldo.
- [ ] Hapus: Batal/Back menutup konfirmasi tanpa menghapus. Konfirmasi menghapus hanya dokumen anggaran bulan terpilih.
- [ ] Nominal berformat titik ribuan langsung; 0, kosong, negatif, dan overflow Long ditolak.
- [ ] Ikon mata Beranda menyembunyikan semua nominal anggaran, termasuk selisih melebihi batas.
- [ ] Matikan jaringan: cache anggaran tetap tampil dengan peringatan; bila tanpa cache, jangan mengklaim belum diatur. Saldo/Riwayat tetap dapat dibuka.
- [ ] Ketuk Simpan berulang, retry setelah jaringan gagal, serta simpan berhasil tetapi refresh gagal: tidak ada write ganda; setelah konfirmasi server tersedia refresh-only.
- [ ] Buka ulang aplikasi dan logout/login UID lain: data persisten dan tidak tercampur lintas akun.
- [ ] Batas bulan: expense tepat 00:00 WIB tanggal 1 hanya masuk bulan baru, bukan bulan sebelumnya.

## Rules

- [ ] UID lain ditolak untuk get/list/create/update/delete.
- [ ] Tolak ID bulan salah (termasuk 0000-01, 2026-00, 2026-13), field hilang/tambahan, limit bukan integer positif, dan timestamp palsu.
- [ ] Create harus createdAt/updatedAt server timestamp; update harus mempertahankan createdAt dan updatedAt server timestamp.
- [ ] Rules transaksi, transfer, kategori, dan dompet tidak berubah.
