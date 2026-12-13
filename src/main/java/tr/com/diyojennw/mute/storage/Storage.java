package tr.com.diyojennw.mute.storage;

import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * SQLite / MySQL kayıt deposu.
 * Bütün metotlar yalnızca MuteService'in tek veritabanı iş parçacığından çağrılır.
 */
public final class Storage implements AutoCloseable {

    private static final String TABLE = "diyojen_cezalar";
    private static final String COLUMNS = "id, oyuncu_uuid, oyuncu_adi, tur, sebep, kategori, sebep_adi, yetkili, aciklama, baslangic, bitis, kaldiran, kaldirilma, goruldu";

    private final String url, user, password;
    private final boolean mysql;
    private Connection connection;

    public Storage(String url, String user, String password, boolean mysql) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.mysql = mysql;
    }

    public void open() throws SQLException {
        try (Statement st = connection().createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE + " ("
                    + (mysql ? "id BIGINT AUTO_INCREMENT PRIMARY KEY," : "id INTEGER PRIMARY KEY AUTOINCREMENT,")
                    + "oyuncu_uuid VARCHAR(36) NOT NULL,"
                    + "oyuncu_adi VARCHAR(32),"
                    + "tur VARCHAR(16) NOT NULL,"
                    + "sebep VARCHAR(64),"
                    + "kategori VARCHAR(64),"
                    + "sebep_adi VARCHAR(255),"
                    + "yetkili VARCHAR(64),"
                    + "aciklama VARCHAR(255),"
                    + "baslangic BIGINT NOT NULL,"
                    + "bitis BIGINT NOT NULL,"
                    + "kaldiran VARCHAR(64),"
                    + "kaldirilma BIGINT NOT NULL DEFAULT 0,"
                    + "goruldu INT NOT NULL DEFAULT 1"
                    + (mysql ? ", INDEX idx_diyojen_cezalar_uuid (oyuncu_uuid)) DEFAULT CHARSET=utf8mb4" : ")"));
            if (!mysql) st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_diyojen_cezalar_uuid ON " + TABLE + " (oyuncu_uuid)");
        }
        migrate();
    }

    /** 1.0.0'da oluşturulmuş tablolara yeni sütunları ekler. */
    private void migrate() throws SQLException {
        try (Statement st = connection().createStatement()) {
            st.executeQuery("SELECT goruldu FROM " + TABLE + " WHERE 1 = 0").close();
        } catch (SQLException missingColumn) {
            try (Statement st = connection().createStatement()) {
                st.executeUpdate("ALTER TABLE " + TABLE + " ADD COLUMN goruldu INT NOT NULL DEFAULT 1");
            }
        }
    }

    public List<Punishment> load(UUID player) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("SELECT " + COLUMNS + " FROM " + TABLE + " WHERE oyuncu_uuid = ? ORDER BY id")) {
            ps.setString(1, player.toString());
            List<Punishment> list = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(read(rs));
            }
            return list;
        }
    }

    public Optional<Punishment> byId(long id) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("SELECT " + COLUMNS + " FROM " + TABLE + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        }
    }

    public Punishment insert(Punishment p) throws SQLException {
        String sql = "INSERT INTO " + TABLE + " (oyuncu_uuid, oyuncu_adi, tur, sebep, kategori, sebep_adi, yetkili, aciklama, baslangic, bitis, kaldiran, kaldirilma, goruldu)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, p.player().toString());
            ps.setString(2, p.playerName());
            ps.setString(3, p.type().name());
            ps.setString(4, p.reasonKey());
            ps.setString(5, p.categoryKey());
            ps.setString(6, p.reasonName());
            ps.setString(7, p.staff());
            ps.setString(8, p.note());
            ps.setLong(9, p.start());
            ps.setLong(10, p.end());
            ps.setString(11, p.removedBy());
            ps.setLong(12, p.removedAt());
            ps.setInt(13, p.seen() ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? p.withId(keys.getLong(1)) : p;
            }
        }
    }

    public void markRemoved(long id, String by, long at) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("UPDATE " + TABLE + " SET kaldiran = ?, kaldirilma = ? WHERE id = ?")) {
            ps.setString(1, by);
            ps.setLong(2, at);
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public void markSeen(long id) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("UPDATE " + TABLE + " SET goruldu = 1 WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public void delete(long id) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("DELETE FROM " + TABLE + " WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private static Punishment read(ResultSet rs) throws SQLException {
        return new Punishment(rs.getLong("id"), UUID.fromString(rs.getString("oyuncu_uuid")), rs.getString("oyuncu_adi"),
                Type.valueOf(rs.getString("tur")), nonNull(rs.getString("sebep")), nonNull(rs.getString("kategori")),
                nonNull(rs.getString("sebep_adi")), nonNull(rs.getString("yetkili")), nonNull(rs.getString("aciklama")),
                rs.getLong("baslangic"), rs.getLong("bitis"), rs.getString("kaldiran"), rs.getLong("kaldirilma"), rs.getInt("goruldu") != 0);
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    /** Bağlantı kopmuşsa (MySQL zaman aşımı vb.) yeniden bağlanır. */
    private Connection connection() throws SQLException {
        if (connection == null || !connection.isValid(2)) {
            if (connection != null) try { connection.close(); } catch (SQLException ignored) {}
            connection = mysql ? DriverManager.getConnection(url, user, password) : DriverManager.getConnection(url);
        }
        return connection;
    }

    @Override
    public void close() {
        if (connection != null) try { connection.close(); } catch (SQLException ignored) {}
    }
}
