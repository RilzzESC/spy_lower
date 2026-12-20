# Kuper QRIS ShopeePay Bridge v2.2

## Pembaruan Utama v2.2
- **Filter Notifikasi Tanpa Kata QRIS:** mendukung format seperti `Payment of Rp10 received` / `A payment of Rp10 has been received. Ref: 219322357443569831.` serta mengekstrak `amount_raw` dan `ref_code`.
- **Cegah Double Health:** `KuperHeartbeatService` menambahkan guard `heartbeatInFlight` dan jeda minimum `lastCheckTime` agar alarm + scheduler tidak menembak `/health` ganda.
- **Anti-Bentrok Saat Keluar Aplikasi:** `onStartCommand` tidak lagi memanggil `restartScheduler()` secara membabi buta setiap kali `ACTION_START` masuk.
