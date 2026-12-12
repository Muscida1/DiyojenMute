package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.command.*;
import tr.com.diyojennw.mute.config.*;
import tr.com.diyojennw.mute.listener.*;
import tr.com.diyojennw.mute.model.*;
import tr.com.diyojennw.mute.service.*;
import tr.com.diyojennw.mute.storage.*;
import tr.com.diyojennw.mute.util.*;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;
import tr.com.diyojennw.mute.service.Punisher.Target;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Tüm testleri çalıştırır, sonucu konsola ve test-raporu.md dosyasına yazar. */
public final class TestRunner {

    public static void main(String[] args) throws Exception {
        UnitTests.run();
        PluginTests.run();
        WarnTests.run();
        LockTests.run();
        ConfigTextTests.run();

        long ok = TestKit.RESULTS.stream().filter(TestKit.Outcome::ok).count();
        long fail = TestKit.RESULTS.size() - ok;
        System.out.println("\nSONUÇ: " + TestKit.RESULTS.size() + " test, " + ok + " geçti, " + fail + " başarısız");

        Path report = Path.of(args.length > 0 ? args[0] : "test-raporu.md");
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(report, StandardCharsets.UTF_8))) {
            w.println("# DiyojenMute test raporu");
            w.println();
            w.println("Tarih: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")));
            w.println();
            w.println("Sonuç: **" + TestKit.RESULTS.size() + " test, " + ok + " geçti, " + fail + " başarısız**");
            String group = "";
            for (TestKit.Outcome o : TestKit.RESULTS) {
                if (!o.group().equals(group)) {
                    group = o.group();
                    w.println();
                    w.println("## " + group);
                    w.println();
                    w.println("| No | Test | Sonuç |");
                    w.println("|---|---|---|");
                }
                w.println("| " + o.id() + " | " + o.name().replace("|", "\\|") + " | " + (o.ok() ? "✅" : "❌ " + o.error().replace("|", "\\|")) + " |");
            }
        }
        System.exit(fail == 0 ? 0 : 1);
    }
}
