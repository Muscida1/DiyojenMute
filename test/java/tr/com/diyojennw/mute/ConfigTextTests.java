package tr.com.diyojennw.mute;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Predicate;

import static tr.com.diyojennw.mute.TestKit.*;

final class ConfigTextTests {

    private ConfigTextTests() {}

    static void run() {
        group("21. Config metinlerinde MiniMessage");

        test("Sebep ve kategori adları sohbette biçimli görünür", () -> {
            start(null, reasons -> {
                put(reasons, "kategoriler.saygi.isim", "&aSaygı");
                put(reasons, "kategoriler.saygi.sebepler.kufur.isim", "<red>Küfür");
            });
            TestPlayer ali = oyuncu("Ali");
            TestPlayer staff = rehber("Rehber");
            join(ali);
            cmd(staff, "sustur");
            assertStyle(staff.components, "Saygı", style -> style.color() == NamedTextColor.GREEN);

            cmd(staff, "sustur", "Ali", "küfür");
            contains(ali.messages, "Sebep: Küfür");
            notContains(ali.messages, "<red>");
            assertStyle(ali.components, "Küfür", style -> style.color() == NamedTextColor.RED);

            ali.components.clear();
            noChat(ali);
            assertStyle(ali.components, "Küfür", style -> style.color() == NamedTextColor.RED);
        });

        test("Uyarı açıklaması sohbet ve ekran başlığında kalın görünür", () -> {
            start(null, null, warns -> {
                put(warns, "sebepler.kufur.isim", "<green>Küfür Uyarısı");
                put(warns, "sebepler.kufur.mesaj", "<bold>Kurallara uy");
            });
            TestPlayer ali = oyuncu("Ali");
            join(ali);
            cmd(rehber("Rehber"), "uyar", "Ali", "kufur");
            contains(ali.messages, "Kurallara uy");
            notContains(ali.messages, "<bold>");
            assertStyle(ali.components, "Küfür Uyarısı", style -> style.color() == NamedTextColor.GREEN);
            assertStyle(ali.components, "Kurallara uy", style -> style.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE);
            assertStyle(List.of(ali.titleObjects.getLast().subtitle()), "Kurallara uy",
                    style -> style.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE);
        });

        test("Yetkilinin notu ve manuel susturma sebebi aynen görünür", () -> {
            start(config -> put(config, "mesajlar.gecmis-satir", "<sebep> <not>"), null);
            TestPlayer ali = oyuncu("Ali");
            TestPlayer veli = oyuncu("Veli");
            TestPlayer staff = admin("Admin");
            join(ali);
            join(veli);
            cmd(staff, "sustur", "Ali", "kufur", "<red>x");
            cmd(staff, "cezagecmisi", "Ali");
            contains(staff.take(), "Küfür <red>x");

            cmd(staff, "msustur", "Veli", "10dk", "<red>x");
            contains(veli.take(), "Sebep: <red>x");
            noChat(veli);
            contains(veli.take(), "Sebep: <red>x");
            cmd(staff, "cezagecmisi", "Veli");
            contains(staff.take(), "<red>x");
        });

        test("Biçimli sebep adları düz metinle bulunur ve tamamlanır", () -> {
            start(null, reasons -> put(reasons, "kategoriler.saygi.sebepler.hakaret.isim", "<red>Aşağılama"),
                    warns -> put(warns, "sebepler.spam.isim", "<gold>Taşkınlık"));
            TestPlayer staff = rehber("Rehber");
            eq(plugin.settings().findReason("aşağılama").key(), "hakaret");
            eq(plugin.settings().findWarnReason("taşkınlık").key(), "spam");
            eq(tab(staff, "sustur", "Ali", "aşa"), List.of("hakaret"));
            eq(tab(staff, "uyar", "Ali", "taş"), List.of("spam"));
        });

        test("Veritabanı ve günlükte config sebep adları düz metindir", () -> {
            start(null, reasons -> put(reasons, "kategoriler.saygi.sebepler.kufur.isim", "<red>Küfür"),
                    warns -> put(warns, "sebepler.spam.isim", "<bold>Taşkınlık"));
            TestPlayer ali = oyuncu("Ali");
            TestPlayer veli = oyuncu("Veli");
            TestPlayer staff = rehber("Rehber");
            join(ali);
            join(veli);
            cmd(staff, "sustur", "Ali", "kufur");
            cmd(staff, "uyar", "Veli", "spam");
            quit(ali);
            quit(veli);
            eq(history(ali.getUniqueId()).getFirst().reasonName(), "Küfür");
            eq(history(veli.getUniqueId()).getFirst().reasonName(), "Taşkınlık");
            contains(JavaPlugin.LOG, "Küfür");
            contains(JavaPlugin.LOG, "Taşkınlık");
            notContains(JavaPlugin.LOG, "<red>");
            notContains(JavaPlugin.LOG, "<bold>");
        });
    }

    private static void noChat(TestPlayer player) {
        yes(!PluginTests.chat(player), "susturulan oyuncu sohbet edebildi");
    }

    private static void assertStyle(List<Component> messages, String text, Predicate<Style> expected) {
        yes(messages.stream().anyMatch(message -> hasStyle(message, Style.empty(), text, expected)),
                "'" + text + "' beklenen biçimle bulunamadı");
    }

    private static boolean hasStyle(Component component, Style parent, String text, Predicate<Style> expected) {
        Style style = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (component instanceof TextComponent part && part.content().contains(text) && expected.test(style)) return true;
        return component.children().stream().anyMatch(child -> hasStyle(child, style, text, expected));
    }
}
