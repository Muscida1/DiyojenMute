package tr.com.diyojennw.mute.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mesajlar (config.yml > mesajlar) MiniMessage biçimindedir: {@code "<onek><red><oyuncu> susturulamaz."}
 *
 * <ul>
 *   <li>Yer tutucular {@code <oyuncu>} gibi etiketlerdir. Değerleri biçimlendirmesiz (unparsed) eklenir:
 *       bir yetkilinin notuna yazdığı {@code <red>} gibi metinler mesajı bozamaz.</li>
 *   <li>{@code <onek>} config'teki "onek" mesajıdır (MiniMessage olarak işlenir).</li>
 *   <li>Eski sürümlerden kalan {@code &c}, {@code &#ff0000} ve {@code {oyuncu}} yazımları okunurken
 *       otomatik olarak MiniMessage'a çevrilir; eski config.yml dosyaları çalışmaya devam eder.</li>
 * </ul>
 */
public final class Messages {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern OLD_PLACEHOLDER = Pattern.compile("\\{([a-z0-9_-]+)}");
    private static final Pattern LEGACY = Pattern.compile("[&§]([0-9a-fk-orA-FK-OR]|#[0-9a-fA-F]{6})");

    private static final Map<Character, String> LEGACY_COLORS = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"), Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"), Map.entry('6', "gold"), Map.entry('7', "gray"),
            Map.entry('8', "dark_gray"), Map.entry('9', "blue"), Map.entry('a', "green"), Map.entry('b', "aqua"),
            Map.entry('c', "red"), Map.entry('d', "light_purple"), Map.entry('e', "yellow"), Map.entry('f', "white"));
    private static final Map<Character, String> LEGACY_DECORATIONS = Map.of(
            'k', "obfuscated", 'l', "bold", 'm', "strikethrough", 'n', "underlined", 'o', "italic");

    private final ConfigurationSection config;

    Messages(ConfigurationSection config) {
        this.config = config;
    }

    /**
     * config.yml > mesajlar.&lt;key&gt; mesajını işler. Örn: {@code get("muaf", "oyuncu", "Ali")}.
     * Değer bir {@link ComponentLike} ise (ör. başka bir mesaj) biçimiyle birlikte eklenir.
     */
    public Component get(String key, Object... placeholders) {
        // Varsayılansız okunur: anahtar config.yml'de yoksa (eski sürümden kalma dosya) jar içindeki varsayılan kullanılır
        String template = config.getString("mesajlar." + key);
        if (template == null) template = "<red>[eksik mesaj: " + key + "]";
        return render(template, placeholders);
    }

    /** Herhangi bir MiniMessage metnini (ör. ekran başlığı) yer tutucularla işler. */
    public Component render(String template, Object... placeholders) {
        List<TagResolver> resolvers = new ArrayList<>();
        String prefix = config.getString("mesajlar.onek");
        resolvers.add(Placeholder.component("onek", configText(prefix)));
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String name = String.valueOf(placeholders[i]);
            Object value = placeholders[i + 1];
            resolvers.add(value instanceof ComponentLike component
                    ? Placeholder.component(name, component)
                    : Placeholder.unparsed(name, String.valueOf(value)));
        }
        return MINI.deserialize(toMiniMessage(template), TagResolver.resolver(resolvers));
    }

    /** Konsol günlüğü ve veritabanı için düz metin. */
    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** Ayar dosyasındaki bir metni, içine başka yer tutucular eklemeden işler. */
    public static Component configText(String text) {
        return MINI.deserialize(toMiniMessage(text));
    }

    /** Eski yazımı ({@code &c}, {@code &#ff0000}, {@code {oyuncu}}) MiniMessage'a çevirir; MiniMessage metnine dokunmaz. */
    public static String toMiniMessage(String text) {
        if (text == null) return "";
        text = text.replace("\\n", "\n");
        text = OLD_PLACEHOLDER.matcher(text).replaceAll("<$1>");
        if (!LEGACY.matcher(text).find()) return text;

        StringBuilder out = new StringBuilder();
        Matcher m = LEGACY.matcher(text);
        boolean decorated = false;
        int last = 0;
        while (m.find()) {
            out.append(text, last, m.start());
            String code = m.group(1);
            if (code.startsWith("#")) {
                if (decorated) out.append("<reset>");
                decorated = false;
                out.append('<').append(code.toLowerCase()).append('>');
            } else {
                char c = Character.toLowerCase(code.charAt(0));
                if (LEGACY_COLORS.containsKey(c)) {
                    // Eski kodlarda renk, kalın/italik gibi biçimleri sıfırlar; MiniMessage'da bunu <reset> yapar
                    if (decorated) out.append("<reset>");
                    decorated = false;
                    out.append('<').append(LEGACY_COLORS.get(c)).append('>');
                } else if (c == 'r') {
                    out.append("<reset>");
                    decorated = false;
                } else {
                    out.append('<').append(LEGACY_DECORATIONS.get(c)).append('>');
                    decorated = true;
                }
            }
            last = m.end();
        }
        out.append(text.substring(last));
        return out.toString();
    }

    public static void send(CommandSender to, Component message) {
        if (to == null || message == null || plain(message).isBlank()) return;
        to.sendMessage(message);
    }
}
