# Kuper QRIS ShopeePay Bridge v2

## Pembaruan Utama v2
- **Foreground Service & Notifikasi Bar:** saat switch **SERVICE RUNNING** aktif, muncul notifikasi persisten yang menampilkan status server (`Online/Offline`), nilai TTL, dan jumlah QRIS terkirim.
- **Realtime Cek + TTL:** interval pengecekan `/health` ke server dapat diatur langsung dari aplikasi (`5–120 detik`).
- **Tombol Tes Kirim & Toggle Filter Ketat:** memudahkan diagnosa jika notifikasi ShopeePay tidak terkirim ke server.
- **UI/UX diperbarui:** tema gelap modern dengan indikator status *realtime*, kartu metrik, dan riwayat aktivitas.
