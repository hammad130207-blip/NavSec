import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Access rules + storage. Uses MySQL (JDBC) if db.url is set, otherwise local files. */
public class Core implements AccessService {
    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Path PEOPLE = Path.of("data", "personnel.tsv");
    private static final Path LOGS = Path.of("data", "logs.tsv");
    private static final String[] P = {"uid", "name", "rank", "level"};
    private static final String[] L = {"time", "uid", "name", "zone", "status", "message"};

    private final Map<String, Map<String, String>> people = new LinkedHashMap<>();
    private final LinkedList<Map<String, String>> logs = new LinkedList<>(); // newest first
    private final Deque<Long> invalid = new ArrayDeque<>();
    private Connection db;
    private final String url, user, pass;
    private String lastUnknown = "";
    private long lastSeen = 0;

    public Core(Properties c) throws Exception {
        url = c.getProperty("db.url", "").trim();
        user = c.getProperty("db.user", "root").trim();
        pass = c.getProperty("db.password", "").trim();
        if (url.isEmpty()) {
            Files.createDirectories(PEOPLE.getParent());
            for (Map<String, String> m : read(PEOPLE, P)) people.put(m.get("uid"), m);
            for (Map<String, String> m : read(LOGS, L)) logs.addFirst(m);
            while (logs.size() > 500) logs.removeLast();
        } else {
            try (Statement s = db().createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS personnel(uid VARCHAR(32) PRIMARY KEY, name VARCHAR(80), "
                        + "person_rank VARCHAR(40), access_level VARCHAR(20))");
                s.execute("CREATE TABLE IF NOT EXISTS access_log(id INT AUTO_INCREMENT PRIMARY KEY, event_time VARCHAR(20), "
                        + "uid VARCHAR(32), name VARCHAR(80), zone VARCHAR(60), status VARCHAR(20), message VARCHAR(160))");
                try (ResultSet r = s.executeQuery("SELECT * FROM personnel")) {
                    while (r.next()) people.put(r.getString(1), row(P, r.getString(1), r.getString(2), r.getString(3), r.getString(4)));
                }
                try (ResultSet r = s.executeQuery("SELECT * FROM access_log ORDER BY id DESC LIMIT 500")) {
                    while (r.next()) logs.add(row(L, r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7)));
                }
            }
        }
    }

    public String storage() { return url.isEmpty() ? "Local files" : "MySQL"; }

    private Connection db() throws SQLException {
        if (db == null || !db.isValid(2)) db = DriverManager.getConnection(url, user, pass);
        return db;
    }

    private static Map<String, String> row(String[] keys, String... v) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < keys.length; i++) m.put(keys[i], i < v.length && v[i] != null ? v[i] : "");
        return m;
    }

    private static List<Map<String, String>> read(Path p, String[] keys) throws IOException {
        List<Map<String, String>> out = new ArrayList<>();
        if (Files.exists(p))
            for (String line : Files.readAllLines(p, StandardCharsets.UTF_8))
                if (!line.isBlank()) out.add(row(keys, line.split("\t", -1)));
        return out;
    }

    static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("\\p{Cntrl}", " ").trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    static String uidOf(String s) {
        return clean(s, 40).replaceAll("[^0-9A-Fa-f]", "").toUpperCase();
    }

    private void log(String uid, String name, String zone, String status, String msg) {
        Map<String, String> m = row(L, LocalDateTime.now(ZoneId.of("Asia/Kolkata")).format(F), uid, name, zone, status, msg);
        logs.addFirst(m);
        if (logs.size() > 500) logs.removeLast();
        try {
            if (url.isEmpty()) {
                Files.writeString(LOGS, String.join("\t", m.values()) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } else {
                update("INSERT INTO access_log(event_time,uid,name,zone,status,message) VALUES(?,?,?,?,?,?)", m.values().toArray(new String[0]));
            }
        } catch (Exception e) { System.err.println("Save failed: " + e.getMessage()); }
    }

    private void update(String sql, String... args) throws SQLException {
        try (PreparedStatement s = db().prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setString(i + 1, args[i]);
            s.executeUpdate();
        }
    }

    public synchronized String scan(String uid, String zone) {
        uid = uidOf(uid);
        zone = clean(zone, 60);
        Map<String, String> p = people.get(uid);
        if (p != null) {
            invalid.clear();
            log(uid, p.get("name"), zone, "GRANTED", "Access granted");
            return "GRANTED";
        }
        lastUnknown = uid;
        long now = System.currentTimeMillis();
        invalid.add(now);
        while (!invalid.isEmpty() && now - invalid.peek() > 60_000) invalid.poll();
        boolean critical = invalid.size() >= 3;
        log(uid, "Unknown", zone, critical ? "CRITICAL" : "DENIED",
                critical ? "Repeated invalid attempts" : "Unregistered card");
        return critical ? "CRITICAL" : "DENIED";
    }

    public synchronized void motion(String zone) {
        log("", "-", clean(zone, 60), "INTRUSION", "Motion detected without valid card");
    }

    public synchronized void addPerson(String uid, String name, String rank, String level) throws Exception {
        uid = uidOf(uid);
        name = clean(name, 80);
        if (uid.isEmpty() || name.isEmpty()) throw new IllegalArgumentException("UID and name are required");
        Map<String, String> m = row(P, uid, name, clean(rank, 40), clean(level, 20));
        if (!url.isEmpty()) update("REPLACE INTO personnel VALUES(?,?,?,?)", m.values().toArray(new String[0]));
        people.put(uid, m);
        savePeople();
        if (uid.equals(lastUnknown)) lastUnknown = "";
    }

    public synchronized void removePerson(String uid) throws Exception {
        uid = uidOf(uid);
        if (!url.isEmpty()) update("DELETE FROM personnel WHERE uid=?", uid);
        people.remove(uid);
        savePeople();
    }

    private void savePeople() throws IOException {
        if (!url.isEmpty()) return;
        List<String> lines = new ArrayList<>();
        for (Map<String, String> m : people.values()) lines.add(String.join("\t", m.values()));
        Files.write(PEOPLE, lines, StandardCharsets.UTF_8);
    }

    public synchronized void heartbeat() { lastSeen = System.currentTimeMillis(); }
    public synchronized boolean online() { return System.currentTimeMillis() - lastSeen < 12_000; }
    public synchronized String lastUnknown() { return lastUnknown; }
    public synchronized List<Map<String, String>> logs() { return new ArrayList<>(logs); }
    public synchronized List<Map<String, String>> personnel() { return new ArrayList<>(people.values()); }
}
