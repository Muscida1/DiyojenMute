package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.util.Text;

import org.bukkit.command.CommandSender;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** /cezasistemi alt komutlarını ve tab tamamlamayı yönlendirir. */
public final class AdminCommand extends BaseCommand {
    private final AdminEdits edits;

    public AdminCommand(DiyojenMute plugin) {
        super(plugin);
        this.edits = new AdminEdits(plugin);
    }

    @Override
    protected String permission(String command) {
        return "diyojenmute.admin";
    }

    @Override
    protected void execute(CommandSender sender, String command, String[] args, Settings s) {
        String sub = args.length > 0 ? Text.fold(args[0]) : "";
        String action = args.length > 1 ? Text.fold(args[1]) : "";
        File reasons = plugin.reasonsFile();
        File warns = plugin.warnsFile();

        switch (sub + " " + action) {
            case "kategori ekle"   -> edits.edit(sender, args, 4, reasons, y -> CategoryEditor.add(y, args, s));
            case "kategori ayarla" -> edits.edit(sender, args, 5, reasons, y -> CategoryEditor.setField(y, args, s));
            case "kategori sil"    -> edits.edit(sender, args, 3, reasons, y -> CategoryEditor.remove(y, args, s));
            case "sebep ekle"      -> edits.edit(sender, args, 6, reasons, y -> ReasonEditor.add(y, args, s));
            case "sebep ayarla"    -> edits.edit(sender, args, 5, reasons, y -> ReasonEditor.setField(y, args, s));
            case "sebep sil"       -> edits.edit(sender, args, 3, reasons, y -> ReasonEditor.remove(y, args, s));
            case "uyari ekle"      -> edits.edit(sender, args, 5, warns, y -> WarningEditor.add(y, args, s));
            case "uyari ayarla"    -> edits.edit(sender, args, 5, warns, y -> WarningEditor.setField(y, args, s));
            case "uyari sil"       -> edits.edit(sender, args, 3, warns, y -> WarningEditor.remove(y, args, s));
            default -> {
                if (sub.equals("yenile")) edits.reload(sender);
                else if (sub.equals("kayitsil")) deleteRecord(sender, args, s);
                else Messages.send(sender, s.msg("admin-yardim"));
            }
        }
    }

    private void deleteRecord(CommandSender sender, String[] args, Settings s) {
        long id;
        try {
            id = Long.parseLong(args.length > 1 ? args[1].replace("#", "") : "");
        } catch (NumberFormatException e) {
            Messages.send(sender, s.msg("admin-yardim"));
            return;
        }
        plugin.service().run(() -> plugin.service().deleteRecord(id))
                .thenAccept(r -> Messages.send(sender, r.isPresent()
                        ? s.msg("kayit-silindi", "id", id, "oyuncu", r.get().playerName())
                        : s.msg("kayit-yok", "id", id)))
                .exceptionally(e -> { Messages.send(sender, s.msg("veritabani-hatasi")); return null; });
    }

    @Override
    protected List<String> suggestions(CommandSender sender, String command, String[] args, Settings s) {
        if (args.length == 1) return List.of("yenile", "kategori", "sebep", "uyari", "kayitsil");
        String sub = Text.fold(args[0]);
        if (!List.of("kategori", "sebep", "uyari").contains(sub)) return List.of();
        if (args.length == 2) return List.of("ekle", "ayarla", "sil");

        String action = Text.fold(args[1]);
        String field = args.length > 3 ? Text.fold(args[3]) : "";
        List<String> categories = List.copyOf(s.categories().keySet());
        List<String> reasons = s.categories().values().stream().flatMap(c -> c.reasons().keySet().stream()).toList();
        List<String> reasonsOrNone = new ArrayList<>(reasons);
        reasonsOrNone.add("yok");

        return switch (sub + " " + action + " " + args.length) {
            case "kategori ayarla 3", "kategori sil 3" -> categories;
            case "kategori ayarla 4" -> CategoryEditor.CATEGORY_FIELDS;
            case "sebep ekle 3" -> categories;
            case "sebep ayarla 3", "sebep sil 3" -> reasons;
            case "sebep ayarla 4" -> ReasonEditor.REASON_FIELDS;
            case "sebep ekle 5" -> List.of("10dk", "1sa", "2sa", "12sa", "1g", "sinirsiz");
            case "sebep ayarla 5" -> switch (field) {
                case "tekrar" -> List.of("x2", "x3", "+30dk", "+1sa", "yok");
                case "once-uyari" -> List.of("evet", "hayir");
                case "kategori" -> categories;
                case "sure", "maksimum" -> List.of("1sa", "12sa", "1g", "7g", "30g", "yok");
                default -> List.of();
            };
            case "uyari ayarla 3", "uyari sil 3" -> List.copyOf(s.warnReasons().keySet());
            case "uyari ekle 4" -> reasonsOrNone;
            case "uyari ayarla 4" -> WarningEditor.WARN_FIELDS;
            case "uyari ayarla 5" -> switch (field) {
                case "mute-sebebi" -> reasonsOrNone;
                case "mute-icin-uyari" -> List.of("1", "2", "3", "0");
                default -> List.of();
            };
            default -> List.of();
        };
    }
}
