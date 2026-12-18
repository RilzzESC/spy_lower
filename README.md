# Kuper QRIS ShopeePay Bridge

Aplikasi Android (`NotificationListenerService` + Jetpack Compose) untuk meneruskan notifikasi **QRIS ShopeePay** ke server webhook meskipun aplikasi ditutup, lengkap dengan GitHub Actions (`.github/workflows/app_build.yml`) untuk membangun APK otomatis.

## Cara Build APK via GitHub Actions
1. Ekstrak seluruh isi ZIP ini ke root repository GitHub kamu.
2. Commit & push ke branch `main` atau `master`.
3. Buka tab **Actions** -> workflow **Build Android APK**.
4. Setelah selesai, unduh file APK di bagian **Artifacts** -> `kuper-qris-debug-apk`.

## Cara Pakai di HP Android
1. Install APK hasil build.
2. Buka aplikasi **Kuper QRIS Bridge**.
3. Tekan **Buka Pengaturan Notification Access** lalu aktifkan **Kuper QRIS**.
4. Isi **Webhook URL** (dan Bearer Token jika diaktifkan di server).
5. Pastikan **Battery Optimization** disetel ke *Unrestricted* agar tidak dibatasi sistem.
6. Aktifkan switch **STATUS: RUNNING**.

## Menjalankan Server (Opsional)
```bash
cd server
docker compose up -d --build
```
