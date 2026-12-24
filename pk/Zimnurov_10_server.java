// Зимнуров Ратмир, РПО 3/24
// Заготовка 10 — Биллинг связи «Абонент»
// Пара 15: расчёт отдельно от экрана

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Zimnurov_10_server {

    // Справочник ставок — ЦЕНЫ ТОЛЬКО ЗДЕСЬ (в файле расчёта)
    private static final Map<String, Integer> RATES = new HashMap<>();
    private static final String HISTORY_FILE = "history.txt";
    private static final String LOG_FILE = "log.txt";

    static {
        RATES.put("Голос", 2);
        RATES.put("Интернет", 8);
        RATES.put("SMS", 3);
        RATES.put("Роуминг", 25);
        RATES.put("Абонентская плата", 300);
    }

    public static void main(String[] args) throws IOException {
        int port = 8081;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // Главная страница: HTML формы + история
        server.createContext("/", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                String html = loadForm();
                String historyHtml = buildHistoryHtml();
                html = html.replace("<!--HISTORY-->", historyHtml);

                byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(200, bytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(bytes);
                os.close();
            }
        });

        // Расчёт
        server.createContext("/calc", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                Map<String, String> params = parseQuery(exchange.getRequestURI().getQuery());

                String employee = params.getOrDefault("employee", "").trim();
                String account = params.getOrDefault("account", "");
                String volumeStr = params.getOrDefault("volume", "");
                String tariff = params.getOrDefault("tariff", "");

                String result;
                if (inputAccepted(account, volumeStr, tariff)) {
                    int total = lineTotal(volumeStr, tariff);
                    result = showResult(total);
                    appendHistory(employee, account.trim(), volumeStr.trim(), tariff.trim(), result);
                    appendLog("[INFO] " + buildInfoBody(employee, account.trim(), volumeStr.trim(), tariff.trim(), result));
                } else {
                    result = showReject();
                    appendLog("[ERROR] " + buildErrorBody(employee, result));
                }
                sendText(exchange, result);
            }
        });

        // Очистить историю (журнал не стирается)
        server.createContext("/clear", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                clearHistory();
                appendLog("[INFO] " + formatPrefix("") + "— Очистить: история очищена, старые строки журнала на месте");
                sendText(exchange, "ok");
            }
        });

        server.start();
        System.out.println("Сервер запущен: http://localhost:" + port);
        System.out.println("Открой в браузере: http://localhost:" + port);
    }

    // ===== Функции логики =====

    private static boolean inputAccepted(String account, String volumeStr, String tariff) {
        if (account == null || account.trim().isEmpty()) return false;
        int volume;
        try {
            volume = Integer.parseInt(volumeStr.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (volume < 0) return false;
        return getPrice(tariff) != null;
    }

    private static int lineTotal(String volumeStr, String tariff) {
        int volume = Integer.parseInt(volumeStr.trim());
        int price = getPrice(tariff);
        int fee = RATES.get("Абонентская плата");
        return volume * price + fee;
    }

    private static String showResult(int total) {
        return "Начисление за период: " + total;
    }

    private static String showReject() {
        return "Ввод не принят";
    }

    private static Integer getPrice(String tariff) {
        if (tariff == null) return null;
        return RATES.get(normalizeTariff(tariff.trim()));
    }

    private static String normalizeTariff(String t) {
        String low = t.toLowerCase();
        if (low.equals("голос") || low.equals("golos")) return "Голос";
        if (low.equals("интернет") || low.equals("internet")) return "Интернет";
        if (low.equals("sms") || low.equals("смс")) return "SMS";
        if (low.equals("роуминг") || low.equals("rouming")) return "Роуминг";
        return t;
    }

    // ===== История =====

    private static void appendHistory(String employee, String account, String volume, String tariff, String result) {
        String time = now();
        String line;
        if (employee == null || employee.isEmpty()) {
            // Без сотрудника
            line = time + ", " + account + ", " + volume + ", " + tariff + " — " + result;
        } else {
            line = time + ", " + employee + ", " + account + ", " + volume + ", " + tariff + " — " + result;
        }
        try {
            Path path = Paths.get(HISTORY_FILE);
            Files.write(path, (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String buildHistoryHtml() {
        Path path = Paths.get(HISTORY_FILE);
        if (!Files.exists(path)) {
            return "<div class='history-empty'>История пуста</div>";
        }
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            if (lines.isEmpty()) {
                return "<div class='history-empty'>История пуста</div>";
            }
            StringBuilder sb = new StringBuilder();
            for (String line : lines) {
                if (!line.trim().isEmpty()) {
                    sb.append("<div class='history-line'>").append(escapeHtml(line)).append("</div>");
                }
            }
            return sb.toString();
        } catch (IOException e) {
            return "<div class='history-empty'>История пуста</div>";
        }
    }

    private static void clearHistory() {
        try {
            Files.write(Paths.get(HISTORY_FILE), new byte[0]);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // ===== Журнал =====

    private static String now() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
        return LocalDateTime.now().format(fmt);
    }

    // Префикс: время + сотрудник (если пустой — только время)
    private static String formatPrefix(String employee) {
        String time = now();
        if (employee == null || employee.isEmpty()) {
            return time + " ";
        }
        return time + ", " + employee + " ";
    }

    private static String buildInfoBody(String employee, String account, String volume, String tariff, String result) {
        String time = now();
        String body;
        if (employee == null || employee.isEmpty()) {
            body = time + ", " + account + ", " + volume + ", " + tariff + " — " + result;
        } else {
            body = time + ", " + employee + ", " + account + ", " + volume + ", " + tariff + " — " + result;
        }
        return body;
    }

    private static String buildErrorBody(String employee, String result) {
        String time = now();
        if (employee == null || employee.isEmpty()) {
            return time + " — " + result;
        }
        return time + ", " + employee + " — " + result;
    }

    private static void appendLog(String line) {
        try {
            Path path = Paths.get(LOG_FILE);
            Files.write(path, (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String loadForm() throws IOException {
        return new String(Files.readAllBytes(Paths.get("Zimnurov_10_forma_3.html")), StandardCharsets.UTF_8);
    }

    private static void sendText(HttpExchange exchange, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null) return map;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            try {
                String key = URLDecoder.decode(kv[0], "UTF-8");
                String value = kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : "";
                map.put(key, value);
            } catch (Exception ignored) {}
        }
        return map;
    }
}