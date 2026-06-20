# Mergan — Mato rangi tahlili (Android)

To'qimachilik uchun rang tahlili ilovasi. Telefon kamerasi orqali matoning
rangini o'lchaydi, eng yaqin **Pantone TCX** kodini topadi, ikki matoni
solishtiradi va **reaktiv bo'yoqlar** uchun taxminiy retsept beradi.

## Imkoniyatlar

- 📷 **Kamera orqali rang o'lchash** — matoning markaziy hududidan o'rtacha rang
  (chiziqli RGB fazoda, trimmed-mean bilan shovqin kamaytirilgan).
- 🎯 **Pantone TCX moslik** — CIEDE2000 (ΔE2000) bo'yicha eng yaqin kod va 2-3 muqobil.
- ⚖️ **Ikki bo'lakni solishtirish** — ekran ikkiga bo'linadi (A va B), o'xshashlik
  foizi va sifat bahosi ko'rsatiladi.
- 🧪 **Reaktiv bo'yoq retsepti** — qaysi bo'yoqdan qancha (% va % o.w.f.) qo'shilishi,
  bashorat qilingan rang va statistik aniqlik (ΔE2000, mos kelish ehtimoli).

## APK ni yuklab olish

Har bir `main` ga push qilinganda GitHub Actions avtomatik APK quradi.

1. Repozitoriyaning **Releases** bo'limiga o'ting.
2. Eng so'nggi `build-...` relizidan `Mergan-debug.apk` faylini yuklab oling.
3. Telefonda **Sozlamalar → Xavfsizlik → Noma'lum manbalar** ga ruxsat berib o'rnating.

> APK ni **Actions → tegishli ish (workflow run) → Artifacts** bo'limidan ham olish mumkin.

## Qo'lda qurish (ixtiyoriy)

```bash
./gradlew :app:assembleDebug
# Natija: app/build/outputs/apk/debug/app-debug.apk
```

Talablar: JDK 17, Android SDK (platform 34, build-tools 34.0.0).

## Texnik tafsilotlar

- Til/UI: **Kotlin + Jetpack Compose (Material 3)**
- Kamera: **CameraX**
- Rang fani: sRGB → CIELAB (D65), CIEDE2000
- Bo'yoq modeli: subtraktiv yutilish (absorbans) + manfiy bo'lmagan eng kichik
  kvadratlar (Lawson–Hanson NNLS)
- Pantone dataset: `app/src/main/assets/pantone_tcx.json` (keng tarqalgan ranglardan
  tanlangan to'plam — to'liq aniqlik uchun rasmiy ro'yxat bilan almashtirsa bo'ladi).

## Muhim eslatma

Natijalar telefon kamerasi, yorug'lik va ekran kalibrlanishiga bog'liq. Ishlab
chiqarish darajasidagi aniqlik uchun spektrofotometr va laboratoriya kalibrlash
tavsiya etiladi. Bo'yoq retsepti — dastlabki **taxmin**, namuna bo'yab tekshirish zarur.
