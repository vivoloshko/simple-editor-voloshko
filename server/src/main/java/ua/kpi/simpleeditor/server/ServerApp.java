
package ua.kpi.simpleeditor.server;

import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ua.kpi.simpleeditor.common.Api;
import ua.kpi.simpleeditor.common.ImageDto;
import ua.kpi.simpleeditor.common.Json;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.Executors;

// HTTP-сервер редактора зображень
public class ServerApp {

    private static final int MAX_REQUEST_BYTES =
            150 * 1024 * 1024;

    private final Database db;
    private final ImageRepository repository;

    public ServerApp(Database db) {
        this.db = db;
        this.repository = new ImageRepository(db);
    }

    // Запуск сервера
    public static void main(String[] args) throws Exception {

        ServerConfig config = ServerConfig.fromEnv();

        Database db = new Database(config);
        db.initSchema();

        ServerApp app = new ServerApp(db);

        HttpServer server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", config.port()),
                0
        );

        server.createContext(Api.HEALTH, app::health);
        server.createContext(Api.IMAGES, app::images);

        server.setExecutor(Executors.newFixedThreadPool(2));

        server.start();

        System.out.println("Simple Editor Server запущено");
        System.out.println("Адреса: http://localhost:" + config.port());
        System.out.println("База даних: " + config.dbUrl());
    }

    // Перевірка доступності сервера та бази даних
    private void health(HttpExchange exchange) throws IOException {

        try {
            if (!exchange.getRequestURI().getPath().equals(Api.HEALTH)) {
                sendError(exchange, 404, "Адресу не знайдено");
                return;
            }

            if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendError(exchange, 405, "Метод не підтримується");
                return;
            }

            try (Connection connection = db.connect()) {

                if (connection.isValid(2)) {
                    sendJson(exchange, 200, Map.of("status", "ok"));
                } else {
                    sendError(exchange, 503, "База даних недоступна");
                }
            }

        } catch (SQLException e) {
            sendError(exchange, 503, "База даних недоступна");

        } finally {
            exchange.close();
        }
    }

    // Обробка запитів для роботи із зображеннями
    private void images(HttpExchange exchange) throws IOException {

        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            Long id = null;

            if (!path.equals(Api.IMAGES)) {

                if (!path.startsWith(Api.IMAGES + "/")) {
                    sendError(exchange, 404, "Адресу не знайдено");
                    return;
                }

                String idText = path.substring(
                        Api.IMAGES.length() + 1
                );

                id = parseId(idText);
            }

            switch (method) {

                case "GET" -> {

                    if (id == null) {
                        sendJson(exchange, 200, repository.list());
                    } else {
                        sendJson(exchange, 200, repository.find(id));
                    }
                }

                case "POST" -> {

                    if (id != null) {
                        methodNotAllowed(exchange, id);
                        return;
                    }

                    byte[] bytes = exchange.getRequestBody()
                            .readNBytes(MAX_REQUEST_BYTES + 1);

                    if (bytes.length > MAX_REQUEST_BYTES) {
                        sendError(exchange, 413, "Запит занадто великий");
                        return;
                    }

                    String body = new String(
                            bytes, StandardCharsets.UTF_8
                    );

                    ImageDto image = Json.GSON.fromJson(
                            body, ImageDto.class
                    );

                    long savedId = repository.save(image);

                    sendJson(exchange, 201, Map.of("id", savedId));
                }

                case "DELETE" -> {

                    if (id == null) {
                        methodNotAllowed(exchange, null);
                        return;
                    }

                    repository.delete(id);

                    exchange.sendResponseHeaders(204, -1);
                }

                default -> methodNotAllowed(exchange, id);
            }

        } catch (ImageRepository.NotFoundException e) {

            sendError(exchange, 404, e.getMessage());

        } catch (ImageRepository.BadRequestException e) {

            sendError(exchange, 400, e.getMessage());

        } catch (JsonSyntaxException e) {

            sendError(exchange, 400, "Некоректний JSON");

        } catch (SQLException e) {

            e.printStackTrace();
            sendError(exchange, 500, "Помилка бази даних");

        } finally {

            System.out.println(
                    exchange.getRequestMethod() + " "
                            + exchange.getRequestURI() + " -> "
                            + exchange.getResponseCode()
            );

            exchange.close();
        }
    }

    // Перевірка ідентифікатора
    private long parseId(String value) {

        try {
            long id = Long.parseLong(value);

            if (id > 0) {
                return id;
            }

        } catch (NumberFormatException e) {
            // Некоректний ідентифікатор
        }

        throw new ImageRepository.BadRequestException(
                "Некоректний ID зображення"
        );
    }

    // Надсилання відповіді у форматі JSON
    private void sendJson(HttpExchange exchange,
                          int status,
                          Object body) throws IOException {

        byte[] bytes = Json.GSON.toJson(body)
                .getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "application/json; charset=utf-8"
        );

        exchange.sendResponseHeaders(status, bytes.length);

        exchange.getResponseBody().write(bytes);
    }

    // Надсилання повідомлення про помилку
    private void sendError(HttpExchange exchange,
                           int status,
                           String message) throws IOException {

        sendJson(exchange, status, Map.of("error", message));
    }

    private void methodNotAllowed(HttpExchange exchange,
                                  Long id) throws IOException {

        exchange.getResponseHeaders().set(
                "Allow", id == null ? "GET, POST" : "GET, DELETE"
        );

        sendError(exchange, 405, "Метод не підтримується");
    }
}
