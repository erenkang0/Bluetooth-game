# UNO Masası 🎴

Android için **çevrimdışı çok oyunculu UNO**. 2-4 oyuncu, aynı ortamdaki
telefonlar arasında **Bluetooth** veya **Wi-Fi / LAN** üzerinden bağlanır —
internet gerekmez. Klasik UNO'nun tüm kartları ve kuralları uygulanmıştır.
İleride başka kart oyunları da eklenebilecek şekilde modüler kurgulandı.

> Not: Bir cihaz "masayı kurar" (sunucu olur), diğerleri katılır. Sunucu oyunun
> tek yetkili hakemidir; tüm kural kontrolü onda çalışır, diğer cihazlar sadece
> hamle gönderir ve masanın görüntüsünü alır. Bu, hile ve tutarsızlıkları önler.

## Özellikler

- **Tam klasik UNO kuralları**
  - 108 kartlık standart deste (her renkte 0, ikişer tane 1-9, ikişer Skip /
    Reverse / +2; 4 Joker ve 4 Joker +4).
  - Renk, sayı veya sembol eşleştirme; Jokerler her zaman oynanabilir.
  - **Skip**, **Reverse** (2 kişilik oyunda Skip gibi davranır), **+2**.
  - **Joker** (renk seçimi) ve **Joker +4** — resmî **itiraz** kuralıyla:
    haksız blöf yakalanırsa oynayan 4 çeker, itiraz haksızsa itiraz eden 6 çeker.
  - Oynayamıyorsan (ya da istemiyorsan) 1 kart çek; çektiğin kart oynanabilirse
    hemen oynayabilir veya pas geçebilirsin.
  - **"UNO!"** deme ve demeyeni **yakalama** (+2 kart ceza).
  - Resmî ilk kart kuralları: açılışta Joker +4 gelirse desteye geri karılır;
    Joker gelirse başlayan oyuncu renk seçer; Skip/Reverse/+2 ilk oyuncuya işler.
  - **El puanlaması** (sayı = değeri, aksiyon = 20, joker = 50) ve hedef puana
    (varsayılan 500) ulaşana kadar devam eden maç.
  - Deste bitince ıskarta yığını karılıp yeniden desteye alınır.
- **2-4 oyuncu**, Bluetooth veya Wi-Fi/LAN.
- **Otomatik keşif**: Wi-Fi'da NSD (mDNS) ile masalar otomatik bulunur; ayrıca
  elle IP girme desteği. Bluetooth'ta eşleştirilmiş ve taranan cihazlar listelenir.
- **Bağlantı kopması dayanıklılığı**: sırası gelen oyuncu düşerse masa otomatik
  ilerler (kart çeker / pas geçer), oyun kilitlenmez.
- **Elle çizilen kartlar** (resim dosyası yok) — her ekran boyutunda net görünür.
- Türkçe arayüz.

## Proje yapısı

```
gametable/
├── core/                       Saf Kotlin (Android'siz) — JVM testleriyle doğrulanır
│   └── uno/                     Kart modeli, kural motoru (UnoEngine), olaylar, görünümler
│   └── net/                     Tel protokolü (NetMessage) ve JSON kodlayıcı
│   └── session/                HostSession (hakem) + ClientSession
│   └── game/                    Oyun kataloğu (yeni oyunlar buraya eklenir)
│
└── app/                        Android uygulaması (Jetpack Compose)
    └── net/                     Bluetooth RFCOMM ve LAN (TCP+NSD) taşımaları, SocketLink
    └── game/                    GameViewModel — taşıma + oturum + UI köprüsü
    └── ui/                      Compose ekranları ve kart çizimi
```

Oyun mantığının tamamı **`core`** modülündedir ve Android'e bağımlı değildir; bu
sayede hızlı JVM birim testleriyle doğrulanır (`core/src/test`). Android modülü
yalnızca taşıma (Bluetooth/Wi-Fi) ve arayüzden sorumludur.

## Derleme

### Android Studio ile (önerilen)
1. Projeyi Android Studio'da (Ladybug veya üstü) açın.
2. İlk açılışta Gradle senkronizasyonu Android Gradle Plugin ve SDK bileşenlerini
   indirir (internet gerekir).
3. Bir Android cihaz bağlayın (Bluetooth/Wi-Fi testleri için gerçek cihaz gerekir;
   emülatörde Bluetooth yoktur) ve **Run** deyin.

### Komut satırı ile
```bash
./gradlew :app:assembleDebug      # APK üretir: app/build/outputs/apk/debug/
./gradlew :core:test              # Kural motoru birim testleri
```
APK'yı yükleme: `./gradlew :app:installDebug` (cihaz bağlıyken).

Gereksinimler: JDK 17+, Android SDK Platform 35, Android Gradle Plugin 8.7.x
(Android Studio bunları otomatik kurar).

## Nasıl oynanır

En az iki telefona uygulamayı kurun. Hepsi **aynı Bluetooth menzilinde** veya
**aynı Wi-Fi ağında** olmalı.

**Sunucu (masayı kuran):**
1. Takma adını yaz → **Masa Kur** → Bluetooth ya da Wi-Fi/LAN seç.
2. Bluetooth seçtiysen "görünür ol" iznini onayla. Wi-Fi seçtiysen ekranda
   katılım adresi (IP) gösterilir.
3. Oyuncular katıldıkça lobide görünür. **Oyunu Başlat** (en az 2 oyuncu).

**Katılan:**
1. Takma adını yaz → **Masaya Katıl** → aynı taşımayı seç.
2. Listeden masayı seç (Wi-Fi'da otomatik bulunur; bulunmazsa sunucunun IP'sini
   elle gir). Bluetooth'ta önce cihazları **eşleştirmek** bağlantıyı kolaylaştırır.

Oyun sırasında: oynanabilir kartların sarı çerçeveyle vurgulanır, dokunarak
oynarsın; Joker'de renk seçersin. **Kart Çek**, **UNO!**, **Yakala!** ve **+4
itiraz** butonları duruma göre belirir.

## İzinler

- **Bluetooth**: Android 12+ (API 31) `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`,
  `BLUETOOTH_ADVERTISE`; Android 11 ve altında keşif için `ACCESS_FINE_LOCATION`.
- **Wi-Fi/LAN**: yalnızca normal izinler (`INTERNET`, Wi-Fi durumu, multicast) —
  çalışma zamanı izni istemez. NSD keşfi için multicast kilidi alınır.

## Yeni oyun ekleme

`core/game/GameRegistry.kt` içine yeni bir `GameInfo` ekleyip, o oyun için
`core` altında bir motor (UnoEngine benzeri) ve `app/ui` altında ekranlar
yazarak genişletebilirsiniz. Taşıma katmanı (Bluetooth/LAN), lobi ve tel
protokolü oyundan bağımsızdır ve yeniden kullanılabilir.

## Test durumu

`core` modülünün kural motoru ve tel protokolü JVM birim testleriyle
kapsanmıştır (deste bileşimi, eşleştirme, Skip/Reverse/+2, Joker ve +4 itiraz
akışı, UNO yakalama, el puanlaması, JSON round-trip). Android arayüz/taşıma
katmanı gerçek cihazlarda manuel test gerektirir.
