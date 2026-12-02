# APK Dosyasını GitHub'da Ücretsiz Derletmek

Android Studio kurmanıza gerek yok. Herhangi bir bilgisayar ve tarayıcı yeter;
derleme GitHub'ın sunucularında yapılır, APK'yı telefondan indirip kurarsınız.
Ücretsizdir (aylık 2000 dakika hak var, bu derleme ~5 dakika sürer).

---

## Adım adım

### 1. GitHub hesabı
github.com adresine girin. Hesabınız yoksa **Sign up** ile açın (ücretsiz).

### 2. Yeni depo oluştur
Sağ üstteki **+** → **New repository**
- **Repository name:** `okuma-arkadasim`
- **Public** ya da **Private** — ikisi de olur. *Public* seçerseniz APK'yı
  telefondan indirmek için GitHub'a giriş yapmanız gerekmez, daha kolaydır.
- **Create repository**

### 3. Proje dosyalarını yükle
Açılan sayfada **uploading an existing file** bağlantısına basın.

`OkumaArkadasim-android.zip`'i bilgisayarda açın (ayıklayın), sonra
**`OkumaArkadasim` klasörünün İÇİNE girin** ve içindeki her şeyi
(`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app` klasörü,
`gradle` klasörü, `.md` dosyaları) tarayıcı penceresine sürükleyin.

> **Önemli:** Dış klasörün kendisini değil, içindekileri yükleyin. Aksi hâlde
> dosyalar bir alt klasörde kalır ve derleme çalışmaz.

Alttaki **Commit changes** düğmesine basın.

### 4. Derleme tarifini ekle
`.github` klasörü nokta ile başladığı için Windows ve macOS'ta gizli olabilir,
sürükleyince gelmeyebilir. Bu yüzden onu GitHub'ın kendi arayüzünden eklemek
daha güvenli:

1. Depoda üstteki **Actions** sekmesine girin.
2. **set up a workflow yourself** bağlantısına basın.
3. Açılan metin kutusundaki her şeyi silin.
4. Projedeki **`github-actions-workflow.yml`** dosyasını Not Defteri ile açıp
   içeriğinin tamamını kopyalayın ve bu kutuya yapıştırın.
5. Dosya adını `build-apk.yml` yapın.
6. Sağ üstten **Commit changes** → **Commit changes**.

Bu commit ile derleme kendiliğinden başlar.

### 5. Derlemeyi izle
**Actions** sekmesinde **APK Oluştur** işini göreceksiniz.
- Sarı nokta: derleniyor (~5 dakika)
- Yeşil tik: bitti
- Kırmızı çarpı: hata var — işe tıklayıp **APK derle** adımını açın, hata
  mesajını bana gönderin, bakarım.

### 6. APK'yı telefona kur
Depo ana sayfasında sağ taraftaki **Releases** bölümünde
**Okuma Arkadasim - son APK** görünecek.

**Telefondan** o sayfayı açın:

```
github.com/KULLANICI-ADINIZ/okuma-arkadasim/releases
```

- **OkumaArkadasim.apk** dosyasına dokunun, inmesini bekleyin.
- Bildirimden dosyaya dokunun.
- *"Bu kaynaktan uygulama yüklemeye izin ver"* çıkarsa izin verin.
- Play Protect *"bilinmeyen geliştirici"* uyarısı verirse **Yine de yükle**.

Hepsi bu. Telefonun **Android 8.0 veya üstü** olması gerekiyor.

---

## Sonradan değişiklik yapmak

Depodaki bir dosyayı GitHub üzerinde düzenleyip commit ettiğinizde derleme
yeniden çalışır ve Releases'teki APK güncellenir. Telefona tekrar kurmanız yeter.

Elle başlatmak isterseniz: **Actions → APK Oluştur → Run workflow**.

## Bu APK hakkında

Debug imzasıyla imzalanmıştır; kendi telefonunuzda kurmak için yeterlidir ve
imza 30 yıl geçerlidir. Play Store'a yüklemek isterseniz kendi imza anahtarınızla
*release* derlemesi yapmanız gerekir — gerekirse onu da ayarlayabiliriz.
