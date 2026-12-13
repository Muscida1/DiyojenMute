# DiyojenMute 1.3.4

Paper ve Folia **1.21.11** için sebep ve kategori tabanlı susturma ve uyarı sistemi. Ceza tekrarlandıkça süre artar, oyuncu bir süre ceza almazsa geçmişi yavaş yavaş silinir. Uyarılar oyuncunun ekranında gösterilir, aynı sebepten sınır dolunca otomatik susturma uygulanır.

## Kurulum

> **İndirme:** Derlenmiş jar dosyası [Releases](../../releases/latest) sayfasındadır.

1. `DiyojenMute-1.3.4.jar` dosyasını `plugins/` klasörüne koyun ve sunucuyu başlatın.
2. `plugins/DiyojenMute/` içinde üç ayar dosyası oluşur:
   - `config.yml`: genel ayarlar, uyarı sistemi ayarları, `/msustur` rütbe sınırları, mesajlar ve veritabanı
   - `sebepler.yml`: ceza kategorileri ve sebepler (sunucunun mevcut ceza tablosu hazır yüklüdür)
   - `uyarilar.yml`: `/uyar` sebepleri ve kaçıncı uyarıda hangi mute'un atılacağı
3. İzinleri rütbelere verin (aşağıdaki tablo). Değişikliklerden sonra `/cezasistemi yenile` yazın.

Ek bir eklenti gerekmez. Paper'ın içinde gelen SQLite kullanılır. Birden fazla sunucu aynı geçmişi paylaşacaksa `config.yml` dosyasında MySQL seçilebilir.

## MiniMessage biçimlendirmesi

`config.yml` içindeki sohbet mesajları ve ekran başlıkları MiniMessage kullanır. `<onek>` ayarlanan öneki, `<oyuncu>` ise ilgili oyuncunun adını ekler. Eski ayar dosyalarındaki `&c`, `&#ff0000` ve `{oyuncu}` yazımları okunurken otomatik çevrilir.

```yaml
mesajlar:
  onek: "<gradient:red:gold>[Ceza]</gradient> "
  kullanim-sustur: "<onek><gray>Kullanım: <white>/sustur \\<oyuncu> \\<sebep> [not]"
```

Çift tırnaklı YAML metninde gerçek bir `<` karakteri göstermek için `\\<` yazın. YAML bu diziyi MiniMessage'a `\<` olarak iletir.

`sebepler.yml` içindeki kategori ve sebep `isim` alanları ile `uyarilar.yml` içindeki `isim` ve `mesaj` alanları da MiniMessage kullanabilir. Örneğin `isim: "<red>Küfür"` oyunda kırmızı görünür ve komutta `küfür` olarak aranabilir. `mesaj: "<bold>Kurallara uy."` uyarı açıklamasını kalın gösterir. Oyuncu adları ve ceza komutlarına yazılan notlar düz metin olarak gösterilir.

## Komutlar

| Komut | Ne yapar |
|---|---|
| `/sustur <oyuncu> <sebep> [not]` | Sebebin süresine göre susturur. Tekrar varsa süreyi kendisi hesaplar. Yalnızca `/sustur` yazmak sebep listesini gösterir. |
| `/msustur <oyuncu> <süre> [sebep]` | İstenen süre kadar susturur (örnek: `30dk`, `2sa`, `1g`, `1sa30dk`, `sinirsiz`). Süre rütbe sınırını aşamaz. Tekrar hesabına girmez. |
| `/susturkaldir <oyuncu> [not]` | Aktif susturmayı kaldırır. |
| `/uyar <oyuncu> <sebep> [not]` | Oyuncuyu uyarır, ekranında uyarı çıkar. Aynı sebepten sınır dolunca otomatik susturur. Yalnızca `/uyar` yazmak uyarı sebeplerini listeler. |
| `/uyarikaldir <oyuncu> [sebep]` | Oyuncunun sayılan uyarılarını kaldırır (sebep yazılırsa yalnızca o sebebin). |
| `/cezagecmisi <oyuncu> [sayfa]` | Ceza ve uyarı kayıtlarını numaralarıyla listeler. Kategori hafızasını ve uyarı sayaçlarını (ör. `Küfür: 1/2`) da gösterir. |
| `/cezasistemi ...` | Oyun içinden kategori, mute sebebi ve uyarı sebebi yönetimi (yalnızca admin, aşağıya bakın). |

Sebep yazarken Türkçe karakter ve büyük/küçük harf önemli değildir: `Küfür`, `kufur` ve `KUFUR` aynı sebebi bulur. Takma adlar da kabul edilir (örnek: `flood` → spam). Tab tuşu sebepleri tamamlar ve yalnızca yetkilinin kullanabildiği sebepleri gösterir.

İngilizce kısayollar: `/mute`, `/tempmute`, `/unmute`, `/mutehistory`, `/warn`, `/unwarn`, `/cs`.

## İzinler (rütbelere atama)

İzinler LuckPerms gibi bir izin eklentisiyle rütbelere verilir. Örneğin `/lp group rehber permission set diyojenmute.sustur`.

| İzin | Önerilen rütbe | Açıklama |
|---|---|---|
| `diyojenmute.sustur` | Rehber+ | `/sustur` |
| `diyojenmute.uyar` | Rehber+ | `/uyar` |
| `diyojenmute.gecmis` | Rehber+ | `/cezagecmisi` |
| `diyojenmute.bildirim` | Rehber+ | Atılan cezaların bildirimini görür |
| `diyojenmute.msustur` | Asistan+ | `/msustur` |
| `diyojenmute.kaldir` | Asistan+ | `/susturkaldir` |
| `diyojenmute.uyarikaldir` | Asistan+ | `/uyarikaldir` |
| `diyojenmute.msustur.limit.asistan` | Asistan | `/msustur` en fazla 1 gün |
| `diyojenmute.msustur.limit.moderator` | Moderatör | `/msustur` en fazla 7 gün |
| `diyojenmute.msustur.limit.admin` | Admin | `/msustur` sınırsız |
| `diyojenmute.admin` | Admin | `/cezasistemi`: sebep/kategori/uyarı ekleme-düzenleme, yenileme, kayıt silme |
| `diyojenmute.muaf` | Yetkililer | Susturulamaz ve uyarılamaz |

- **Rütbe sınırları** `config.yml > msustur-limitleri` bölümündedir. Yeni bir satır eklenerek yeni rütbe tanımlanabilir (örnek: `kidemli-rehber: 3g` satırı `diyojenmute.msustur.limit.kidemli-rehber` iznini oluşturur). Yetkilinin sahip olduğu en yüksek sınır geçerlidir.
- **Sebebe özel yetki:** Bir sebebi yalnızca belirli rütbeler kullansın isteniyorsa sebebe `yetki: diyojenmute.sebep.agir` yazılır ve bu izin o rütbelere verilir.
- Hiçbir izin varsayılan olarak oyunculara açık değildir. OP'ler hepsine sahiptir.

## Bir suça tek ceza

Birden fazla yetkili aynı olaya aynı anda müdahale ettiğinde oyuncu iki ceza almasın diye:

- **Susturulmuş oyuncuya yeni ceza atılmaz.** `/sustur`, `/msustur` ve `/uyar` "bu oyuncu zaten susturulmuş, yeni ceza uygulanmadı" mesajıyla reddedilir. Mesajda kalan süre, cezanın sebebi ve cezayı kimin verdiği de yazar.
- **İlk işlem geçerlidir.** Bir oyuncuya uyarı ya da mute uygulandıktan sonra 30 saniye boyunca hiçbir yetkili ona yeni uyarı/mute uygulayamaz. Deneyen yetkili, oyuncunun kaç saniye önce kim tarafından işlem gördüğünü görür. Örneğin bir rehber uyarırken diğeri aynı olaya mute atamaz. Aynı anda yazılan komutlardan yalnızca ilki geçer.
- **Düzeltme:** `/susturkaldir` ve `/uyarikaldir` kilidi kaldırır, hatalı bir işlem hemen düzeltilebilir. Reddedilen bir girişim kilidi almaz.

Ayarlar (`config.yml > genel`): `aktif-susturmada: engelle` (varsayılan) ve `islem-bekleme-suresi: 30sn` (`yok` = kapalı). Eski davranış (yeni cezanın mevcut cezanın sonuna eklenmesi) istenirse `aktif-susturmada: uzat` yazılabilir.

## Uyarı sistemi

Yeni bir oyuncunun kuralları bilmeden yaptığı ilk hatada hemen saatlerce susturulmaması için.

**Nasıl işler**
1. Yetkili `/uyar Ali küfür` yazar.
2. Ali'nin ekranının ortasında büyük bir uyarı başlığı çıkar ve bir ses çalar. Sohbette kimin uyardığı, kuralın açıklaması ve kaçıncı uyarı olduğu yazar (ör. `1/2`). Bir sonraki uyarıda ne kadar susturulacağı da söylenir.
3. Ali aynı sebepten tekrar uyarılır ve `mute-icin-uyari` sınırına ulaşırsa (varsayılan 2) bağlı mute sebebi otomatik uygulanır. Ekranda "SUSTURULDUN" çıkar. Süre mute sisteminin kurallarıyla hesaplanır, yani daha önce küfürden susturulmuşsa süre artar.
4. Susturmadan sonra o sebebin uyarı sayımı sıfırdan başlar.

**Kurallar**
- **Sebepler ayrı sayılır:** Bir küfür ve bir hakaret uyarısı toplanıp mute'a dönüşmez.
- **30 saniye kilit:** Bir oyuncu uyarıldıktan sonra 30 saniye içinde hiçbir yetkili ona yeni uyarı veya mute uygulayamaz (yukarıdaki "Bir suça tek ceza" bölümü).
- **Unutma:** 7 günden eski uyarılar sayılmaz (`uyari-sistemi.unutma-suresi`).
- **Çevrimdışı oyuncu:** Oyundan çıkmış bir oyuncu da uyarılabilir. Sunucuya girdiğinde "Sen yokken X uyarı aldın" listesi ve uyarı ekranı gösterilir.
- **Bağlantı:** `/uyar spam` ile uyarılan oyuncuya sonradan `/sustur spam` atılırsa "önce uyarı" adımı atlanır, doğrudan susturulur.

**Yeni oyuncu koruması:** Oynama süresi 3 saatin altındaki bir oyuncuya `/sustur` atıldığında ilk seferde susturulmaz, uyarılır. Ekranda uyarı çıkar, yetkiliye de neden susturulmadığı yazılır. Aynı sebebi tekrar ederse normal şekilde susturulur. Ağır sebeplerde (dini/milli değerler, ırkçılık, cinsel kimlik, ailevi küfür) bu koruma uygulanmaz. Hepsi `config.yml > uyari-sistemi > yeni-oyuncu-korumasi` bölümünden açılıp kapatılabilir ve değiştirilebilir.

**Varsayılan uyarı sebepleri (`uyarilar.yml`)**

| Uyarı (komutta) | Kaçıncı uyarıda mute | Uygulanan mute |
|---|---|---|
| `kufur` | 2 | Küfür (4 saat) |
| `sansurlu-kufur` | 2 | Sansürlü Küfür (3 saat) |
| `hakaret` | 2 | Hakaret (2 saat) |
| `cinsellik` | 2 | Cinsellik (2 saat) |
| `ailevi-deger` | 2 | Ailevi Değerleri Katmak (12 saat) |
| `spam` (`flood`) | 2 | Spam (10 dakika) |
| `buyuk-harf` (`caps`) | 3 | Spam (10 dakika) |
| `tartisma` | 2 | Tartışma (2 saat) |
| `siyaset` | 2 | Siyaset (1 saat) |

Parantez içindeki süreler ilk seferki sürelerdir, tekrar ettikçe artar. `mute-sebebi: yok` yazılan bir sebep hiç susturmaz, yalnızca uyarır.

**Ayarlanabilenler (`config.yml > uyari-sistemi`):** bekleme süresi, unutma süresi, uyarı ekranı ve otomatik mute ekranının başlığı, alt başlığı, ekranda kalma süresi ve sesi (`ses: yok` sesi kapatır), yeni oyuncu koruması (açık/kapalı, oynama süresi, hariç sebepler). Bütün mesajlar `mesajlar` bölümündedir.

## Süre nasıl hesaplanır

**1. Temel süre.** `/sustur Muscida1 Hakaret` komutu `sebepler.yml` dosyasında hakaret için yazan süreyi (2 saat) uygular.

**2. Tekrar.** Her kategorinin bir **hafızası** vardır. Oyuncu o kategoriden yeni bir ceza aldığında, hafızadaki her eski ceza süreyi sebebin `tekrar` kuralına göre artırır:
- `tekrar: x2` → 2 saat, 4 saat, 8 saat …
- `tekrar: +1sa` → 2 saat, 3 saat, 4 saat …
- `maksimum: 3g` → süre ne kadar artarsa artsın 3 günü geçmez

**3. Kategori (ör. Saygı: küfür, hakaret, cinsellik…).** Hafızada aynı kategoriden *başka* bir sebep de varsa o da ihlal sayılır. Ne kadar sayılacağını `farkli-sebep-etkisi` belirler:
- `1`: aynı sebep gibi. Küfür cezası almış biri hakaret ederse hakaret 2 saat değil 4 saat olur.
- `0.5`: yarım ihlal sayılır.
- `0`: farklı sebepler birbirini etkilemez.

Farklı kategoriler birbirini etkilemez. Örneğin Saygı cezaları Siyaset süresini değiştirmez.

**4. Yavaş yavaş unutma.** Son susturma bittikten sonra oyuncu `unutma-suresi` boyunca (varsayılan 7 gün, kategori başına değiştirilebilir) o kategoriden ceza almazsa hafızadaki **en eski** ceza silinir. Temiz geçen her hafta bir ceza daha silinir:

> 3 ceza → 1 hafta temiz → 2 ceza → 1 hafta daha → 1 ceza → 1 hafta daha → temiz sayfa

Kayıtlar veritabanından silinmez. `/cezagecmisi` her zaman tam geçmişi gösterir. Unutma yalnızca süre hesabını etkiler.

**5. Önce uyarı.** `once-uyari: true` olan sebeplerde (Spam, Tartışma) ilk `/sustur` yalnızca uyarı verir. Oyuncu devam ederse temel süre uygulanır, sonra da tekrar kuralı. Spam örneği: uyarı → 10 dk → 30 dk → 90 dk. Uyarı da `unutma-suresi` dolunca geçersiz olur.

**Zaten susturulmuş oyuncu:** Varsayılan olarak (`aktif-susturmada: engelle`) yeni ceza reddedilir. `uzat` ayarında yeni ceza mevcut cezanın sonuna eklenir.

## Oyun içinden sebep, kategori ve uyarı yönetimi (yalnızca admin)

```
/cezasistemi kategori ekle <anahtar> <isim...>
/cezasistemi kategori ayarla <anahtar> <isim|unutma-suresi|farkli-sebep-etkisi> <değer>
/cezasistemi kategori sil <anahtar>                 (yalnızca boş kategori silinir)

/cezasistemi sebep ekle <kategori> <anahtar> <süre> <isim...>
/cezasistemi sebep ayarla <anahtar> <alan> <değer>
     alanlar: isim, sure, tekrar, maksimum, once-uyari, yetki, takma-adlar, kategori
/cezasistemi sebep sil <anahtar>

/cezasistemi uyari ekle <anahtar> <mute-sebebi|yok> <isim...>
/cezasistemi uyari ayarla <anahtar> <alan> <değer>
     alanlar: isim, mute-sebebi, mute-icin-uyari, mesaj, takma-adlar, yetki
/cezasistemi uyari sil <anahtar>

/cezasistemi kayitsil <id>      Hatalı atılmış bir cezayı/uyarıyı tamamen siler (id: /cezagecmisi'ndeki #numara)
/cezasistemi yenile             Ayar dosyalarını yeniden okur
```

Örnek: yeni bir "Reklam" kategorisi ve sebebi oluşturma:

```
/cezasistemi kategori ekle reklam Reklam
/cezasistemi sebep ekle reklam sunucu-reklami 6sa Sunucu Reklamı
/cezasistemi sebep ayarla sunucu-reklami tekrar x2
/cezasistemi sebep ayarla sunucu-reklami maksimum 7g
/cezasistemi sebep ayarla sunucu-reklami takma-adlar reklam, ip
```

Örnek: reklam için mute'suz bir uyarı ve küfür uyarısını 3'e çıkarma:

```
/cezasistemi uyari ekle reklam yok Reklam Yapmak
/cezasistemi uyari ayarla reklam mesaj Başka sunucuların reklamını yapmak yasaktır.
/cezasistemi uyari ayarla kufur mute-icin-uyari 3
```

Komutlar `sebepler.yml` / `uyarilar.yml` dosyasına yazar ve ayarları anında yeniler. Dosya elle de düzenlenebilir. Bir sebep silinse veya başka kategoriye taşınsa bile eski kayıtlar geçmişte kalır. Taşınan bir sebebin eski cezaları yeni kategorinin hafızasına sayılır.

## Susturulmuş oyuncu

Oyuncuya giden susturma mesajı, sohbetin kendi arka planında altı satır olarak görünür.

```text
──────────────────────────────────
Susturuldunuz!
Susturan: Siinuy
Sebep: İstek
Kalan Süre: 60 saniye
──────────────────────────────────
```

Çizgiler koyu gri, başlık ve etiketler beyaz, değerler yeşildir. Engellenen sohbet ve komut denemeleri aynı oyuncu başına bekleme süresini kullanır. `genel.susturulmus-mesaj-bekleme` varsayılan olarak `3sn` değerindedir ve `yok` ile kapatılır.

- Sohbete yazamaz. Hem Paper'ın yeni sohbet olayı hem de eski olay engellenir, böylece EssentialsChat ve LPC gibi sohbet eklentileri de atlatamaz.
- `config.yml > engellenen-komutlar` listesindeki komutları (`msg`, `r`, `tell`, `mail` …) kullanamaz.
- Yazmaya çalışınca ve sunucuya girince kalan süreyi görür.

### Sohbet duyurusu

`genel.herkese-duyur` varsayılan olarak `true` değerindedir. `/sustur`, `/msustur` ve uyarıdan gelen otomatik susturmalar sohbette duyurulur. Susturulan oyuncu kendi çerçeveli mesajını, bildirim izni olan yetkililer ise yetkili bildirimini alır. Genel duyuruyu kapatmak için `genel.herkese-duyur: false` ayarlanabilir.

`mesajlar.duyuru-sustur` şablonunda `<oyuncu>`, `<sebep>`, `<sure>` ve `<yetkili>` kullanılabilir.

## Varsayılan ceza tablosu (sebepler.yml)

| Kategori | Sebep (komutta) | Süre | Tekrar | Maksimum |
|---|---|---|---|---|
| Sohbet Düzeni (etki 0.5) | `spam` | Uyarı → 10 dk | x3 | 1 gün |
| | `tartisma` | Uyarı → 2 saat | x2 | 2 gün |
| Saygı (etki 1) | `hakaret` | 2 saat | x2 | 3 gün |
| | `kufur` | 4 saat | x2 | 3 gün |
| | `sansurlu-kufur` | 3 saat | x2 | 3 gün |
| | `cinsellik` | 2 saat | x2 | 3 gün |
| Hassas İhlaller (etki 1) | `ailevi-kufur` | 24 saat | x2 | 30 gün |
| | `ailevi-deger` | 12 saat | x2 | 30 gün |
| | `irkcilik` | 24 saat | x2 | 30 gün |
| | `cinsel-kimlik` | 24 saat | x2 | 30 gün |
| | `siyaset` | 1 saat | x2 | 7 gün |
| Dini ve Milli Değerler | `dini-degerler` | Sınırsız | – | – |
| | `milli-degerler` | Sınırsız | – | – |

Spam (x3) ve Tartışma (x2) dışındaki tekrar oranları ve maksimumlar mevcut kurallarda yazmadığı için başlangıç değeri olarak konmuştur. Yönetim ekibi bunları dosyadan veya `/cezasistemi sebep ayarla` komutuyla değiştirebilir.

## Teknik notlar

- **Folia:** `folia-supported: true`. Bukkit'in genel zamanlayıcısı hiç kullanılmaz; uyarı ekranı (başlık ve ses) oyuncunun kendi zamanlayıcısıyla (Folia'nın EntityScheduler'ı) gönderilir. Veritabanı işleri tek bir arka plan iş parçacığında sırayla yapılır. Çevrimiçi oyuncuların geçmişi bellekte tutulduğu için sohbet kontrolü veritabanına gitmez. Susturmanın bitişi ayrıca bir görev gerektirmez, her mesajda zamana bakılır.
- **Çevrimdışı oyuncu** da susturulabilir (sunucuya en az bir kez girmiş olmalı).
- **Hata toleransı:** `sebepler.yml` içindeki hatalı bir satır konsola uyarı yazar ve yalnızca o sebep atlanır. Diğer sebepler çalışmaya devam eder.
- **`MONITOR` önceliği.** `ChatGuard` bu önceliği giriş öncesi ve çıkış olaylarında kullanır. Giriş sonucunu okuyup yalnızca izin verilen oyuncuların ceza kayıtlarını yükler. Çıkışta oyuncunun önbelleğini temizler. Her iki dinleyici de olay nesnesine dokunmadan çalışır.

### Paket yapısı ve derleme

Giriş sınıfı `tr.com.diyojennw.mute.DiyojenMute` ve alt paketleri `src/main/java/tr/com/diyojennw/mute/` dizinindedir.

| Paket | Sorumluluk |
|---|---|
| `command` | `AdminCommand` yönetim komutlarını `CategoryEditor`, `ReasonEditor` ve `WarningEditor` sınıflarına yönlendirir. `AdminEdits` dosya kaydetmeyi ve ayar yenilemeyi yürütür. |
| `config` | `SettingsReader` YAML ayarlarını okur ve doğrular. `Settings` salt okunur ayarları sunar. `Messages` MiniMessage ve eski biçimleri işler. |
| `listener` | Sohbet, komut, giriş ve çıkış olayları |
| `model` | Ceza, sebep, kategori ve tekrar kuralları |
| `service` | `Punisher` ceza işlemlerini `MuteActions` ve `WarningActions` ile yürütür. `PunishmentNotifications` bildirimleri, `ScreenPresenter` ekran ve sesi gönderir. `PenaltyCalculator` süreyi hesaplar, `ActionLock` eşzamanlı işlemleri sınırlar. |
| `storage` | `Storage` SQLite/MySQL şemasını ve sorgularını yönetir. `MuteService` veritabanı işlerini tek iş parçacığında yürütür ve oyuncu önbelleğini tutar. |
| `util` | Süre ve metin yardımcıları |

Java 21 ile `mvn package` komutu `target/DiyojenMute-1.3.4.jar` dosyasını üretir. `src/main/resources/` altındaki dört YAML dosyası JAR'a eklenir.

## Testler

### Otomatik testler

**271 otomatik testin tamamı geçti.** Testler `test/java/tr/com/diyojennw/mute/` altında, sonuçlar [test raporunda](test/test-raporu.md) yer alır.

| Bölüm | Test | Kapsam |
|---|---|---|
| 1–6. Temel mantık | 92 | Süre/metin, tekrar kuralı, ayar okuma, MiniMessage, süre hesabı, SQLite, veri servisi |
| 7–12. Mute komutları | 82 | Açılış, `/sustur`, `/msustur`, `/susturkaldir`, `/cezagecmisi`, sohbet engeli, `/cezasistemi` |
| 13. Uyarı ayarları | 7 | `uyarilar.yml`, ekran ayarları, hatalı bağlantılar |
| 14. `/uyar` | 16 | Mesajlar, ekran ve ses, Folia zamanlayıcısı, 30 sn kilit, aynı anda 10 yetkili |
| 15. Sayım ve otomatik mute | 18 | 2. uyarıda mute, eşik 3, tekrar ve kategori artışı, sayım sıfırlama, unutma, `/uyarikaldir` |
| 16. Çevrimdışı ve ekran | 8 | Girişte gösterme, görüldü işareti, özel ekran yazısı ve sesi, açıklamasız alt başlık |
| 17. Yeni oyuncu koruması | 7 | Oynama süresi, hariç sebepler, kapatma, çevrimdışı oyuncu |
| 18. `/cezasistemi uyari` | 12 | Ekleme, ayarlama, silme, bağlı mute sebebinin silinmesi |
| 19. Veritabanı geçişi | 3 | 1.0.0 veritabanının 1.1.0'a sorunsuz yükseltilmesi |
| 20. Bir suça tek ceza | 16 | Susturulmuş oyuncuya ceza/uyarı yok, işlem kilidi, aynı anda 10 yetkili (kilit açık ve kapalı), çevrimdışı oyuncu, kilidin geri verilmesi |
| 21. Config metinleri | 5 | Renk ve biçim, düz metin notlar, sebep arama ve tamamlama, veritabanı ve günlük |

### Gerçek sunucu denemesi

1.1.0 ve 1.2.0, gerçek **Paper 1.21.11 (build 132)** sunucusunda denendi. Sunucuya bir test botu (mineflayer) oyuncu olarak girdi, yetkili komutları sunucu konsolundan gönderildi. Altı çalıştırmada eklentiden gelen hata sayısı sıfır, açılış ve kapanış temiz. Senaryolar `test/gercek-sunucu/` klasöründedir.

Doğrulananlar:
- **Açılış ve veritabanı:** Eklenti açıldı. 1.0.0 ile oluşmuş gerçek bir veritabanı yükseltildi; eski 4 kayıt korundu ve `/cezagecmisi` ile göründü.
- **Uyarı:** Oyuncunun ekranına uyarı başlığı, açıklamalı alt başlık ve ses ulaştı. 30 saniye kilidi ikinci uyarıyı engelledi.
- **Bir suça tek ceza (1.2.0):** Aynı anda gönderilen iki ceza komutundan yalnızca ilki uygulandı, oyuncu tek bir "Susturuldun" mesajı aldı. Susturulmuş oyuncuya atılan `/sustur`, `/msustur` ve `/uyar` "zaten susturulmuş" diye reddedildi. `/susturkaldir` sonrası düzeltme cezası hemen uygulanabildi.
- **Otomatik mute:** 2. küfür uyarısında 4 saat mute atıldı; "SUSTURULDUN" ekranı ve örs sesi geldi.
- **Engelleme:** Susturulmuş oyuncunun sohbeti ve `/msg` komutu engellendi. `/susturkaldir` sonrası oyuncu tekrar yazabildi.
- **Yeni oyuncu koruması:** Gerçek oynama süresi okundu ve `/sustur` yerine uyarı verildi.
- **Çevrimdışı uyarı:** Oyuncu girince "Sen yokken 2 uyarı aldın" listesi ve ekran gösterildi. Bir sonraki girişte tekrarlanmadı.
- **Oyun içi düzenleme:** `/cezasistemi` değişiklikleri dosyaya yazdı ve hemen geçerli oldu. `sebepler.yml` ve `uyarilar.yml` içindeki açıklama satırlarının hepsi korundu.

Denenmeyen: Folia sunucusu (eklenti Folia kurallarına göre yazıldı ama Folia'da çalıştırılmadı) ve MySQL bağlantısı.

Testleri Java 21 ve Bash ile proje kökünden çalıştırın. Bağımlılık JAR'larını tek bir dizinde toplayıp dizinin mutlak yolunu verin.

```bash
bash test/testleri-calistir.sh /yol/jar-klasoru
```

Gerekli JAR'lar `sqlite-jdbc` 3.49.1.0, Adventure 4.26.1 (`adventure-api`, `adventure-key`, `adventure-text-minimessage`, `adventure-text-serializer-plain`, `adventure-text-serializer-commons`), `examination-api` ve `examination-string` 1.3.0 ile `option` 1.1.0. Paper 1.21.11 ilk çalıştırmada bu dosyaları `libraries/` altına indirir.

Testler sunucu gerektirmez. `test/fakes/` klasöründeki Paper sınıflarının test sürümleriyle eklenti gerçekten açılır ve komutlar, sohbet olayları ve SQLite veritabanı üzerinden uçtan uca çalıştırılır. Bu testler gerçek Paper/Folia sunucusundaki denemenin yerini tutmaz, ama mantık ve akış hatalarını sunucuya gelmeden yakalar. Testlerin bulduğu bir hata (kalan sürenin "1 saat 59 dakika" diye aşağı yuvarlanması) düzeltildi.
