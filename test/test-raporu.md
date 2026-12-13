# DiyojenMute test raporu

Tarih: 13.12.2026 15:58

Sonuç: **268 test, 268 geçti, 0 başarısız**

## 1. Süre ve metin işleme (Text)

| No | Test | Sonuç |
|---|---|---|
| T001 | '1sa30dk' = 90 dakika | ✅ |
| T002 | İngilizce kısaltmalar: 10m, 2h, 3d, 1w | ✅ |
| T003 | Türkçe uzun yazım ve büyük harf: '1GÜN', '2 saat' | ✅ |
| T004 | Sınırsız yazımları: sinirsiz, Sınırsız, kalici, -1 | ✅ |
| T005 | Geçersiz süreler null döner: abc, 1sa30, 0dk, 5x, boş, null | ✅ |
| T006 | Biçimlendirme: 2 saat 30 dakika | ✅ |
| T007 | Biçimlendirme: 1 gün 3 saat | ✅ |
| T008 | Biçimlendirme: saniye yalnızca kısa sürelerde görünür | ✅ |
| T009 | Kalan süre yukarı yuvarlanır (5sa 59dk 59.99sn → 6 saat) | ✅ |
| T010 | Biçimlendirme: sınırsız | ✅ |
| T011 | Türkçe karakter sadeleştirme: 'ÇĞIİÖŞÜ çğıiöşü'  | ✅ |
| T012 | compact / key dönüşümleri | ✅ |
| T013 | Eski renk kodu → MiniMessage: &a → <green>, bilinmeyen &z olduğu gibi kalır | ✅ |
| T014 | Eski HEX renk: &#FF0000 → <#ff0000> | ✅ |
| T015 | Kalın sonrası renk değişince biçim sıfırlanır (eski davranış) | ✅ |
| T016 | Eski {yer_tutucu} → <yer_tutucu> | ✅ |
| T017 | MiniMessage metnine dokunulmaz | ✅ |
| T018 | MiniMessage → düz metin | ✅ |

## 2. Tekrar kuralı (x2, +1sa, yok)

| No | Test | Sonuç |
|---|---|---|
| T019 | x3: 10dk, 2 tekrar → 90dk | ✅ |
| T020 | +1sa: 2sa, 2 tekrar → 4sa | ✅ |
| T021 | yok / boş / 0: süre artmaz | ✅ |
| T022 | Ondalık çarpan: x1.5 ve x1,5 | ✅ |
| T023 | Yarım tekrar: x2 ile 0.5 tekrar = √2 kat | ✅ |
| T024 | Geçersiz kurallar null: x0.5, xabc, +abc, abc, 2x | ✅ |
| T025 | Açıklama metinleri: x3, +1 saat, yok | ✅ |

## 3. Ayar dosyalarını okuma (Settings)

| No | Test | Sonuç |
|---|---|---|
| T026 | Varsayılan dosyalar hatasız yüklenir | ✅ |
| T027 | 4 kategori, 13 sebep, dosyadaki sırayla | ✅ |
| T028 | Spam sebebinin tüm alanları doğru okunur | ✅ |
| T029 | Dini/Milli değerler sınırsız | ✅ |
| T030 | Kategori ayarları: farklı sebep etkisi ve unutma süresi | ✅ |
| T031 | Sebep adla, Türkçe karakterle, takma adla bulunur | ✅ |
| T032 | Genel ayarlar: engellenen komutlar, engelle modu, 30 sn işlem kilidi, sayfa boyutu | ✅ |
| T033 | Kategoriye özel unutma süresi genel değeri ezer | ✅ |
| T034 | unutma-suresi: sinirsiz → hiç unutmaz (0) | ✅ |
| T035 | Hatalı süreli sebep atlanır, diğerleri çalışır, uyarı yazılır | ✅ |
| T036 | Hatalı tekrar kuralı → artış kapatılır + uyarı | ✅ |
| T037 | Başka kategoride aynı anahtar → ikinci sebep atlanır | ✅ |
| T038 | Takma ad çakışması uyarı olarak bildirilir | ✅ |
| T039 | 'kategoriler' bölümü yoksa hata bildirilir | ✅ |
| T040 | Mesaj: önek, renk ve yer tutucular | ✅ |
| T041 | Yer tutucu değeri MiniMessage olarak işlenmez (not içine <red> yazılsa bozulmaz) | ✅ |
| T042 | Eksik mesaj anahtarı çökmez, uyarı metni döner | ✅ |
| T043 | Çok satırlı mesaj satır satır gönderilir | ✅ |
| T044 | /msustur sınırları: konsol, varsayılan, moderatör, admin | ✅ |
| T045 | Yeni rütbe sınırı config'den eklenebilir (kidemli-rehber: 3g) | ✅ |
| T046 | 'varsayilan' satırı yoksa sınır yok | ✅ |

## 4. Ceza süresi hesabı (PenaltyCalculator)

| No | Test | Sonuç |
|---|---|---|
| T047 | Admin örneği: ilk hakaret = 2 saat | ✅ |
| T048 | 1 hafta içinde 2. hakaret = 4 saat (x2) | ✅ |
| T049 | Küfürden sonra hakaret = 2sa + ekstra = 4 saat (Saygı kategorisi) | ✅ |
| T050 | Küfür + hakaret sonrası cinsellik = 2sa x2 x2 = 8 saat | ✅ |
| T051 | Farklı kategori etkilemez: saygı cezaları siyaseti uzatmaz | ✅ |
| T052 | 8 gün temiz → hakaret yine 2 saat | ✅ |
| T053 | Süre bitişten sayılır: 6.5 gün sonra hâlâ hatırlanır | ✅ |
| T054 | Yavaş yavaş unutma: 3 → 2 → 1 → 0 (her temiz hafta 1 ceza) | ✅ |
| T055 | Unutulan en eski ceza olur (ilk kayıt düşer) | ✅ |
| T056 | Kısmi unutmadan sonra hesap: 10. günde 2sa x2² = 8 saat | ✅ |
| T057 | Araya giren yeni ceza unutma sayacını sıfırlar | ✅ |
| T058 | Maksimum sınır: küfür en fazla 3 gün | ✅ |
| T059 | Spam: uyarı → 10dk → 30dk → 90dk | ✅ |
| T060 | Uyarı 7 gün sonra geçersiz olur → tekrar uyarı | ✅ |
| T061 | Uyarılar tekrar sayısına eklenmez | ✅ |
| T062 | Uyarı adımı sebebe özeldir: spam cezası tartışma uyarısını atlatmaz | ✅ |
| T063 | Sohbet kategorisinde farklı sebep yarım sayılır: 2sa × 2^0.5 ≈ 2sa 49dk 42sn | ✅ |
| T064 | Dini değerler = sınırsız ve süresiz aktif | ✅ |
| T065 | Sınırsız ceza kategori hafızasından hiç düşmez | ✅ |
| T066 | Kaldırılan ceza varsayılan olarak sayılır | ✅ |
| T067 | kaldirilan-ceza-sayilsin: false → kaldırılan sayılmaz | ✅ |
| T068 | /msustur kayıtları tekrar hesabına girmez | ✅ |
| T069 | Hiç unutmayan kategori (unutma-suresi: sinirsiz) tüm cezaları tutar | ✅ |
| T070 | Sonradan taşınan sebebin eski cezaları yeni kategoriye sayılır | ✅ |
| T071 | Silinmiş sebebin kaydı eski kategorisinde sayılmaya devam eder | ✅ |
| T072 | +1sa kuralıyla doğrusal artış: 2sa, 3sa, 4sa | ✅ |

## 5. Veritabanı (gerçek SQLite)

| No | Test | Sonuç |
|---|---|---|
| T073 | Tablo oluşturulur, iki kez açmak sorun çıkarmaz | ✅ |
| T074 | Kayıt eklenince artan id döner | ✅ |
| T075 | Oyuncunun kayıtları eklenme sırasıyla gelir | ✅ |
| T076 | Oyuncular birbirinin kaydını görmez | ✅ |
| T077 | Tüm alanlar ve Türkçe karakterler korunur | ✅ |
| T078 | Sınırsız (-1) bitiş korunur | ✅ |
| T079 | Kaldırma bilgisi kaydedilir | ✅ |
| T080 | Kayıt silinir, olmayan id boş döner | ✅ |
| T081 | Kapatıp yeniden açınca veriler durur | ✅ |
| T082 | Bağlantı kapandıysa kendiliğinden yeniden bağlanır | ✅ |

## 6. Veri servisi ve önbellek (MuteService)

| No | Test | Sonuç |
|---|---|---|
| T083 | İşler tek ve adı belli bir arka plan iş parçacığında çalışır | ✅ |
| T084 | Giriş öncesi yükleme önbelleği doldurur | ✅ |
| T085 | Çevrimiçi oyuncuya eklenen ceza önbelleğe de girer | ✅ |
| T086 | Çevrimdışı oyuncu önbelleğe alınmaz ama geçmişi okunur | ✅ |
| T087 | Kaldırma önbellekte de işlenir | ✅ |
| T088 | Kayıt silme önbelleği günceller ve silineni döndürür | ✅ |
| T089 | Çıkışta önbellek temizlenir | ✅ |
| T090 | Hatalı iş future'ı hatalı tamamlar, servis çalışmaya devam eder | ✅ |
| T091 | Aktif susturma = bitişi en geç olan kayıt | ✅ |
| T092 | Eşzamanlılık: 8 iş parçacığı sohbet kontrolü yaparken 300 kayıt eklenir | ✅ |

## 7. Eklentinin açılması

| No | Test | Sonuç |
|---|---|---|
| T093 | 7 komut ve sohbet dinleyicisi kaydedilir | ✅ |
| T094 | Varsayılan sebepler.yml veri klasörüne çıkarılır | ✅ |
| T095 | Açılışta konsola özet yazılır (4 kategori, 13 sebep, 9 uyarı sebebi) | ✅ |
| T096 | Veritabanı açılamazsa eklenti kendini güvenle kapatır | ✅ |
| T097 | Sunucu açıkken yüklenirse içerideki oyuncuların cezası da uygulanır | ✅ |

## 8. /sustur

| No | Test | Sonuç |
|---|---|---|
| T098 | İzni olmayan oyuncu kullanamaz | ✅ |
| T099 | Argümansız: kullanım + kategorili sebep listesi | ✅ |
| T100 | Bilinmeyen oyuncu | ✅ |
| T101 | Bilinmeyen sebep | ✅ |
| T102 | Admin örneği: /sustur Ali Hakaret → 2 saat | ✅ |
| T103 | Susturulan oyuncuya sebep, süre ve yetkili bildirilir | ✅ |
| T104 | Bildirim yalnızca bildirim izni olanlara ve konsola gider | ✅ |
| T105 | Not eklenebilir ve kaydedilir | ✅ |
| T106 | aktif-susturmada: uzat (isteğe bağlı) → 2. hakaret sona eklenir, 4 saat, toplam 6 saat | ✅ |
| T107 | Admin örneği: küfürden sonra hakaret → ekstra süreyle 4 saat | ✅ |
| T108 | Varsayılan: susturulmuş oyuncuya ikinci ceza atılmaz | ✅ |
| T109 | Sınırsız susturma varken yeni ceza 'uzat' modunda da reddedilir | ✅ |
| T110 | Spam ilk seferde yalnızca uyarı verir, oyuncu konuşabilir | ✅ |
| T111 | Spam uyarıdan sonra → 10 dk susturma | ✅ |
| T112 | Çevrimdışı (daha önce girmiş) oyuncu susturulabilir, girince engellenir | ✅ |
| T113 | Muaf yetkili susturulamaz | ✅ |
| T114 | Özel yetkili sebep: izni olmayan kullanamaz, listede görmez | ✅ |
| T115 | herkese-duyur: true → oyunculara duyuru gider | ✅ |
| T116 | herkese-duyur: false (varsayılan) → oyuncular görmez | ✅ |
| T117 | Konsoldan /sustur çalışır | ✅ |
| T118 | Tab: oyuncu adları ve sebepler (Türkçe harfle de) tamamlanır | ✅ |

## 9. /msustur ve /susturkaldir

| No | Test | Sonuç |
|---|---|---|
| T119 | Rehber /msustur kullanamaz | ✅ |
| T120 | Asistan: /msustur Ali 30dk reklam yaptı | ✅ |
| T121 | Geçersiz süre reddedilir | ✅ |
| T122 | Asistan 1 günden uzun veremez | ✅ |
| T123 | Moderatör 7 güne kadar verebilir | ✅ |
| T124 | Admin sınırsız verebilir | ✅ |
| T125 | Sebep yazılmazsa '-' kaydedilir | ✅ |
| T126 | /msustur sonrası /sustur: süre manuel cezadan etkilenmez | ✅ |
| T127 | /susturkaldir: susturma kalkar, oyuncu konuşabilir | ✅ |
| T128 | /susturkaldir sıradaki (eklenmiş) cezaları da kaldırır | ✅ |
| T129 | Susturulmamış oyuncu için uyarı mesajı | ✅ |
| T130 | Kaldırılan ceza tekrar hesabında sayılır (varsayılan) | ✅ |
| T131 | Tab: /msustur süre önerileri | ✅ |

## 10. /cezagecmisi

| No | Test | Sonuç |
|---|---|---|
| T132 | Kaydı olmayan oyuncu | ✅ |
| T133 | Kayıtlar en yeni üstte, tür/sebep/süre/durum ile listelenir | ✅ |
| T134 | Kategori hafızası gösterilir | ✅ |
| T135 | Kaldırılan kayıtta kaldıran kişi görünür | ✅ |
| T136 | Sayfalama: 10 kayıt → sayfa 2'de 2 kayıt, fazla sayfa son sayfaya döner | ✅ |
| T137 | Oyuncu izni olmadan geçmiş göremez | ✅ |

## 11. Sohbet ve komut engeli

| No | Test | Sonuç |
|---|---|---|
| T138 | Susturulmamış oyuncu konuşabilir | ✅ |
| T139 | Eski ayarda bekleme varsayılanı 3 sn; iptal ve bildirim birbirinden bağımsız | ✅ |
| T140 | Bekleme yok ise her engellenen denemede altı satır görünür | ✅ |
| T141 | Susturulmuş oyuncu yazamaz, kalan süreyi görür | ✅ |
| T142 | Eski sohbet olayı da engellenir (EssentialsChat/LPC uyumu) | ✅ |
| T143 | Özel mesaj komutları engellenir: /msg, /r, /MSG, /essentials:msg | ✅ |
| T144 | Diğer komutlar serbest: /spawn, /msustur'a benzeyen /msgtoggle | ✅ |
| T145 | Susturulmamış oyuncunun /msg kullanımı serbest | ✅ |
| T146 | Süresi dolmuş ceza engellemez | ✅ |
| T147 | Girişte kalan süre bildirilir | ✅ |
| T148 | giriste-bildir: false → girişte mesaj yok | ✅ |
| T149 | Girişi engellenen (ban vb.) oyuncu önbelleğe alınmaz | ✅ |
| T150 | Çıkışta önbellek boşaltılır | ✅ |
| T151 | engellenen-komutlar listesi config'den değiştirilebilir | ✅ |

## 12. /cezasistemi (oyun içi sebep/kategori yönetimi)

| No | Test | Sonuç |
|---|---|---|
| T152 | Admin olmayan (asistan) kullanamaz, tab önerisi de almaz | ✅ |
| T153 | Argümansız yardım menüsü | ✅ |
| T154 | Kategori ekle → dosyaya yazılır ve anında yüklenir | ✅ |
| T155 | Aynı kategori iki kez eklenemez | ✅ |
| T156 | Geçersiz kategori anahtarı reddedilir | ✅ |
| T157 | Sebep ekle → /sustur ile hemen kullanılabilir | ✅ |
| T158 | Sebep ekle: kullanılan ad/takma ad, geçersiz süre, olmayan kategori reddedilir | ✅ |
| T159 | Sebep ayarla tekrar x3 → sonraki cezada uygulanır | ✅ |
| T160 | Sebep ayarla sure (isim veya takma adla hedeflenebilir) | ✅ |
| T161 | Geçersiz değerler reddedilir ve dosya değişmez | ✅ |
| T162 | Maksimum ayarlanır ve 'yok' ile kaldırılır | ✅ |
| T163 | once-uyari evet → ilk ceza uyarıya döner | ✅ |
| T164 | yetki alanı: sebep yalnızca izinli rütbeye açılır, 'yok' ile kaldırılır | ✅ |
| T165 | Takma adlar eklenir; başka sebebin adı reddedilir | ✅ |
| T166 | Sebep başka kategoriye taşınır (tüm ayarlarıyla) | ✅ |
| T167 | Bilinmeyen alan adı reddedilir, geçerli alanlar listelenir | ✅ |
| T168 | Sebep sil → artık kullanılamaz, eski kayıtlar geçmişte kalır | ✅ |
| T169 | Dolu kategori silinemez, boş kategori silinir | ✅ |
| T170 | Kategori ayarla farkli-sebep-etkisi 0 → küfür hakareti uzatmaz | ✅ |
| T171 | Kategori ayarla unutma-suresi / isim; geçersiz etki reddedilir | ✅ |
| T172 | kayitsil: hatalı ceza tamamen silinir, oyuncu konuşabilir | ✅ |
| T173 | kayitsil: olmayan / geçersiz id | ✅ |
| T174 | yenile: elle düzenlenen dosya yüklenir | ✅ |
| T175 | yenile: hatalı satır bildirilir ama diğer sebepler çalışır | ✅ |
| T176 | Tab: alt komutlar, alanlar ve değer önerileri | ✅ |

## 13. Uyarı ayarları (uyarilar.yml + config.yml)

| No | Test | Sonuç |
|---|---|---|
| T177 | 9 uyarı sebebi hatasız yüklenir, bağlı mute sebepleri doğru | ✅ |
| T178 | Genel uyarı ayarları: bekleme 30sn, unutma 7g, yeni oyuncu 3sa + 5 hariç sebep | ✅ |
| T179 | Ekran ayarları saniyeden tick'e çevrilir | ✅ |
| T180 | Olmayan mute sebebine bağlı uyarı: hata bildirilir, otomatik mute kapanır | ✅ |
| T181 | mute-sebebi: yok → yalnızca uyarı; mute-icin-uyari: 0 → hiç mute | ✅ |
| T182 | Uyarı takma adı çakışması bildirilir | ✅ |
| T183 | uyarilar.yml yoksa /uyar sebepsiz kalır ama eklenti çalışır | ✅ |

## 14. /uyar komutu, ekran ve bekleme süresi

| No | Test | Sonuç |
|---|---|---|
| T184 | İzni olmayan oyuncu /uyar kullanamaz | ✅ |
| T185 | Argümansız: kullanım + uyarı sebepleri listesi | ✅ |
| T186 | Bilinmeyen uyarı sebebi | ✅ |
| T187 | İlk uyarı: yetkiliye 1/2, oyuncuya açıklama ve sonraki mute süresi | ✅ |
| T188 | Uyarı oyuncunun ekranında başlık + ses olarak çıkar | ✅ |
| T189 | Ekran Folia uyumlu şekilde oyuncunun zamanlayıcısıyla gönderilir | ✅ |
| T190 | Uyarılan oyuncu susturulmaz, konuşmaya devam eder | ✅ |
| T191 | Yetkililere bildirim gider (bildirim izni olanlar) | ✅ |
| T192 | 30 saniye işlem kilidi: başka rehber aynı oyuncuyu uyaramaz | ✅ |
| T193 | Bekleme oyuncuya özeldir: başka oyuncu hemen uyarılabilir | ✅ |
| T194 | Bekleme süresi dolunca tekrar uyarılabilir | ✅ |
| T195 | Aynı anda 10 yetkili uyarırsa yalnızca biri geçer | ✅ |
| T196 | Muaf yetkili uyarılamaz | ✅ |
| T197 | Özel yetkili uyarı sebebi: izni olmayan kullanamaz ve listede görmez | ✅ |
| T198 | Tab: uyarı sebepleri tamamlanır | ✅ |
| T199 | Not kaydedilir, /cezagecmisi uyarı sayacını gösterir | ✅ |

## 15. Uyarı sayımı ve otomatik mute

| No | Test | Sonuç |
|---|---|---|
| T200 | Aynı sebepten 2. uyarı → otomatik mute (küfür: 4 saat) | ✅ |
| T201 | Otomatik mute'ta oyuncu bilgilendirilir ve mute ekranı çıkar | ✅ |
| T202 | Farklı sebeplerin uyarıları toplanmaz (küfür + hakaret = mute yok) | ✅ |
| T203 | Eşik 3 olan sebep (büyük harf): 1/3 → 2/3 → 3. uyarıda spam mute'u | ✅ |
| T204 | Otomatik mute, spam'in 'önce uyarı' adımını atlar (uyarı zaten verildi) | ✅ |
| T205 | Otomatik mute süresi mute sisteminin tekrar kurallarıyla artar (küfür geçmişi → 8 saat) | ✅ |
| T206 | Kategori ekstrası da uygulanır (hakaret mute geçmişi + küfür uyarıları → 8 saat) | ✅ |
| T207 | Susturmadan sonra sayım sıfırlanır: sonraki uyarı tekrar 1/2 | ✅ |
| T208 | 7 günden eski uyarı sayılmaz | ✅ |
| T209 | 6 günlük uyarı hâlâ sayılır → mute | ✅ |
| T210 | unutma-suresi config'den değişir (1 gün) | ✅ |
| T211 | /uyarikaldir: sayılan uyarılar kaldırılır, bekleme de sıfırlanır | ✅ |
| T212 | /uyarikaldir <oyuncu> <sebep> yalnızca o sebebi kaldırır | ✅ |
| T213 | /uyarikaldir: uyarısı yoksa bilgi verir; rehberin izni yoktur | ✅ |
| T214 | 'uzat' modunda zaten susturulmuş oyuncuda otomatik mute sona eklenir | ✅ |
| T215 | Varsayılan: susturulmuş oyuncuya uyarı da atılmaz | ✅ |
| T216 | /uyar spam sonrası /sustur spam doğrudan susturur (uyarı adımı atlanır) | ✅ |
| T217 | Yalnızca uyarı sebebi (mute-sebebi: yok) hiç susturmaz | ✅ |

## 16. Çevrimdışı uyarı ve ekran ayarları

| No | Test | Sonuç |
|---|---|---|
| T218 | Çevrimdışı oyuncu uyarılır, yetkiliye bilgi verilir, kayıt 'görülmedi' olur | ✅ |
| T219 | Girişte bekleyen uyarılar gösterilir ve görüldü işaretlenir | ✅ |
| T220 | Görülen uyarı sonraki girişte tekrar gösterilmez | ✅ |
| T221 | Çevrimdışıyken sınır dolarsa susturulur, girişte ikisini de görür | ✅ |
| T222 | Ekran yazısı ve sesi config'den değişir, 'ses: yok' sesi kapatır | ✅ |
| T223 | /sustur'un 'önce uyarı' adımı ekranda bağlı uyarının açıklamasıyla gösterilir | ✅ |
| T224 | Açıklaması olmayan uyarıda alt başlık boş tireyle bitmez | ✅ |
| T225 | Girişte gösterilen /sustur uyarısı da bağlı açıklamayı kullanır | ✅ |

## 17. Yeni oyuncu koruması

| No | Test | Sonuç |
|---|---|---|
| T226 | 1 saat oynamış oyuncuya /sustur küfür → yalnızca uyarı + ekran | ✅ |
| T227 | Yeni oyuncu aynı sebebi tekrar ederse normal susturulur | ✅ |
| T228 | 3 saatten fazla oynamış oyuncu doğrudan susturulur | ✅ |
| T229 | Ağır sebeplerde (ırkçılık) koruma uygulanmaz | ✅ |
| T230 | Koruma kapatılırsa yeni oyuncu da doğrudan susturulur | ✅ |
| T231 | Çevrimdışı yeni oyuncuya da uygulanır (istatistik dosyasından) | ✅ |
| T232 | Oynama süresi config'den değişir (10 dakika) | ✅ |

## 18. /cezasistemi uyari (oyun içi uyarı sebebi yönetimi)

| No | Test | Sonuç |
|---|---|---|
| T233 | Uyarı sebebi ekle → /uyar ile hemen kullanılır, uyarilar.yml'ye yazılır | ✅ |
| T234 | Mute sebebine bağlı yeni uyarı: 2. uyarıda o mute uygulanır | ✅ |
| T235 | Ekle: olmayan mute sebebi, kullanılan ad ve geçersiz anahtar reddedilir | ✅ |
| T236 | Ayarla mute-icin-uyari 3 → artık 3. uyarıda mute | ✅ |
| T237 | Ayarla mute-icin-uyari: geçersiz değerler (abc, 50, -1) reddedilir | ✅ |
| T238 | Ayarla mute-sebebi: başka sebebe bağlanır, 'yok' ile bağ kaldırılır | ✅ |
| T239 | Ayarla mesaj → sonraki uyarıda oyuncuya ve ekrana yansır | ✅ |
| T240 | Ayarla takma-adlar; başka uyarının adı reddedilir | ✅ |
| T241 | Ayarla isim / yetki; bilinmeyen alan reddedilir | ✅ |
| T242 | Uyarı sebebi sil → artık kullanılamaz, eski uyarılar geçmişte kalır | ✅ |
| T243 | Bağlı mute sebebi silinirse yenilemede uyarı verilir, uyarı mute'suz çalışır | ✅ |
| T244 | Tab: uyari alt komutları, alanlar ve mute sebepleri | ✅ |

## 19. Veritabanı geçişi (1.0.0 → 1.1.0)

| No | Test | Sonuç |
|---|---|---|
| T245 | Eski tabloya 'goruldu' sütunu eklenir, eski kayıtlar korunur | ✅ |
| T246 | Geçiş iki kez çalışsa da sorun çıkmaz | ✅ |
| T247 | Görüldü işareti kaydedilir | ✅ |

## 20. Bir suça tek ceza (1.2.0)

| No | Test | Sonuç |
|---|---|---|
| T248 | İki rehber art arda /sustur: ilki geçer, ikincisi reddedilir | ✅ |
| T249 | Reddedilen işlem oyuncuya ve yetkililere ikinci kez bildirilmez | ✅ |
| T250 | Uyarı + mute çakışması: rehber uyarınca diğeri aynı olaya mute atamaz | ✅ |
| T251 | Mute + uyarı çakışması: susturulan oyuncuya aynı anda uyarı da atılamaz | ✅ |
| T252 | /msustur da kilide tabidir | ✅ |
| T253 | Aynı anda 10 yetkili /sustur → tek mute | ✅ |
| T254 | Kilit kapalı olsa bile aynı anda 10 /sustur → tek mute (veritabanı sırası) | ✅ |
| T255 | Çevrimdışı oyuncuya aynı anda 10 /sustur (kilit kapalı) → tek mute | ✅ |
| T256 | Kilit süresi geçse de susturulmuş oyuncuya yeni ceza atılmaz | ✅ |
| T257 | Reddedilen girişim kilidi almaz: sonraki yetkili 'zaten susturulmuş' görür | ✅ |
| T258 | Susturulmuş oyuncuya /msustur reddedilir | ✅ |
| T259 | Susturulmuş oyuncuya 'önce uyarı' sebebi (spam) uyarı da kaydetmez | ✅ |
| T260 | /susturkaldir kilidi kaldırır: hatalı ceza hemen düzeltilebilir | ✅ |
| T261 | /uyarikaldir kilidi kaldırır | ✅ |
| T262 | Kilit oyuncuya özeldir: başka oyuncuya hemen işlem yapılabilir | ✅ |
| T263 | Ayar: islem-bekleme-suresi 'yok' kapatır, '2dk' değiştirir; aktif-susturmada 'uzat' okunur | ✅ |

## 21. Config metinlerinde MiniMessage

| No | Test | Sonuç |
|---|---|---|
| T264 | Sebep ve kategori adları sohbette biçimli görünür | ✅ |
| T265 | Uyarı açıklaması sohbet ve ekran başlığında kalın görünür | ✅ |
| T266 | Yetkilinin notu ve manuel susturma sebebi aynen görünür | ✅ |
| T267 | Biçimli sebep adları düz metinle bulunur ve tamamlanır | ✅ |
| T268 | Veritabanı ve günlükte config sebep adları düz metindir | ✅ |
