package ua.kpi.simpleeditor.client.net;

import ua.kpi.simpleeditor.common.Api;
import ua.kpi.simpleeditor.common.ImageDto;
import ua.kpi.simpleeditor.common.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

public class ServerClient {

    public static final String DEFAULT_URL =
            "http://localhost:8080";

    private final String baseUrl;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public ServerClient(String baseUrl) {

        if (baseUrl.endsWith("/")) {
            this.baseUrl = baseUrl.substring(
                    0, baseUrl.length() - 1
            );
        } else {
            this.baseUrl = baseUrl;
        }
    }

    // Визначення адреси сервера

    public static String resolveBaseUrl() {

        String url = System.getProperty("server.url");

        if (url == null || url.isBlank()) {
            url = System.getenv("SIMPLE_EDITOR_SERVER");
        }

        if (url == null || url.isBlank()) {
            return DEFAULT_URL;
        }

        return url.trim();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    // Перевірка доступності сервера

    public boolean isAvailable() {

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + Api.HEALTH))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();

            send(request);

            return true;

        } catch (ServerException e) {
            return false;
        }
    }

    // Отримання списку збережених зображень

    public List<ImageDto> listImages() {

        HttpRequest request = createRequest(Api.IMAGES)
                .GET()
                .build();

        String response = send(request);

        ImageDto[] images = Json.GSON.fromJson(
                response, ImageDto[].class
        );

        return Arrays.asList(images);
    }

    // Завантаження зображення з сервера

    public ImageDto loadImage(long id) {

        HttpRequest request = createRequest(
                Api.IMAGES + "/" + id
        )
                .GET()
                .build();

        String response = send(request);

        return Json.GSON.fromJson(
                response, ImageDto.class
        );
    }

    // Збереження зображення на сервері

    public long saveImage(ImageDto image) {

        String json = Json.GSON.toJson(image);

        HttpRequest request = createRequest(Api.IMAGES)
                .header("Content-Type",
                        "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        String response = send(request);

        ImageDto savedImage = Json.GSON.fromJson(
                response, ImageDto.class
        );

        return savedImage.id;
    }

    // Видалення зображення з сервера

    public void deleteImage(long id) {

        HttpRequest request = createRequest(
                Api.IMAGES + "/" + id
        )
                .DELETE()
                .build();

        send(request);
    }

    // Створення HTTP-запиту

    private HttpRequest.Builder createRequest(String path) {

        return HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(60));
    }

    // Надсилання HTTP-запиту

    private String send(HttpRequest request) {

        try {
            HttpResponse<String> response = http.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            int status = response.statusCode();

            if (status < 200 || status >= 300) {
                throw new ServerException(
                        "Помилка сервера: " + status
                                + ". " + response.body()
                );
            }

            return response.body();

        } catch (IOException e) {

            throw new ServerException(
                    "Помилка зв'язку з сервером: "
                            + e.getMessage()
            );

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new ServerException(
                    "Запит перервано."
            );
        }
    }
}
