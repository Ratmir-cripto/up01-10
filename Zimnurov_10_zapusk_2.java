// Зимнуров Ратмир, РПО 3/24
// Заготовка 10 — Биллинг «Абонент»
// HTML-окно + Java-расчёт

import java.awt.Desktop;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Zimnurov_10_zapusk_2 {

    public static void main(String[] args) throws IOException {
        int port = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // Главная страница — HTML-окно
        server.createContext("/", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                String html = getHtml();
                byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(200, bytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(bytes);
                os.close();
            }
        });

        // API расчёта — сюда HTML отправляет строку
        server.createContext("/calc", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                String query = exchange.getRequestURI().getQuery();
                String line = "";
                if (query != null && query.startsWith("line=")) {
                    line = java.net.URLDecoder.decode(query.substring(5), "UTF-8");
                }

                String result = calculate(line);

                byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
                exchange.sendResponseHeaders(200, bytes.length);
                OutputStream os = exchange.getResponseBody();
                os.write(bytes);
                os.close();
            }
        });

        server.start();
        System.out.println("Сервер запущен: http://localhost:" + port);
        System.out.println("Открой в браузере: http://localhost:" + port);

        // Автоматически открыть браузер
        try {
            Desktop.getDesktop().browse(new java.net.URI("http://localhost:" + port));
        } catch (Exception e) {
            System.out.println("Открой ссылку вручную: http://localhost:" + port);
        }
    }

    private static String calculate(String line) {
        if (line == null) return "Ввод не принят";
        line = line.trim();
        if (line.isEmpty()) return "Ввод не принят";
        if (line.charAt(0) == '\uFEFF') line = line.substring(1);

        String[] parts = line.split(";", -1);
        if (parts.length != 3) return "Ввод не принят";

        String account = parts[0].trim();
        String volumeStr = parts[1].trim();
        String tariff = parts[2].trim();

        if (account.isEmpty()) return "Ввод не принят";

        int volume;
        try {
            volume = Integer.parseInt(volumeStr);
        } catch (NumberFormatException e) {
            return "Ввод не принят";
        }
        if (volume < 0) return "Ввод не принят";

        Integer price = getPrice(tariff);
        if (price == null) return "Ввод не принят";

        int total = volume * price + 300;
        return "Начисление за период: " + total;
    }

    private static Integer getPrice(String tariff) {
        String t = tariff.trim().toLowerCase();
        switch (t) {
            case "голос":
            case "golos":
                return 2;
            case "интернет":
            case "internet":
                return 8;
            case "sms":
            case "смс":
                return 3;
            case "роуминг":
            case "rouming":
                return 25;
            default:
                return null;
        }
    }

    private static String getHtml() {
        return "<!DOCTYPE html>\n" +
            "<html lang='ru'>\n" +
            "<head>\n" +
            "<meta charset='UTF-8'>\n" +
            "<title>Биллинг «Абонент»</title>\n" +
            "<style>\n" +
            "body { font-family: Consolas, monospace; background:#1e1e1e; color:#d4d4d4; padding:40px; }\n" +
            ".window { max-width:600px; margin:0 auto; background:#2d2d2d; border:1px solid #444; border-radius:8px; box-shadow:0 8px 30px rgba(0,0,0,.6); overflow:hidden; }\n" +
            ".titlebar { background:#3c3c3c; padding:10px 16px; font-weight:bold; color:#fff; }\n" +
            ".content { padding:20px; }\n" +
            "label { display:block; margin-bottom:8px; color:#9cdcfe; }\n" +
            "input { width:100%; padding:10px; font-size:16px; font-family:Consolas,monospace; background:#1e1e1e; color:#d4d4d4; border:1px solid #555; border-radius:4px; box-sizing:border-box; }\n" +
            "button { margin-top:12px; padding:10px 20px; font-size:15px; background:#0e639c; color:#fff; border:none; border-radius:4px; cursor:pointer; }\n" +
            "button:hover { background:#1177bb; }\n" +
            ".result { margin-top:20px; padding:14px; background:#1e1e1e; border-left:4px solid #0e639c; border-radius:4px; font-size:16px; min-height:24px; }\n" +
            ".error { border-left-color:#f14c4c; color:#f48771; }\n" +
            ".ok { border-left-color:#4caf50; color:#8bc34a; }\n" +
            "</style>\n" +
            "</head>\n" +
            "<body>\n" +
            "<div class='window'>\n" +
            "  <div class='titlebar'>Биллинг «Абонент» — модуль начисления (Java + HTML)</div>\n" +
            "  <div class='content'>\n" +
            "    <label for='order'>Введите строку заказа (счёт;объём;тариф):</label>\n" +
            "    <input id='order' type='text' placeholder='ЛС-1;100;Голос' autocomplete='off'>\n" +
            "    <button onclick='calc()'>Рассчитать</button>\n" +
            "    <div id='result' class='result'>Ожидание ввода...</div>\n" +
            "  </div>\n" +
            "</div>\n" +
            "<script>\n" +
            "function calc() {\n" +
            "  const v = document.getElementById('order').value;\n" +
            "  const r = document.getElementById('result');\n" +
            "  r.className = 'result';\n" +
            "  r.textContent = '...';\n" +
            "  fetch('/calc?line=' + encodeURIComponent(v))\n" +
            "    .then(resp => resp.text())\n" +
            "    .then(text => {\n" +
            "      r.textContent = text;\n" +
            "      if (text.startsWith('Начисление')) r.className = 'result ok';\n" +
            "      else r.className = 'result error';\n" +
            "    });\n" +
            "}\n" +
            "document.getElementById('order').addEventListener('keydown', e => { if (e.key === 'Enter') calc(); });\n" +
            "</script>\n" +
            "</body>\n" +
            "</html>";
    }
}