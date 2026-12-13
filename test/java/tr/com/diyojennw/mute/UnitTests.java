package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.model.RepeatRule;
import tr.com.diyojennw.mute.util.Text;

import java.util.Arrays;
import java.util.List;

import static tr.com.diyojennw.mute.TestKit.*;

/** Sunucudan bağımsız birim testleri: süre/metin, tekrar kuralı, ayarlar, hesaplama, veritabanı, servis. */
final class UnitTests {

    private UnitTests() {}

    static void run() throws Exception {
        textTests();
        ruleTests();
        SettingsTests.settingsTests();
        PenaltyCalculatorTests.calculatorTests();
        StorageTests.storageTests();
        StorageTests.serviceTests();
    }

    // =====================================================================
    static void textTests() {
        group("1. Süre ve metin işleme (Text)");
        test("'1sa30dk' = 90 dakika", () -> eq(Text.parseDuration("1sa30dk"), 90 * MIN));
        test("İngilizce kısaltmalar: 10m, 2h, 3d, 1w", () -> {
            eq(Text.parseDuration("10m"), 10 * MIN);
            eq(Text.parseDuration("2h"), 2 * HOUR);
            eq(Text.parseDuration("3d"), 3 * DAY);
            eq(Text.parseDuration("1w"), 7 * DAY);
        });
        test("Türkçe uzun yazım ve büyük harf: '1GÜN', '2 saat'", () -> {
            eq(Text.parseDuration("1GÜN"), DAY);
            eq(Text.parseDuration("2 saat"), 2 * HOUR);
        });
        test("Sınırsız yazımları: sinirsiz, Sınırsız, kalici, -1", () -> {
            for (String s : List.of("sinirsiz", "Sınırsız", "kalici", "-1")) eq(Text.parseDuration(s), Text.PERMANENT);
        });
        test("Geçersiz süreler null döner: abc, 1sa30, 0dk, 5x, boş, null", () -> {
            for (String s : Arrays.asList("abc", "1sa30", "0dk", "5x", "", null)) eq(Text.parseDuration(s), null);
        });
        test("Biçimlendirme: 2 saat 30 dakika", () -> eq(Text.formatDuration(150 * MIN), "2 saat 30 dakika"));
        test("Biçimlendirme: 1 gün 3 saat", () -> eq(Text.formatDuration(DAY + 3 * HOUR), "1 gün 3 saat"));
        test("Biçimlendirme: saniye yalnızca kısa sürelerde görünür", () -> {
            eq(Text.formatDuration(45 * SEC), "45 saniye");
            eq(Text.formatDuration(2 * MIN + 5 * SEC), "2 dakika 5 saniye");
            eq(Text.formatDuration(HOUR + 30 * SEC), "1 saat");
        });
        test("Kalan süre yukarı yuvarlanır (5sa 59dk 59.99sn → 6 saat)", () -> eq(Text.formatDuration(6 * HOUR - 10), "6 saat"));
        test("Biçimlendirme: sınırsız", () -> eq(Text.formatDuration(Text.PERMANENT), "Sınırsız"));
        test("Türkçe karakter sadeleştirme: 'ÇĞIİÖŞÜ çğıiöşü' ", () -> eq(Text.fold("ÇĞIİÖŞÜ çğıiöşü"), "cgiiosu cgiiosu"));
        test("compact / key dönüşümleri", () -> {
            eq(Text.compact("Sansürlü-Küfür"), "sansurlukufur");
            eq(Text.key("Sansürlü Küfür"), "sansurlu-kufur");
            eq(Text.key("Ses_Kaydı"), "ses-kaydi");
        });
        test("Eski renk kodu → MiniMessage: &a → <green>, bilinmeyen &z olduğu gibi kalır", () -> {
            eq(Messages.toMiniMessage("&aYeşil &zX"), "<green>Yeşil &zX");
            eq(Messages.toMiniMessage("&L kalın"), "<bold> kalın");
        });
        test("Eski HEX renk: &#FF0000 → <#ff0000>", () -> eq(Messages.toMiniMessage("&#FF0000X"), "<#ff0000>X"));
        test("Kalın sonrası renk değişince biçim sıfırlanır (eski davranış)", () ->
                eq(Messages.toMiniMessage("&c&lHata &7açıklama"), "<red><bold>Hata <reset><gray>açıklama"));
        test("Eski {yer_tutucu} → <yer_tutucu>", () -> eq(Messages.toMiniMessage("{onek}{oyuncu} - {sure}"), "<onek><oyuncu> - <sure>"));
        test("MiniMessage metnine dokunulmaz", () ->
                eq(Messages.toMiniMessage("<gradient:red:gold>Ceza</gradient> <#123456>x"), "<gradient:red:gold>Ceza</gradient> <#123456>x"));
        test("MiniMessage → düz metin", () ->
                eq(Messages.plain(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(Messages.toMiniMessage("&c&lHata &#123456x"))), "Hata x"));
    }

    // =====================================================================
    static void ruleTests() {
        group("2. Tekrar kuralı (x2, +1sa, yok)");
        test("x3: 10dk, 2 tekrar → 90dk", () -> eq(RepeatRule.parse("x3").apply(10 * MIN, 2), 90 * MIN));
        test("+1sa: 2sa, 2 tekrar → 4sa", () -> eq(RepeatRule.parse("+1sa").apply(2 * HOUR, 2), 4 * HOUR));
        test("yok / boş / 0: süre artmaz", () -> {
            for (String s : Arrays.asList("yok", "", "0", null)) eq(RepeatRule.parse(s).apply(2 * HOUR, 5), 2 * HOUR);
        });
        test("Ondalık çarpan: x1.5 ve x1,5", () -> {
            eq(RepeatRule.parse("x1.5").apply(2 * HOUR, 1), 3 * HOUR);
            eq(RepeatRule.parse("x1,5").apply(2 * HOUR, 1), 3 * HOUR);
        });
        test("Yarım tekrar: x2 ile 0.5 tekrar = √2 kat", () -> eq(RepeatRule.parse("x2").apply(100 * MIN, 0.5), Math.round(100 * MIN * Math.sqrt(2))));
        test("Geçersiz kurallar null: x0.5, xabc, +abc, abc, 2x", () -> {
            for (String s : List.of("x0.5", "xabc", "+abc", "abc", "2x")) eq(RepeatRule.parse(s), null);
        });
        test("Açıklama metinleri: x3, +1 saat, yok", () -> {
            eq(RepeatRule.parse("x3").describe(), "x3");
            eq(RepeatRule.parse("+1sa").describe(), "+1 saat");
            eq(RepeatRule.parse("yok").describe(), "yok");
            eq(RepeatRule.parse("x1.5").describe(), "x1.5");
        });
    }

}
