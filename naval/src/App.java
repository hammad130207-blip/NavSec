import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.rmi.registry.LocateRegistry;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class App {
    static Core core;
    static String key;

    public static void main(String[] args) throws Exception {
        Properties c = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("config.properties"))) { c.load(in); }
        String envKey = System.getenv("API_KEY");
        if (envKey == null || envKey.isBlank()) {
            System.err.println("ERROR: API_KEY environment variable is required.");
            System.exit(1);
        }
        key = envKey.trim();
        int port = Integer.parseInt(c.getProperty("port", "8080").trim());
        core = new Core(c);

        // Java RMI (local machine only)
        try {
            System.setProperty("java.rmi.server.hostname", "127.0.0.1");
            AccessService stub = (AccessService) UnicastRemoteObject.exportObject(core, 0,
                    null, a -> new ServerSocket(a, 50, InetAddress.getLoopbackAddress()));
            LocateRegistry.createRegistry(1099, null,
                    a -> new ServerSocket(a, 50, InetAddress.getLoopbackAddress())).rebind("AccessService", stub);
            System.out.println("RMI service ready on port 1099");
        } catch (Exception e) { System.out.println("RMI not started: " + e.getMessage()); }

        HttpServer s = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        s.createContext("/", App::handle);
        s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        s.start();

        System.out.println("Storage: " + core.storage());
        System.out.println("Dashboard on this laptop: http://localhost:" + port);
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
            if (n.isUp() && !n.isLoopback())
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address)
                        System.out.println("  Network address: " + a.getHostAddress() + "   (" + n.getDisplayName() + ")");
        System.out.println("Put the Wi-Fi address above into SERVER_IP in the ESP32 code.");
    }

    static void handle(HttpExchange x) throws IOException {
        try {
            String path = x.getRequestURI().getPath();
            boolean post = x.getRequestMethod().equals("POST");
            if (!post && (path.equals("/") || path.equals("/index.html"))) {
                send(x, 200, "text/html", Files.readString(Path.of("web", "index.html")));
            } else if (!post && path.equals("/api/data")) {
                if (!key.equals(x.getRequestHeaders().getFirst("X-API-Key"))) { send(x, 403, "text/plain", "BAD KEY"); return; }
                send(x, 200, "application/json", "{\"online\":" + core.online() + ",\"storage\":" + str(core.storage())
                        + ",\"lastUnknown\":" + str(core.lastUnknown()) + ",\"logs\":" + list(core.logs())
                        + ",\"personnel\":" + list(core.personnel()) + "}");
            } else if (post && path.startsWith("/api/")) {
                Map<String, String> f = form(new String(x.getRequestBody().readNBytes(4096), StandardCharsets.UTF_8));
                if (!key.equals(f.get("key"))) { send(x, 403, "text/plain", "BAD KEY"); return; }
                String zone = f.getOrDefault("zone", "Zone A");
                String out = "OK";
                switch (path) {
                    case "/api/scan" -> {
                        if (Core.uidOf(f.get("uid")).isEmpty()) throw new IllegalArgumentException("Missing UID");
                        if ("esp32".equals(f.get("source"))) core.heartbeat();
                        out = core.scan(f.get("uid"), zone);
                    }
                    case "/api/motion" -> {
                        if ("esp32".equals(f.get("source"))) core.heartbeat();
                        core.motion(zone);
                    }
                    case "/api/ping" -> core.heartbeat();
                    case "/api/person" -> core.addPerson(f.get("uid"), f.get("name"), f.get("rank"), f.get("level"));
                    case "/api/remove" -> core.removePerson(f.get("uid"));
                    default -> { send(x, 404, "text/plain", "Not found"); return; }
                }
                send(x, 200, "text/plain", out);
            } else {
                send(x, 404, "text/plain", "Not found");
            }
        } catch (IllegalArgumentException e) {
            send(x, 400, "text/plain", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            send(x, 500, "text/plain", "Server error");
        }
    }

    static Map<String, String> form(String body) {
        Map<String, String> m = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2)
                m.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8), URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return m;
    }

    static String str(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 32) b.append(' ');
            else b.append(ch);
        }
        return b.append('"').toString();
    }

    static String list(List<Map<String, String>> rows) {
        StringJoiner a = new StringJoiner(",", "[", "]");
        for (Map<String, String> r : rows) {
            StringJoiner o = new StringJoiner(",", "{", "}");
            r.forEach((k, v) -> o.add(str(k) + ":" + str(v)));
            a.add(o.toString());
        }
        return a.toString();
    }

    static void send(HttpExchange x, int code, String type, String body) throws IOException {
        if (x.getRequestMethod().equals("HEAD")) { x.sendResponseHeaders(code, -1); x.close(); return; }
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(code, b.length);
        try (OutputStream o = x.getResponseBody()) { o.write(b); }
    }
}
