# DiyojenMute test raporu

Tarih: 11.12.2026 18:26  
Sonuç: **257 test, 257 geçti, 0 başarısız**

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
| T013 | Renk kodları: &a → §a, bilinmeyen &z olduğu gibi kalır | ✅ |
| T014 | HEX renk: &#ff0000 | ✅ |
| T015 | Renk temizleme | ✅ |

## 2. Tekrar kuralı (x2, +1sa, yok)

| No | Test | Sonuç |
|---|---|---|
| T016 | x3: 10dk, 2 tekrar → 90dk | ✅ |
| T017 | +1sa: 2sa, 2 tekrar → 4sa | ✅ |
| T018 | yok / boş / 0: süre artmaz | ✅ |
| T019 | Ondalık çarpan: x1.5 ve x1,5 | ✅ |
| T020 | Yarım tekrar: x2 ile 0.5 tekrar = √2 kat | ✅ |
| T021 | Geçersiz kurallar null: x0.5, xabc, +abc, abc, 2x | ✅ |
| T022 | Açıklama metinleri: x3, +1 saat, yok | ✅ |

## 3. Ayar dosyalarını okuma (Settings)

| No | Test | Sonuç |
|---|---|---|
| T023 | Varsayılan dosyalar hatasız yüklenir | ✅ |
| T024 | 4 kategori, 13 sebep, dosyadaki sırayla | ✅ |
| T025 | Spam sebebinin tüm alanları doğru okunur | ✅ |
| T026 | Dini/Milli değerler sınırsız | ✅ |
| T027 | Kategori ayarları: farklı sebep etkisi ve unutma süresi | ✅ |
| T028 | Sebep adla, Türkçe karakterle, takma adla bulunur | ✅ |
| T029 | Genel ayarlar: engellenen komutlar, engelle modu, 30 sn işlem kilidi, sayfa boyutu | ✅ |
| T030 | Kategoriye özel unutma süresi genel değeri ezer | ✅ |
| T031 | unutma-suresi: sinirsiz → hiç unutmaz (0) | ✅ |
| T032 | Hatalı süreli sebep atlanır, diğerleri çalışır, uyarı yazılır | ✅ |
| T033 | Hatalı tekrar kuralı → artış kapatılır + uyarı | ✅ |
| T034 | Başka kategoride aynı anahtar → ikinci sebep atlanır | ✅ |
| T035 | Takma ad çakışması uyarı olarak bildirilir | ✅ |
| T036 | 'kategoriler' bölümü yoksa hata bildirilir | ✅ |
| T037 | Mesaj: önek, renk ve yer tutucular | ✅ |
| T038 | Eksik mesaj anahtarı çökmez, uyarı metni döner | ✅ |
| T039 | Çok satırlı mesaj satır satır gönderilir | ✅ |
| T040 | /msustur sınırları: konsol, varsayılan, moderatör, admin | ✅ |
| T041 | Yeni rütbe sınırı config'den eklenebilir (kidemli-rehber: 3g) | ✅ |
| T042 | 'varsayilan' satırı yoksa sınır yok | ✅ |

## 4. Ceza süresi hesabı (PenaltyCalculator)

| No | Test | Sonuç |
|---|---|---|
| T043 | Admin örneği: ilk hakaret = 2 saat | ✅ |
| T044 | 1 hafta içinde 2. hakaret = 4 saat (x2) | ✅ |
| T045 | Küfürden sonra hakaret = 2sa + ekstra = 4 saat (Saygı kategorisi) | ✅ |
| T046 | Küfür + hakaret sonrası cinsellik = 2sa x2 x2 = 8 saat | ✅ |
| T047 | Farklı kategori etkilemez: saygı cezaları siyaseti uzatmaz | ✅ |
| T048 | 8 gün temiz → hakaret yine 2 saat | ✅ |
| T049 | Süre bitişten sayılır: 6.5 gün sonra hâlâ hatırlanır | ✅ |
| T050 | Yavaş yavaş unutma: 3 → 2 → 1 → 0 (her temiz hafta 1 ceza) | ✅ |
| T051 | Unutulan en eski ceza olur (ilk kayıt düşer) | ✅ |
| T052 | Kısmi unutmadan sonra hesap: 10. günde 2sa x2² = 8 saat | ✅ |
| T053 | Araya giren yeni ceza unutma sayacını sıfırlar | ✅ |
| T054 | Maksimum sınır: küfür en fazla 3 gün | ✅ |
| T055 | Spam: uyarı → 10dk → 30dk → 90dk | ✅ |
| T056 | Uyarı 7 gün sonra geçersiz olur → tekrar uyarı | ✅ |
| T057 | Uyarılar tekrar sayısına eklenmez | ✅ |
| T058 | Uyarı adımı sebebe özeldir: spam cezası tartışma uyarısını atlatmaz | ✅ |
| T059 | Sohbet kategorisinde farklı sebep yarım sayılır: 2sa × 2^0.5 ≈ 2sa 49dk 42sn | ✅ |
| T060 | Dini değerler = sınırsız ve süresiz aktif | ✅ |
| T061 | Sınırsız ceza kategori hafızasından hiç düşmez | ✅ |
| T062 | Kaldırılan ceza varsayılan olarak sayılır | ✅ |
| T063 | kaldirilan-ceza-sayilsin: false → kaldırılan sayılmaz | ✅ |
| T064 | /msustur kayıtları tekrar hesabına girmez | ✅ |
| T065 | Hiç unutmayan kategori (unutma-suresi: sinirsiz) tüm cezaları tutar | ✅ |
| T066 | Sonradan taşınan sebebin eski cezaları yeni kategoriye sayılır | ✅ |
| T067 | Silinmiş sebebin kaydı eski kategorisinde sayılmaya devam eder | ✅ |
| T068 | +1sa kuralıyla doğrusal artış: 2sa, 3sa, 4sa | ✅ |

## 5. Veritabanı (gerçek SQLite)

| No | Test | Sonuç |
|---|---|---|
| T069 | Tablo oluşturulur, iki kez açmak sorun çıkarmaz | ✅ |
| T070 | Kayıt eklenince artan id döner | ✅ |
| T071 | Oyuncunun kayıtları eklenme sırasıyla gelir | ✅ |
| T072 | Oyuncular birbirinin kaydını görmez | ✅ |
| T073 | Tüm alanlar ve Türkçe karakterler korunur | ✅ |
| T074 | Sınırsız (-1) bitiş korunur | ✅ |
| T075 | Kaldırma bilgisi kaydedilir | ✅ |
| T076 | Kayıt silinir, olmayan id boş döner | ✅ |
| T077 | Kapatıp yeniden açınca veriler durur | ✅ |
| T078 | Bağlantı kapandıysa kendiliğinden yeniden bağlanır | ✅ |

## 6. Veri servisi ve önbellek (MuteService)

| No | Test | Sonuç |
|---|---|---|
| T079 | İşler tek ve adı belli bir arka plan iş parçacığında çalışır | ✅ |
| T080 | Giriş öncesi yükleme önbelleği doldurur | ✅ |
| T081 | Çevrimiçi oyuncuya eklenen ceza önbelleğe de girer | ✅ |
| T082 | Çevrimdışı oyuncu önbelleğe alınmaz ama geçmişi okunur | ✅ |
| T083 | Kaldırma önbellekte de işlenir | ✅ |
| T084 | Kayıt silme önbelleği günceller ve silineni döndürür | ✅ |
| T085 | Çıkışta önbellek temizlenir | ✅ |
| T086 | Hatalı iş future'ı hatalı tamamlar, servis çalışmaya devam eder | ✅ |
| T087 | Aktif susturma = bitişi en geç olan kayıt | ✅ |
| T088 | Eşzamanlılık: 8 iş parçacığı sohbet kontrolü yaparken 300 kayıt eklenir | ✅ |

## 7. Eklentinin açılması

| No | Test | Sonuç |
|---|---|---|
| T089 | 7 komut ve sohbet dinleyicisi kaydedilir | ✅ |
| T090 | Varsayılan sebepler.yml veri klasörüne çıkarılır | ✅ |
| T091 | Açılışta konsola özet yazılır (4 kategori, 13 sebep, 9 uyarı sebebi) | ✅ |
| T092 | Veritabanı açılamazsa eklenti kendini güvenle kapatır | ✅ |
| T093 | Sunucu açıkken yüklenirse içerideki oyuncuların cezası da uygulanır | ✅ |

## 8. /sustur

| No | Test | Sonuç |
|---|---|---|
| T094 | İzni olmayan oyuncu kullanamaz | ✅ |
| T095 | Argümansız: kullanım + kategorili sebep listesi | ✅ |
| T096 | Bilinmeyen oyuncu | ✅ |
| T097 | Bilinmeyen sebep | ✅ |
| T098 | Admin örneği: /sustur Ali Hakaret → 2 saat | ✅ |
| T099 | Susturulan oyuncuya sebep, süre ve yetkili bildirilir | ✅ |
| T100 | Bildirim yalnızca bildirim izni olanlara ve konsola gider | ✅ |
| T101 | Not eklenebilir ve kaydedilir | ✅ |
| T102 | aktif-susturmada: uzat (isteğe bağlı) → 2. hakaret sona eklenir, 4 saat, toplam 6 saat | ✅ |
| T103 | Admin örneği: küfürden sonra hakaret → ekstra süreyle 4 saat | ✅ |
| T104 | Varsayılan: susturulmuş oyuncuya ikinci ceza atılmaz | ✅ |
| T105 | Sınırsız susturma varken yeni ceza 'uzat' modunda da reddedilir | ✅ |
| T106 | Spam ilk seferde yalnızca uyarı verir, oyuncu konuşabilir | ✅ |
| T107 | Spam uyarıdan sonra → 10 dk susturma | ✅ |
| T108 | Çevrimdışı (daha önce girmiş) oyuncu susturulabilir, girince engellenir | ✅ |
| T109 | Muaf yetkili susturulamaz | ✅ |
| T110 | Özel yetkili sebep: izni olmayan kullanamaz, listede görmez | ✅ |
| T111 | herkese-duyur: true → oyunculara duyuru gider | ✅ |
| T112 | herkese-duyur: false (varsayılan) → oyuncular görmez | ✅ |
| T113 | Konsoldan /sustur çalışır | ✅ |
| T114 | Tab: oyuncu adları ve sebepler (Türkçe harfle de) tamamlanır | ✅ |

## 9. /msustur ve /susturkaldir

| No | Test | Sonuç |
|---|---|---|
| T115 | Rehber /msustur kullanamaz | ✅ |
| T116 | Asistan: /msustur Ali 30dk reklam yaptı | ✅ |
| T117 | Geçersiz süre reddedilir | ✅ |
| T118 | Asistan 1 günden uzun veremez | ✅ |
| T119 | Moderatör 7 güne kadar verebilir | ✅ |
| T120 | Admin sınırsız verebilir | ✅ |
| T121 | Sebep yazılmazsa '-' kaydedilir | ✅ |
| T122 | /msustur sonrası /sustur: süre manuel cezadan etkilenmez | ✅ |
| T123 | /susturkaldir: susturma kalkar, oyuncu konuşabilir | ✅ |
| T124 | /susturkaldir sıradaki (eklenmiş) cezaları da kaldırır | ✅ |
| T125 | Susturulmamış oyuncu için uyarı mesajı | ✅ |
| T126 | Kaldırılan ceza tekrar hesabında sayılır (varsayılan) | ✅ |
| T127 | Tab: /msustur süre önerileri | ✅ |

## 10. /cezagecmisi

| No | Test | Sonuç |
|---|---|---|
| T128 | Kaydı olmayan oyuncu | ✅ |
| T129 | Kayıtlar en yeni üstte, tür/sebep/süre/durum ile listelenir | ✅ |
| T130 | Kategori hafızası gösterilir | ✅ |
| T131 | Kaldırılan kayıtta kaldıran kişi görünür | ✅ |
| T132 | Sayfalama: 10 kayıt → sayfa 2'de 2 kayıt, fazla sayfa son sayfaya döner | ✅ |
| T133 | Oyuncu izni olmadan geçmiş göremez | ✅ |

## 11. Sohbet ve komut engeli

| No | Test | Sonuç |
|---|---|---|
| T134 | Susturulmamış oyuncu konuşabilir | ✅ |
| T135 | Susturulmuş oyuncu yazamaz, kalan süreyi görür | ✅ |
| T136 | Eski sohbet olayı da engellenir (EssentialsChat/LPC uyumu) | ✅ |
| T137 | Özel mesaj komutları engellenir: /msg, /r, /MSG, /essentials:msg | ✅ |
| T138 | Diğer komutlar serbest: /spawn, /msustur'a benzeyen /msgtoggle | ✅ |
| T139 | Susturulmamış oyuncunun /msg kullanımı serbest | ✅ |
| T140 | Süresi dolmuş ceza engellemez | ✅ |
| T141 | Girişte kalan süre bildirilir | ✅ |
| T142 | giriste-bildir: false → girişte mesaj yok | ✅ |
| T143 | Girişi engellenen (ban vb.) oyuncu önbelleğe alınmaz | ✅ |
| T144 | Çıkışta önbellek boşaltılır | ✅ |
| T145 | engellenen-komutlar listesi config'den değiştirilebilir | ✅ |

## 12. /cezasistemi (oyun içi sebep/kategori yönetimi)

| No | Test | Sonuç |
|---|---|---|
| T146 | Admin olmayan (asistan) kullanamaz, tab önerisi de almaz | ✅ |
| T147 | Argümansız yardım menüsü | ✅ |
| T148 | Kategori ekle → dosyaya yazılır ve anında yüklenir | ✅ |
| T149 | Aynı kategori iki kez eklenemez | ✅ |
| T150 | Geçersiz kategori anahtarı reddedilir | ✅ |
| T151 | Sebep ekle → /sustur ile hemen kullanılabilir | ✅ |
| T152 | Sebep ekle: kullanılan ad/takma ad, geçersiz süre, olmayan kategori reddedilir | ✅ |
| T153 | Sebep ayarla tekrar x3 → sonraki cezada uygulanır | ✅ |
| T154 | Sebep ayarla sure (isim veya takma adla hedeflenebilir) | ✅ |
| T155 | Geçersiz değerler reddedilir ve dosya değişmez | ✅ |
| T156 | Maksimum ayarlanır ve 'yok' ile kaldırılır | ✅ |
| T157 | once-uyari evet → ilk ceza uyarıya döner | ✅ |
| T158 | yetki alanı: sebep yalnızca izinli rütbeye açılır, 'yok' ile kaldırılır | ✅ |
| T159 | Takma adlar eklenir; başka sebebin adı reddedilir | ✅ |
| T160 | Sebep başka kategoriye taşınır (tüm ayarlarıyla) | ✅ |
| T161 | Bilinmeyen alan adı reddedilir, geçerli alanlar listelenir | ✅ |
| T162 | Sebep sil → artık kullanılamaz, eski kayıtlar geçmişte kalır | ✅ |
| T163 | Dolu kategori silinemez, boş kategori silinir | ✅ |
| T164 | Kategori ayarla farkli-sebep-etkisi 0 → küfür hakareti uzatmaz | ✅ |
| T165 | Kategori ayarla unutma-suresi / isim; geçersiz etki reddedilir | ✅ |
| T166 | kayitsil: hatalı ceza tamamen silinir, oyuncu konuşabilir | ✅ |
| T167 | kayitsil: olmayan / geçersiz id | ✅ |
| T168 | yenile: elle düzenlenen dosya yüklenir | ✅ |
| T169 | yenile: hatalı satır bildirilir ama diğer sebepler çalışır | ✅ |
| T170 | Tab: alt komutlar, alanlar ve değer önerileri | ✅ |

## 13. Uyarı ayarları (uyarilar.yml + config.yml)

| No | Test | Sonuç |
|---|---|---|
| T171 | 9 uyarı sebebi hatasız yüklenir, bağlı mute sebepleri doğru | ✅ |
| T172 | Genel uyarı ayarları: bekleme 30sn, unutma 7g, yeni oyuncu 3sa + 5 hariç sebep | ✅ |
| T173 | Ekran ayarları saniyeden tick'e çevrilir | ✅ |
| T174 | Olmayan mute sebebine bağlı uyarı: hata bildirilir, otomatik mute kapanır | ✅ |
| T175 | mute-sebebi: yok → yalnızca uyarı; mute-icin-uyari: 0 → hiç mute | ✅ |
| T176 | Uyarı takma adı çakışması bildirilir | ✅ |
| T177 | uyarilar.yml yoksa /uyar sebepsiz kalır ama eklenti çalışır | ✅ |

## 14. /uyar komutu, ekran ve bekleme süresi

| No | Test | Sonuç |
|---|---|---|
| T178 | İzni olmayan oyuncu /uyar kullanamaz | ✅ |
| T179 | Argümansız: kullanım + uyarı sebepleri listesi | ✅ |
| T180 | Bilinmeyen uyarı sebebi | ✅ |
| T181 | İlk uyarı: yetkiliye 1/2, oyuncuya açıklama ve sonraki mute süresi | ✅ |
| T182 | Uyarı oyuncunun ekranında başlık + ses olarak çıkar | ✅ |
| T183 | Ekran Folia uyumlu şekilde oyuncunun zamanlayıcısıyla gönderilir | ✅ |
| T184 | Uyarılan oyuncu susturulmaz, konuşmaya devam eder | ✅ |
| T185 | Yetkililere bildirim gider (bildirim izni olanlar) | ✅ |
| T186 | 30 saniye işlem kilidi: başka rehber aynı oyuncuyu uyaramaz | ✅ |
| T187 | Bekleme oyuncuya özeldir: başka oyuncu hemen uyarılabilir | ✅ |
| T188 | Bekleme süresi dolunca tekrar uyarılabilir | ✅ |
| T189 | Aynı anda 10 yetkili uyarırsa yalnızca biri geçer | ✅ |
| T190 | Muaf yetkili uyarılamaz | ✅ |
| T191 | Özel yetkili uyarı sebebi: izni olmayan kullanamaz ve listede görmez | ✅ |
| T192 | Tab: uyarı sebepleri tamamlanır | ✅ |
| T193 | Not kaydedilir, /cezagecmisi uyarı sayacını gösterir | ✅ |

## 15. Uyarı sayımı ve otomatik mute

| No | Test | Sonuç |
|---|---|---|
| T194 | Aynı sebepten 2. uyarı → otomatik mute (küfür: 4 saat) | ✅ |
| T195 | Otomatik mute'ta oyuncu bilgilendirilir ve mute ekranı çıkar | ✅ |
| T196 | Farklı sebeplerin uyarıları toplanmaz (küfür + hakaret = mute yok) | ✅ |
| T197 | Eşik 3 olan sebep (büyük harf): 1/3 → 2/3 → 3. uyarıda spam mute'u | ✅ |
| T198 | Otomatik mute, spam'in 'önce uyarı' adımını atlar (uyarı zaten verildi) | ✅ |
| T199 | Otomatik mute süresi mute sisteminin tekrar kurallarıyla artar (küfür geçmişi → 8 saat) | ✅ |
| T200 | Kategori ekstrası da uygulanır (hakaret mute geçmişi + küfür uyarıları → 8 saat) | ✅ |
| T201 | Susturmadan sonra sayım sıfırlanır: sonraki uyarı tekrar 1/2 | ✅ |
| T202 | 7 günden eski uyarı sayılmaz | ✅ |
| T203 | 6 günlük uyarı hâlâ sayılır → mute | ✅ |
| T204 | unutma-suresi config'den değişir (1 gün) | ✅ |
| T205 | /uyarikaldir: sayılan uyarılar kaldırılır, bekleme de sıfırlanır | ✅ |
| T206 | /uyarikaldir <oyuncu> <sebep> yalnızca o sebebi kaldırır | ✅ |
| T207 | /uyarikaldir: uyarısı yoksa bilgi verir; rehberin izni yoktur | ✅ |
| T208 | 'uzat' modunda zaten susturulmuş oyuncuda otomatik mute sona eklenir | ✅ |
| T209 | Varsayılan: susturulmuş oyuncuya uyarı da atılmaz | ✅ |
| T210 | /uyar spam sonrası /sustur spam doğrudan susturur (uyarı adımı atlanır) | ✅ |
| T211 | Yalnızca uyarı sebebi (mute-sebebi: yok) hiç susturmaz | ✅ |

## 16. Çevrimdışı uyarı ve ekran ayarları

| No | Test | Sonuç |
|---|---|---|
| T212 | Çevrimdışı oyuncu uyarılır, yetkiliye bilgi verilir, kayıt 'görülmedi' olur | ✅ |
| T213 | Girişte bekleyen uyarılar gösterilir ve görüldü işaretlenir | ✅ |
| T214 | Görülen uyarı sonraki girişte tekrar gösterilmez | ✅ |
| T215 | Çevrimdışıyken sınır dolarsa susturulur, girişte ikisini de görür | ✅ |
| T216 | Ekran yazısı ve sesi config'den değişir, 'ses: yok' sesi kapatır | ✅ |
| T217 | /sustur'un 'önce uyarı' adımı ekranda bağlı uyarının açıklamasıyla gösterilir | ✅ |
| T218 | Açıklaması olmayan uyarıda alt başlık boş tireyle bitmez | ✅ |
| T219 | Girişte gösterilen /sustur uyarısı da bağlı açıklamayı kullanır | ✅ |

## 17. Yeni oyuncu koruması

| No | Test | Sonuç |
|---|---|---|
| T220 | 1 saat oynamış oyuncuya /sustur küfür → yalnızca uyarı + ekran | ✅ |
| T221 | Yeni oyuncu aynı sebebi tekrar ederse normal susturulur | ✅ |
| T222 | 3 saatten fazla oynamış oyuncu doğrudan susturulur | ✅ |
| T223 | Ağır sebeplerde (ırkçılık) koruma uygulanmaz | ✅ |
| T224 | Koruma kapatılırsa yeni oyuncu da doğrudan susturulur | ✅ |
| T225 | Çevrimdışı yeni oyuncuya da uygulanır (istatistik dosyasından) | ✅ |
| T226 | Oynama süresi config'den değişir (10 dakika) | ✅ |

## 18. /cezasistemi uyari (oyun içi uyarı sebebi yönetimi)

| No | Test | Sonuç |
|---|---|---|
| T227 | Uyarı sebebi ekle → /uyar ile hemen kullanılır, uyarilar.yml'ye yazılır | ✅ |
| T228 | Mute sebebine bağlı yeni uyarı: 2. uyarıda o mute uygulanır | ✅ |
| T229 | Ekle: olmayan mute sebebi, kullanılan ad ve geçersiz anahtar reddedilir | ✅ |
| T230 | Ayarla mute-icin-uyari 3 → artık 3. uyarıda mute | ✅ |
| T231 | Ayarla mute-icin-uyari: geçersiz değerler (abc, 50, -1) reddedilir | ✅ |
| T232 | Ayarla mute-sebebi: başka sebebe bağlanır, 'yok' ile bağ kaldırılır | ✅ |
| T233 | Ayarla mesaj → sonraki uyarıda oyuncuya ve ekrana yansır | ✅ |
| T234 | Ayarla takma-adlar; başka uyarının adı reddedilir | ✅ |
| T235 | Ayarla isim / yetki; bilinmeyen alan reddedilir | ✅ |
| T236 | Uyarı sebebi sil → artık kullanılamaz, eski uyarılar geçmişte kalır | ✅ |
| T237 | Bağlı mute sebebi silinirse yenilemede uyarı verilir, uyarı mute'suz çalışır | ✅ |
| T238 | Tab: uyari alt komutları, alanlar ve mute sebepleri | ✅ |

## 19. Veritabanı geçişi (1.0.0 → 1.1.0)

| No | Test | Sonuç |
|---|---|---|
| T239 | Eski tabloya 'goruldu' sütunu eklenir, eski kayıtlar korunur | ✅ |
| T240 | Geçiş iki kez çalışsa da sorun çıkmaz | ✅ |
| T241 | Görüldü işareti kaydedilir | ✅ |

## 20. Bir suça tek ceza (1.2.0)

| No | Test | Sonuç |
|---|---|---|
| T242 | İki rehber art arda /sustur: ilki geçer, ikincisi reddedilir | ✅ |
| T243 | Reddedilen işlem oyuncuya ve yetkililere ikinci kez bildirilmez | ✅ |
| T244 | Uyarı + mute çakışması: rehber uyarınca diğeri aynı olaya mute atamaz | ✅ |
| T245 | Mute + uyarı çakışması: susturulan oyuncuya aynı anda uyarı da atılamaz | ✅ |
| T246 | /msustur da kilide tabidir | ✅ |
| T247 | Aynı anda 10 yetkili /sustur → tek mute | ✅ |
| T248 | Kilit kapalı olsa bile aynı anda 10 /sustur → tek mute (veritabanı sırası) | ✅ |
| T249 | Çevrimdışı oyuncuya aynı anda 10 /sustur (kilit kapalı) → tek mute | ✅ |
| T250 | Kilit süresi geçse de susturulmuş oyuncuya yeni ceza atılmaz | ✅ |
| T251 | Reddedilen girişim kilidi almaz: sonraki yetkili 'zaten susturulmuş' görür | ✅ |
| T252 | Susturulmuş oyuncuya /msustur reddedilir | ✅ |
| T253 | Susturulmuş oyuncuya 'önce uyarı' sebebi (spam) uyarı da kaydetmez | ✅ |
| T254 | /susturkaldir kilidi kaldırır: hatalı ceza hemen düzeltilebilir | ✅ |
| T255 | /uyarikaldir kilidi kaldırır | ✅ |
| T256 | Kilit oyuncuya özeldir: başka oyuncuya hemen işlem yapılabilir | ✅ |
| T257 | Ayar: islem-bekleme-suresi 'yok' kapatır, '2dk' değiştirir; aktif-susturmada 'uzat' okunur | ✅ |
