# Kuper QRIS ShopeePay Bridge v2.3

## Pembaruan Utama v2.3
- **Workflow Build Jelas (`app_build.yml`):** menambahkan `--console=plain` agar log error kompilasi Kotlin (`e:`) tampil utuh di GitHub Actions.
- **Filter Pembayaran Tanpa Kata QRIS:** mendukung format `Payment of Rp10 received` / `A payment of Rp10 has been received. Ref: ...` beserta ekstraksi `amount_raw` dan `ref_code`.
- **Perbaikan Kompilasi:** import `org.json.JSONObject` eksplisit di `KuperHeartbeatService.kt` dan penggunaan `mutableStateOf` standar di `MainActivity.kt`.
- **Anti-Double `/health`:** guard `heartbeatInFlight` dan jeda minimum `lastCheckTime`.
