package bot.web;

import bot.keyboard.KeyboardFactory;
import bot.service.FileRegistryService;
import bot.service.FileStorageService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.objects.File;
import org.telegram.telegrambots.meta.generics.TelegramClient;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Веб-интерфейс вместо фото-галереи в Telegram.
 * Маршруты:
 *   GET  /            — галерея папки (?folder=... ; пусто — общая).
 *                       HTML берётся из шаблона gallery.html в корне проекта
 *                       (читается с диска при каждом запросе — правки подхватываются
 *                       без пересборки). Сервер подставляет {{TITLE}}, {{COUNT}},
 *                       {{ROWS}}; ряды собираются на сервере: вертикальный+вертикальный,
 *                       горизонтальный+вертикальный — пара; иначе кадр один в ряду.
 *   GET  /photo       — отдача файла по (?folder=...&name=...)
 *                       1) есть fileId в реестре → качаем с CDN Telegram и отдаём сами
 *                          (токен наружу не выходит — редиректа больше нет)
 *                       2) нет fileId (старые/ручные файлы) → качаем с FTP и отдаём сами
 *   POST /delete      — удаление файла (форма со страницы), затем возврат на /
 */
public class WebServer {
    private static final Logger log = LoggerFactory.getLogger(WebServer.class);


    /** Потолок высоты ряда, px (на широком экране все ряды ровно этой высоты).
     *  Должен совпадать с 300px в CSS шаблона gallery.html. */
    private static final int MAXH = 300;
    /** Сумма пропорций пары вертикальных кадров 3:4 — ориентир высоты соло-кадра */
    private static final double PAIR_VERT_SUM = 1.5;

    /** Шаблон главной страницы: лежит в корне проекта, читается с диска
     *  при каждом запросе — правки подхватываются без пересборки. */
    private static final Path GALLERY_TEMPLATE = Path.of("C:/Projects/Skillbox/Telegram/TelegramEchoBot/src/main/resources/static/gallery.html");

    private final FileStorageService fileStorageService;
    private final FileRegistryService registry;
    private final TelegramClient telegramClient;
    private final String botToken;
    private final int port;

    // Один клиент на всю жизнь класса — не создаём новое TLS-рукопожатие на каждый запрос
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public WebServer(FileStorageService fileStorageService, FileRegistryService registry,
                     TelegramClient telegramClient, String botToken, int port) {
        this.fileStorageService = fileStorageService;
        this.registry = registry;
        this.telegramClient = telegramClient;
        this.botToken = botToken;
        this.port = port;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handleIndex);
        server.createContext("/photo", this::handlePhoto);
        server.createContext("/delete", this::handleDelete);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        log.info("Веб-интерфейс запущен: http://localhost:{}", port);
        if (!Files.exists(GALLERY_TEMPLATE)) {
            log.warn("Шаблон {} не найден (ожидался в корне проекта: {}) — будет отдаваться запасная страница",
                    GALLERY_TEMPLATE, GALLERY_TEMPLATE.toAbsolutePath());
        }
    }

    // ---------- GET / : галерея папки ----------

    /** Один файл галереи: имя, время сохранения, пропорции. unknown=true — мерить было нечем. */
    private record Item(String name, LocalDateTime time, int width, int height, boolean unknown) {}

    private static double ratio(Item i) {
        return (double) i.width() / i.height();
    }

    private void handleIndex(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Метод не поддерживается");
            return;
        }
        String folder = queryParams(exchange).getOrDefault("folder", "");
        String where = folder.isEmpty() ? "Общая папка" : folder;

        List<String> names = KeyboardFactory.filesOnly(fileStorageService.list(folder));

        List<Item> items = names.stream()
                .map(n -> {
                    String key = key(folder, n);
                    int[] dim = registry.dimensions(key);
                    if (dim == null) {
                        dim = measure(folder, n, key); // первого раза хватит — потом берём из реестра
                    }
                    boolean unknown = dim == null;
                    return new Item(n,
                            registry.uploadedAt(key),
                            unknown ? 4 : dim[0],
                            unknown ? 3 : dim[1],
                            unknown);
                })
                .sorted(Comparator.comparing(Item::time,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();

        // --- Сборка рядов: вертикаль+вертикаль и горизонталь+вертикаль — пара, иначе одиночка ---
        List<Item[]> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); ) {
            Item cur = items.get(i);
            boolean curVert = ratio(cur) < 1.0;
            if (i + 1 < items.size()) {
                Item next = items.get(i + 1);
                boolean nextVert = ratio(next) < 1.0;
                if (curVert && nextVert || !curVert && nextVert) {
                    rows.add(new Item[]{cur, next});
                    i += 2;
                    continue;
                }
            }
            rows.add(new Item[]{cur});
            i++;
        }

        StringBuilder rowsHtml = new StringBuilder();
        for (Item[] row : rows) {
            double sum = 0;
            for (Item it : row) sum += ratio(it);
            boolean solo = row.length == 1;
            rowsHtml.append("<div class='row").append(solo ? " solo" : "")
                    .append("' style='--sum:").append(String.format(Locale.ROOT, "%.3f", sum)).append("'>");
            for (Item item : row) {
                String url = "/photo?folder=" + urlEncode(folder) + "&name=" + urlEncode(item.name());
                String r = String.format(Locale.ROOT, "%.3f", ratio(item));
                rowsHtml.append("<div class='item' style='--r:").append(r).append("'>")
                        .append("<a href='").append(url).append("' data-name='")
                        .append(escape(item.name())).append("'>")
                        .append("<img src='").append(url).append("' loading='lazy' alt='")
                        .append(escape(item.name())).append("'>")
                        .append("</a>")
                        .append("<div class='name'>").append(escape(item.name())).append("</div>");
                if (item.time() != null) {
                    rowsHtml.append("<div class='time'>")
                            .append(item.time().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                            .append("</div>");
                }
                rowsHtml.append("<form method='post' action='/delete' onsubmit=\"return confirm('Удалить файл?')\">")
                        .append("<input type='hidden' name='folder' value='").append(escape(folder)).append("'>")
                        .append("<input type='hidden' name='name' value='").append(escape(item.name())).append("'>")
                        .append("<button type='submit'>🗑 Удалить</button>")
                        .append("</form></div>");
            }
            rowsHtml.append("</div>");
        }

        String page = loadTemplate();
        if (page == null) {
            log.error("Шаблон {} не найден — отдаю запасную страницу", GALLERY_TEMPLATE.toAbsolutePath());
            page = "<html><head><meta charset='utf-8'>"
                    + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
                    + "<title>" + escape(where) + "</title></head><body>"
                    + "<h1>" + escape(where) + "</h1><p>Файлов: " + items.size() + "</p>"
                    + rowsHtml
                    + "<p>Шаблон gallery.html не найден. Путь поиска виден в логе сервера.</p>"
                    + "</body></html>";
        } else {
            page = page.replace("{{TITLE}}", escape(where))
                    .replace("{{COUNT}}", String.valueOf(items.size()))
                    .replace("{{ROWS}}", rowsHtml.toString());
        }
        respondHtml(exchange, 200, page);
    }

    /** Читает шаблон gallery.html с диска при каждом запросе — правки подхватываются без пересборки. */
    /** Читает шаблон gallery.html с диска при каждом запросе — правки подхватываются без пересборки. */
    private String loadTemplate() {
        try {
            if (Files.exists(GALLERY_TEMPLATE)) {
                return Files.readString(GALLERY_TEMPLATE, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            log.error("Не удалось прочитать шаблон {}", GALLERY_TEMPLATE.toAbsolutePath(), e);
        }
        return null;
    }


    /** Измерить картинку с FTP и дозаписать размеры в реестр. null — не удалось (не картинка и т.п.). */
    private int[] measure(String folder, String name, String key) {
        Path file = null;
        try {
            file = fileStorageService.download(folder, name);
            if (file == null || !Files.exists(file)) return null;
            BufferedImage img = ImageIO.read(file.toFile());
            if (img == null) return null;
            int[] dim = {img.getWidth(), img.getHeight()};
            registry.updateDimensions(key, dim[0], dim[1]);
            return dim;
        } catch (Exception e) {
            log.warn("Не удалось измерить {}: {}", key, e.toString());
            return null;
        } finally {
            if (file != null && fileStorageService.isTemporary(file)) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    log.warn("Не удалось удалить временный файл {}", file);
                }
            }
        }
    }

    /** Ключ реестра: "" → имя, иначе "папка/имя". */
    private static String key(String folder, String name) {
        return folder.isEmpty() ? name : folder + "/" + name;
    }

    // ---------- GET /photo : отдача файла ----------

    private void handlePhoto(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Метод не поддерживается");
            return;
        }
        Map<String, String> q = queryParams(exchange);
        String folder = q.getOrDefault("folder", "");
        String name = q.getOrDefault("name", "");
        if (name.isEmpty()) {
            respond(exchange, 400, "Не задано имя файла");
            return;
        }

        // --- 1. Есть fileId в реестре → качаем у Telegram и отдаём сами (токен не светится) ---
        String key = folder.isEmpty() ? name : folder + "/" + name;
        String fileId = registry.get(key);
        if (fileId != null) {
            try {
                GetFile getFile = new GetFile(fileId);
                File tgFile = telegramClient.execute(getFile);
                HttpRequest dl = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.telegram.org/file/bot" + botToken
                                + "/" + tgFile.getFilePath()))
                        .build();
                HttpResponse<byte[]> resp = HTTP.send(dl, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() == 200 && resp.body().length > 0) {
                    log.info("Веб: отдаю фото из Telegram для '{}'", key);
                    exchange.getResponseHeaders().set("Content-Type", contentType(name));
                    // fileId у одного файла постоянен — контент не меняется, кешируем смело
                    exchange.getResponseHeaders().set("Cache-Control", "public, max-age=86400");
                    exchange.getResponseHeaders().set("ETag", "\"" + Integer.toHexString(fileId.hashCode()) + "\"");
                    exchange.sendResponseHeaders(200, resp.body().length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(resp.body());
                    }
                    return;
                }
                log.warn("Веб: Telegram не отдал файл '{}' (код {}) — иду на FTP", key, resp.statusCode());
            } catch (TelegramApiException e) {
                log.warn("Веб: не удалось получить ссылку Telegram для '{}' — иду на FTP", key, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Веб: загрузка из Telegram прервана для '{}'", key);
            }
        }

        // --- 2. Нет fileId или Telegram не ответил → FTP-путь ---
        Path file = fileStorageService.download(folder, name);
        if (file == null || !Files.exists(file)) {
            respond(exchange, 404, "Файл не найден");
            return;
        }

        // ETag = время модификации + размер. Изменился файл под тем же именем — ETag другой.
        long lastModified = Files.getLastModifiedTime(file).toMillis();
        String etag = "\"" + lastModified + "-" + Files.size(file) + "\"";

        // Ревалидация: если версия браузера совпадает — отдаём 304 без тела (не качаем файл заново)
        String ifNoneMatch = exchange.getRequestHeaders().getFirst("If-None-Match");
        if (etag.equals(ifNoneMatch)) {
            exchange.getResponseHeaders().set("ETag", etag);
            exchange.getResponseHeaders().set("Cache-Control", "public, max-age=0, must-revalidate");
            exchange.sendResponseHeaders(304, -1);
            return;
        }

        exchange.getResponseHeaders().set("Content-Type", contentType(name));
        exchange.getResponseHeaders().set("ETag", etag);
        exchange.getResponseHeaders().set("Cache-Control", "public, max-age=0, must-revalidate");
        exchange.sendResponseHeaders(200, Files.size(file));
        try (OutputStream out = exchange.getResponseBody()) {
            Files.copy(file, out);
        } finally {
            // FTP-режим отдаёт временную копию — её надо убрать; локальный возвращает оригинал
            if (fileStorageService.isTemporary(file)) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    log.warn("Не удалось удалить временный файл {}", file);
                }
            }
        }
    }

    // ---------- POST /delete : удаление файла ----------

    private void handleDelete(HttpExchange exchange) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Метод не поддерживается");
            return;
        }
        Map<String, String> form = parseBody(exchange);
        String folder = form.getOrDefault("folder", "");
        String name = form.getOrDefault("name", "");

        if (name.isEmpty()) {
            respond(exchange, 400, "Не задано имя файла");
            return;
        }

        boolean deleted = fileStorageService.delete(folder, name);
        if (deleted) {
            String key = folder.isEmpty() ? name : folder + "/" + name;
            registry.remove(key);
            log.info("Веб: файл удалён — {}", key);
        } else {
            log.warn("Веб: файл не удалён — {}/{}", folder, name);
        }

        // Возврат на страницу той же папки
        exchange.getResponseHeaders().set("Location", "/?folder=" + urlEncode(folder));
        exchange.sendResponseHeaders(303, -1);
    }

    // ---------- Служебное ----------

    private Map<String, String> queryParams(HttpExchange exchange) {
        String raw = exchange.getRequestURI().getRawQuery();
        return raw == null ? Map.of() : parseParams(raw);
    }

    private Map<String, String> parseBody(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return parseParams(body);
    }

    private Map<String, String> parseParams(String raw) {
        Map<String, String> params = new HashMap<>();
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                params.put(urlDecode(pair.substring(0, eq)), urlDecode(pair.substring(eq + 1)));
            }
        }
        return params;
    }

    private static String urlDecode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String contentType(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".bmp")) return "image/bmp";
        return "application/octet-stream";
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private void respondHtml(HttpExchange exchange, int code, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void respond(HttpExchange exchange, int code, String text) throws IOException {
        respondHtml(exchange, code, "<html><body><h1>" + code + "</h1><p>" + escape(text) + "</p></body></html>");
    }
}
