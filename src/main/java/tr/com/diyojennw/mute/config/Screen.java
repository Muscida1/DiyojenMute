package tr.com.diyojennw.mute.config;

/**
 * Oyuncunun ekranında gösterilen başlık + ses (config.yml > uyari-sistemi > ekran / mute-ekrani).
 * Başlık metinleri MiniMessage'dır; süreler tick cinsindendir.
 */
public record Screen(String title, String subtitle, String subtitleNoMessage, int fadeIn, int stay, int fadeOut,
                     String sound, float volume, float pitch) {}
