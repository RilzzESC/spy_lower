# Kuper QRIS ShopeePay Bridge v2.1

## Pembaruan Utama v2.1
- **Logcat Diagnostik Lengkap:** `Log.d` / `Log.e` aktif di `KuperHeartbeatService`, `ShopeePayQrisListenerService`, `NetworkClient`, `HeartbeatAlarmReceiver`, dan `BootReceiver`.
- **Ketahanan Latar Belakang (HiOS 16.3.0):** kombinasi `ScheduledExecutorService`, `AlarmManager.setAndAllowWhileIdle`, `PARTIAL_WAKE_LOCK` singkat saat cek, `onTaskRemoved` auto-restart, dan `BootReceiver`.
- **Antrean Retry Lokal:** payload QRIS yang gagal terkirim saat koneksi drop disimpan ke antrean dan otomatis dikirim ulang saat heartbeat berikutnya berhasil.
- **Log Server `/health`:** `server/main.py` sekarang mencetak timestamp setiap `GET /health` masuk.
