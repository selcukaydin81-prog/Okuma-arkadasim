# Okuma Arkadaşım — Android Uygulaması

İlkokul çağındaki bir çocuğun sesli kitap dinlerken metni takip edebilmesi için
yapılmış Android uygulaması. Metin okunurken **o anda okunan kelime sarıyla
vurgulanır**, içinde bulunulan cümle hafif arka planla belirir, okunan kısım soluklaşır.

---

## 1. Uygulama ne yapıyor?

| Özellik | Açıklama |
|---|---|
| **🔊 Bilgisayar okusun** | Cihazın Türkçe konuşma motoru metni okur. Android'in `onRangeStart` API'si okunan kelimenin tam karakter konumunu bildirdiği için vurgulama sesle birebir eşleşir. |
| **👀 Ben dinlerken takip** | Ses çalmaz. Kelimeler ayarlanan hızda kendiliğinden ilerler. Çocuk sesi başka bir uygulamadan (ör. TRT Çocuk Kitaplık) dinlerken buradaki metni takip edebilir. |
| **Kelimeye dokunma** | Ekranda bir kelimeye dokununca okuma o kelimeden devam eder. |
| **Cümle ileri / geri** | ◀ ▶ düğmeleriyle aynı cümle tekrar dinlenebilir. Anlamadığı cümleyi tekrar ettirmek okuma akıcılığını geliştirir. |
| **Hız** | 0,50× – 1,40×. 3. sınıf için 0,80 – 0,90 iyi bir başlangıç. |
| **Yazı boyutu** | 20 – 46 sp. Satır aralığı okumayı kolaylaştıracak şekilde geniş tutulmuştur. |
| **Metin kaynağı** | Elle yazma, panodan yapıştırma, `.txt` dosyasından açma, ya da başka bir uygulamadan **Paylaş → Okuma Arkadaşım**. |
| **Hafıza** | En son okunan metin, hız, yazı boyutu ve mod kaydedilir; uygulama açıldığında kaldığı yerden devam eder. |
| **İnternet** | Gerekmez. Hiçbir izin istemez, hiçbir veri dışarı gitmez. |

Okuma sürerken ekran kapanmaz (`FLAG_KEEP_SCREEN_ON`), uygulama arka plana
alındığında okuma durur.

---

## 2. APK nasıl üretilir?

> Bilgisayarınıza Android Studio kurmak istemiyorsanız **APK-OLUSTURMA.md**
> dosyasına bakın: APK GitHub sunucularında ücretsiz derlenir, telefondan
> doğrudan indirip kurarsınız.

### Gereken
- **Android Studio** (Ladybug 2024.2 veya daha yenisi) — https://developer.android.com/studio
- İlk derlemede internet (Gradle ve kütüphaneler inilecek, ~1,5 GB)

### Adımlar
1. Android Studio'yu kurun ve açın.
2. **Open** → bu klasörü (`OkumaArkadasim`) seçin. Klasörün içinde
   `settings.gradle.kts` olmalı.
3. Studio "Gradle wrapper eksik / sync" diye sorarsa **onaylayın**; gerekli
   dosyaları kendisi indirir. Alt çubukta "Gradle sync finished" yazmasını bekleyin.
   (SDK eksikse Studio otomatik olarak Android 15 / SDK 35'i indirmeyi teklif eder,
   kabul edin.)
4. Telefonu USB ile bağlayıp **Geliştirici seçenekleri → USB hata ayıklama**'yı
   açın, sonra yeşil ▶ **Run** düğmesine basın. Uygulama telefona kurulur.

### Paylaşılabilir APK dosyası
Menüden **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
Dosya şurada oluşur:

```
app/build/outputs/apk/debug/app-debug.apk
```

Bu APK'yı telefona kopyalayıp açarak kurabilirsiniz (telefonda
"bilinmeyen kaynaklardan kuruluma izin ver" gerekir). Debug APK kendi kendine
imzalanmıştır; Play Store'a yüklemek isterseniz **Build → Generated Signed
Bundle / APK** ile kendi imza anahtarınızı oluşturmanız gerekir.

### Komut satırından (Studio olmadan)
Android SDK ve JDK 17+ kuruluysa:

```bash
# wrapper yoksa bir kez:
gradle wrapper --gradle-version 8.9

./gradlew assembleDebug
```

---

## 3. Türkçe ses kurulumu

Uygulama açılışta Türkçe ses arar, bulamazsa sizi uyarıp ses yükleme ekranına
yönlendirir. Elle kurmak için:

**Ayarlar → Erişilebilirlik → Metin okuma çıkışı** (ya da *Ayarlar → Diller
ve giriş → Metin okuma*)
→ Motor olarak **Google Metinden Konuşmaya**'yı seçin
→ **Dil yükle** → **Türkçe**

Daha doğal bir ses isterseniz Play Store'dan **Google Speech Services**'i
güncelleyin. Cihazda hiç Türkçe ses yoksa **👀 Ben dinlerken takip** modu her
koşulda çalışır.

---

## 4. Dosya düzeni

```
OkumaArkadasim/
├── settings.gradle.kts, build.gradle.kts, gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/okumaarkadasim/
        │   ├── MainActivity.kt   — arayüz, konuşma motoru, vurgulama
        │   └── TextModel.kt      — kelime/cümle ayırma + örnek hikâye
        └── res/
            ├── layout/activity_main.xml
            ├── values/{strings,colors,themes}.xml
            ├── drawable/ic_launcher_foreground.xml
            └── mipmap-anydpi-v26/ic_launcher*.xml
```

**Vurgulamanın çalışma mantığı** (`MainActivity.kt`):
metin cümlelere bölünür, her cümle `TextToSpeech.speak()` ile ayrı ayrı okunur.
Motor `onRangeStart(utteranceId, start, end, frame)` ile okuduğu kelimenin
konumunu bildirir; bu konum cümlenin metindeki ofsetiyle toplanıp ikili arama ile
kelime indeksine çevrilir, ardından `BackgroundColorSpan` o kelimeye taşınır.
Motor kelime konumu bildirmezse (eski veya basit motorlar) 600 ms sonra
zamanlayıcıyla vurgulamaya geçilir — kelime uzunluğuna ve noktalama işaretine
göre süre ayarlanır.

---

## 5. Değiştirmek isteyebileceğiniz yerler

| Ne | Nerede |
|---|---|
| Vurgu renkleri | `res/values/colors.xml` → `hl_word`, `hl_sentence`, `read_dim` |
| Örnek hikâye | `TextModel.kt` → `SAMPLE` |
| Uygulama adı | `res/values/strings.xml` → `app_name` |
| Simge | `res/drawable/ic_launcher_foreground.xml` |
| Takip modu hızı | `MainActivity.kt` → `followWpm()` (şu an 130 kelime/dk × hız) |
| En düşük Android sürümü | `app/build.gradle.kts` → `minSdk` (26 = Android 8.0; `onRangeStart` bunu gerektirir) |

---

## 6. Telif konusunda not

Uygulama **metin içermez** — kitapları siz veriyorsunuz. TRT Çocuk Kitaplık gibi
uygulamalardaki kitaplar yayınevlerine aittir ve başka bir uygulamaya
aktarılamaz. Çocuğun kendi kitaplarını, okul metinlerini, kendi yazdığı
hikâyeleri ya da telifi düşmüş eserleri kullanabilirsiniz. Basılı bir sayfayı
Google Lens ile tarayıp metni panodan yapıştırmak en pratik yol.
