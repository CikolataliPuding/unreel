# Unreel — CLAUDE.md

Instagram Reels ve YouTube Shorts'a erişimi engelleyen bir Android uygulaması.
Kullanıcı Instagram ve YouTube'un resmi uygulamalarını normal kullanmaya devam eder;
sadece kısa video bölümleri ulaşılamaz hale gelir.

İki kişilik bir öğrenci projesi. Amaçlarımız eşit ağırlıkta:
1. Arkadaşımızın ve çevremizdeki birkaç kişinin gerçekten kullanması
2. Portföy / staj başvurularında gösterilebilir olması
3. Android ve erişilebilirlik API'lerini öğrenmek

## Çalışma kuralları (Claude için)

- **Önce plan, sonra kod.** Her özelliğe plan moduyla başla. Planı biz onaylamadan kod yazma.
- **Her oturumda tek bir özellik.** Kapsam dışına taşan bir şey fark edersen yapma, öner.
- **Kodu açıkla.** Yazdığın her önemli parçanın nasıl ve neden çalıştığını kısaca anlat.
  Mülakatta bu kodu biz anlatacağız; anlamadığımız kod istemiyoruz.
- **Küçük commit'ler**, anlamlı mesajlarla (`feat:`, `fix:`, `docs:`, `refactor:`).
- **View ID, metin veya açıklama değerlerini koda gömme.** Hepsi kural dosyasında durur (bkz. Mimari).
- **Emin olmadığın view ID'lerini uydurma.** Aday değer önerirsen "doğrulanmalı" diye işaretle;
  gerçek değerler hata ayıklama moduyla cihazda doğrulanır.
- Bağımlılık eklemeden önce sor. Hedef: minimum bağımlılık.
- Kod yorumları Türkçe, kod (isimler) İngilizce.

## Kapsam kararları

| Konu | Karar |
|---|---|
| Hedef uygulamalar | Instagram (`com.instagram.android`) ve YouTube (`com.google.android.youtube`) |
| Alt menüdeki Reels / Shorts sekmesi | Görünmez ve basılamaz (üstü menü renginde, dokunuşu yutan overlay ile kapalı; renk kural dosyasında) |
| Reels/Shorts görüntüleyicisi herhangi bir yoldan açılırsa (akış, Keşfet, DM, bildirim, link) | Siyah "You UNREELed" perdesi açılır ve "geri" hemen basılır; perde ~1,5 sn daha ekranda kalır (altı kaydırılamaz). Geri geciktirilmez: geciktirilince Shorts küçük pencereye kaçırılabiliyordu |
| Ana akıştaki Reels gönderileri, YouTube Shorts rafı | Görünmez (üstü kapalı, kaydırmayla birlikte hareket eder) |
| Uygulamayı kapatma / silme | PIN gerekir; PIN kullanıcıda değil, güvendiği başka birinde durur |
| PIN kaybolursa | Kurtarma yolu olacak (örn. kilit açma isteği 24 saat sonra geçerli olur) — plan aşamasında netleşecek |
| Dağıtım | APK olarak, GitHub Releases üzerinden. Play Store'a çıkılmayacak |
| Gizlilik | Ekran içeriği sadece cihazda işlenir. Cihazdan dışarı veri çıkmaz; tek ağ isteği kural dosyasını indirmek |

### Kapsam dışı

- Resmi uygulamaların APK'sını değiştirmek (ReVanced tarzı) — kullanım şartlarına aykırı
- Play Store politikalarına uyum çalışması
- iOS
- Web / WebView istemcisi → ayrı bir sonraki aşama, şimdilik dokunulmayacak
- Güvenli mod, ADB, fabrika ayarları gibi yollarla kapatmayı engellemek (mümkün değil; README'de belirtilecek)

## Teknik yaklaşım

- Kotlin, minSdk 26, targetSdk 34
- `AccessibilityService`: ekran ağacını okuyup Reels/Shorts'u tespit eder
- `TYPE_ACCESSIBILITY_OVERLAY`: sekme kilidi, perde ve akış kapatma için (ek overlay izni gerektirmez)
- `performGlobalAction(GLOBAL_ACTION_BACK)`: otomatik geri atma

### Mimari ilkeler

- **Kural dosyası:** Tespit sinyalleri (view ID, content description, metin) bir JSON dosyasında tutulur.
  Uygulama paketlenmiş bir varsayılanla gelir, ardından GitHub'daki güncel sürümü çeker.
  Instagram/YouTube güncellenip tespit bozulduğunda yeni APK değil, sadece JSON güncellenir.
- **Birden fazla sinyal:** Tek bir view ID'ye güvenme. ID + açıklama + metin birlikte kullanılır.
  Türkçe ve İngilizce arayüz birlikte desteklenir.
- **Hata ayıklama modu:** Debug sürümde ekran ağacı logcat'e yazılır. Overlay'ler debug'da da gerçek
  görünümündedir (perde siyah, sekme örtüsü menü rengi); perdenin köşesinde "DEBUG" etiketi olur.
  Yeni bir arayüz değişikliği bu modla dakikalar içinde incelenebilmeli.
- **Performans:** `TYPE_WINDOW_CONTENT_CHANGED` çok sık gelir; taramalar seyreltilir (throttle, en fazla 200 ms'de bir).
  Debounce değil: akışta oynayan video olayları hiç susturmaz, debounce taramayı hiç yapmazdı.
  Ekran değişiminde (`TYPE_WINDOW_STATE_CHANGED`) beklemeden taranır.
- **Temizlik:** Kullanıcı hedef uygulamalardan çıktığında tüm overlay'ler kaldırılır. Bunun için servis paket
  filtresiz çalışır: diğer uygulamaların sadece "ekran değişti" olayına bakılır (içerik okunmaz).
- **Asla hapsetme:** Unreel kullanıcıyı telefonunda asla kilitlememeli. Sistem çubukları (geri / ana ekran /
  son uygulamalar) her zaman açık ve kullanılabilir: perde içerik alanındaki dokunuşları yutar ama alanı çubukların
  dışı olarak açıkça hesaplanır, çubuklara taşmaz. Kullanıcı uygulamadan çıkınca perde hemen kalkar; küçük pencere
  (resim içinde resim) görüntüleyici sayılmaz. Sekme örtüsü sadece sekmenin dikdörtgeninde dokunuş yutar.
  (Shorts küçük pencereye alınınca perdenin takılıp telefonu kilitlediği hatadan çıkan ders.)

## Aşamalar ve "bitti" tanımları

1. **Altyapı + çekirdek**
   Kural dosyası (yerel + uzaktan), hata ayıklama modu, sekme kilidi, görüntüleyiciden otomatik geri atma.
   *Bitti:* İki telefonda, TR ve EN arayüzde, tüm giriş yollarından Reels/Shorts açılamıyor.
   Hedef uygulamalardan çıkınca overlay kalmıyor; normal kullanımda yanlış tetiklenme yok.
2. **PIN koruması**
   Ayarlar uygulamasında Unreel ile ilgili ekranlar (erişilebilirlik servisini kapatma, uygulama bilgisi,
   kaldırma) açılınca perde + PIN. Kurtarma yolu.
   *Bitti:* PIN'siz kapatma, durdurma ve silme denemeleri en az iki farklı markada (örn. Samsung + başka) engelleniyor.
3. **Akış gizleme**
   Önce YouTube Shorts rafı, sonra Instagram akışındaki Reels gönderileri.
   *Bitti:* Normal hızda kaydırırken içerik görünmüyor.
4. **Teslim**
   README, kurulum rehberi, kısa demo videosu, GitHub Releases'ta APK.

## Test matrisi

| Cihaz | Android | Dil | Sahibi |
|---|---|---|---|
| OPPO Reno2 Z (CPH1951), ColorOS | 11 | TR | Egemen |
| Xiaomi 23090RA98G (Redmi Note 13 Pro+), HyperOS/MIUI | 13 | EN | Arkadaş |

Her aşamada kontrol edilecek giriş yolları: alt menü sekmesi, akış, Keşfet, DM linki, bildirim,
profildeki Reels sekmesi, YouTube ana sayfa Shorts rafı, dışarıdan açılan link.

## Bilinen riskler

- Instagram/YouTube güncellemeleri ve A/B testleri tespiti bozabilir → kural dosyası + hata ayıklama modu
- Tespit ekran çizildikten sonra yapılır; tam ekran görüntüleyicide bir anlık görüntü olabilir → önce perde, sonra geri
- Reels doğrudan bir linkten açılırsa geri tuşu uygulamadan çıkarır → kabul edilebilir
- YouTube'da küçük pencereden Shorts'a geri dönüşte perde ~1,5 sn gecikiyor (sebebi bulunamadı; "aktif pencere yok"
  hipotezi telefonda doğrulanmadı). Geri hemen basıldığı için Shorts'un küçük pencereye kaçması zaten engelli →
  öncelik düşük; gerekirse pencere listesiyle (flagRetrieveInteractiveWindows) incelenecek
- Markaların ayar uygulamaları farklı → PIN koruması birden fazla markada test edilmeli
- Android 13+: Play Store dışından yüklenen uygulamalarda erişilebilirlik izni "kısıtlı ayar"dır.
  Kurulum rehberinde: Ayarlar → Uygulamalar → Unreel → ⋮ → Kısıtlanmış ayarlara izin ver

## İş bölümü

- _Kişi 1:_ tespit motoru, AccessibilityService, overlay'ler
- _Kişi 2:_ PIN koruması, uygulama arayüzü, README ve kurulum rehberi

## Notlar

- Planlama öncesinde hazırlanmış bir prototip var (`odak.zip`). Sadece referans; kod oradan
  kopyalanmayacak, her parça plan modunda baştan tasarlanacak.
