# Unreel

**Instagram Reels ve YouTube Shorts'u engelleyen bir Android uygulaması.**
Instagram ve YouTube'u normal kullanmaya devam edersiniz; sadece kısa video bölümlerine ulaşılamaz.

*An Android app that blocks Instagram Reels and YouTube Shorts while leaving the rest of both apps usable.
Built on Android's Accessibility API; everything runs on-device.*

> ⚠️ **Ön sürüm.** Şimdilik bir OPPO (Android 11) üzerinde test edildi. PIN koruması henüz yok.

---

## Ne yapar?

| Durum | Unreel ne yapar |
|---|---|
| Alt menüdeki **Reels / Shorts** düğmesi | Görünmez ve basılamaz (üstü menü rengiyle örtülür) |
| Reels / Shorts herhangi bir yoldan açılırsa (akış, Keşfet, DM, YouTube ana sayfa rafı, link) | Siyah **"You UNREELed"** ekranı gelir, otomatik "geri" basılır, ~1,5 sn sonra kaldığınız yere dönersiniz |
| Instagram / YouTube'un geri kalanı | Hiç dokunulmaz |

**Sizi asla telefonda hapsetmez:** "You UNREELed" ekranı açıkken bile geri, ana ekran ve son uygulamalar
tuşları/hareketleri her zaman çalışır; uygulamadan çıktığınız an ekran kalkar.

## Gizlilik

- Unreel'in **internet izni yok**; hiçbir veri cihazdan çıkmaz.
- Ekran içeriği **sadece Instagram ve YouTube içindeyken** okunur, o da sadece Reels/Shorts'u tanımak için.
- Diğer uygulamalarda yalnızca **hangi uygulamanın önde olduğuna** bakılır (çıktığınızda engelleme
  katmanlarını kaldırmak için); içerikleri okunmaz.

## Kurulum (arkadaşlar için)

1. **[Releases](https://github.com/CikolataliPuding/unreel/releases)** sayfasından en son `unreel-vX.Y.Z.apk` dosyasını indirin.
   GitHub hesabı gerekmez.
2. İndirilen dosyaya dokunun. Telefon "bilinmeyen uygulamaları yükleme" iznini sorarsa tarayıcıya / dosya
   yöneticisine izin verin.
3. **Play Protect** "tanınmayan uygulama" uyarısı gösterebilir: **Ayrıntılar → Yine de yükle**.
   (Erişilebilirlik izni isteyen ve Play Store dışından gelen her uygulamada çıkar.)
4. **Android 13 ve üstü:** Ayarlar → Uygulamalar → Unreel → sağ üstte **⋮** → **Kısıtlanmış ayarlara izin ver**.
   Bu adım olmadan bir sonraki adımdaki anahtar gri kalır.
5. Unreel'i açın → **Erişilebilirlik ayarlarını aç** → (genelde altta "İndirilen uygulamalar") **Unreel** → aç → izin ver.
   Unreel ekranında **"Koruma açık"** yazmalı.
6. **Pil ayarı** (önerilir; telefon servisi kapatmasın — menü adları marka ve sürüme göre biraz değişebilir):
   - Samsung: Ayarlar → Pil → Arka plan kullanım sınırları → **Hiç uyumayan uygulamalar**'a Unreel'i ekleyin.
   - OPPO / Realme: Ayarlar → Pil → Unreel → **Arka planda çalışmaya izin ver**.
   - Xiaomi: Ayarlar → Uygulamalar → Unreel → Pil tasarrufu → **Kısıtlama yok**.

**Güncelleme:** yeni sürümün APK'sını indirip üstüne kurun; ayarlarınız korunur.

## Bilinen sınırlar

- Reels/Shorts açıldıktan sonra tespit edilir; özellikle Instagram'da ilk kare çok kısa bir an görünebilir.
- Uygulama içinden telefonun temasından farklı bir tema seçtiyseniz, sekme örtüsünün rengi menüyle tutmayabilir.
- YouTube'da Shorts küçük pencereden (resim içinde resim) tam ekrana alınırsa engelleme ~1,5 sn gecikebilir.
- Reels bir linkten doğrudan açıldıysa "geri" sizi uygulamadan çıkarır.
- Unreel şu an Erişilebilirlik ayarlarından kapatılabilir (PIN koruması planlanıyor). Güvenli mod, ADB veya
  fabrika ayarları gibi yollarla kapatmayı engellemek ise mümkün değil.
- Instagram / YouTube güncellemeleri tespiti bozabilir; o durumda yeni sürüm yayınlanır.

## Nasıl çalışır?

```
Erişilebilirlik olayı ──► ScanThrottle ──► sistem araması ──► ScreenMatcher ──► BlockController ──► perde / geri / sekme örtüsü
   (ekran değişti)       (en fazla 200 ms'de    (sadece aday        (kurallarla          (ne zaman ne
                          bir tarama)            düğümler)          karşılaştır)          yapılacağı)
```

- **`AccessibilityService`** Instagram ve YouTube'un ekran ağacını okur.
- **Kural dosyası** ([`rules/rules.json`](rules/rules.json)): view ID'ler, açıklamalar, metinler ve menü renkleri
  kodda değil burada durur. Instagram/YouTube arayüzü değişince sadece bu dosya güncellenir.
  Değerler iki cihazda, Türkçe ve İngilizce arayüzde doğrulandı.
- **Sistem araması:** ağacın tamamını kopyalamak yerine Android'in `findAccessibilityNodeInfosBy…` fonksiyonlarıyla
  sadece aday düğümler alınır (Instagram'da yüzlerce çağrı yerine 2–5).
- **Eşleştirme kuralları** (cihaz dökümlerinden çıktı): sadece görünür düğümler; açıklamada tam eşleşme;
  sekme için tıklanabilirlik; küçük pencere (ekranın yarısından küçük) görüntüleyici sayılmaz.
- **Throttle, debounce değil:** akışta oynayan video olayları hiç susturmaz; debounce taramayı hiç yapmazdı.
- **Overlay'ler** `TYPE_ACCESSIBILITY_OVERLAY` ile çizilir (ek "üstte göster" izni gerekmez). Perde, sistem
  çubuklarının dışındaki alanı açıkça hesaplayarak kaplar.
- Mantığın Android'den bağımsız kısımları (`ScreenMatcher`, `ScanThrottle`, `BlockController`, `RulesParser`,
  `TreeFormatter`) bilgisayarda birim testleriyle doğrulanır.

## Geliştirme

Gereken: Android Studio (kendi Java'sıyla gelir), Android SDK.

```powershell
./gradlew assembleDebug testDebugUnitTest
```

**Hata ayıklama modu (debug sürüm):** yeni bir ekran açıldığında ekran ağacı logcat'e yazılır (`tag:Unreel`).
İstenen anda döküm için:

```powershell
adb shell am broadcast -a com.unreel.debug.DUMP_TREE
```

**Release imzalama:** `keystore.properties.example` dosyasını `keystore.properties` olarak kopyalayıp doldurun
(git'e girmez), sonra `./gradlew assembleRelease`.

## Yol haritası

1. ~~Altyapı + çekirdek~~ — tespit, sekme örtüsü, perde + otomatik geri *(ikinci cihazda yeniden test bekliyor)*
2. PIN koruması — Unreel'i kapatmak/silmek için güvenilen birinde duran PIN
3. Akış gizleme — YouTube Shorts rafı ve akıştaki Reels gönderileri
4. Teslim — demo videosu, kararlı sürüm
