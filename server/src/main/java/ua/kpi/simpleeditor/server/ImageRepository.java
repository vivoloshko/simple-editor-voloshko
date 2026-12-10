
package ua.kpi.simpleeditor.server;

import ua.kpi.simpleeditor.common.ImageDto;
import ua.kpi.simpleeditor.common.ImageFormat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

// Робота із зображеннями в базі даних
public class ImageRepository {

    private final Database db;

    public ImageRepository(Database db) {
        this.db = db;
    }

    // Отримання списку збережених зображень
    public List<ImageDto> list() throws SQLException {

        String sql = """
                SELECT id, file_name, format, width,
                       height, created_at
                FROM images
                ORDER BY created_at DESC, id DESC
                """;

        List<ImageDto> images = new ArrayList<>();

        try (Connection connection = db.connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                images.add(readImage(result));
            }
        }

        return images;
    }

    // Отримання зображення за його ID
    public ImageDto find(long id) throws SQLException {

        String sql = """
                SELECT id, file_name, format, width,
                       height, created_at, image_data
                FROM images
                WHERE id = ?
                """;

        try (Connection connection = db.connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new NotFoundException(
                            "Зображення не знайдено"
                    );
                }

                ImageDto image = readImage(result);

                byte[] bytes = result.getBytes("image_data");

                image.imageData = Base64.getEncoder()
                        .encodeToString(bytes);

                return image;
            }
        }
    }

    // Збереження нового зображення
    public long save(ImageDto image) throws SQLException {

        validate(image);

        byte[] bytes = decodeImage(image.imageData);

        String sql = """
                INSERT INTO images
                (file_name, format, width, height, image_data)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """;

        try (Connection connection = db.connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, image.fileName.trim());
            statement.setString(2, image.format);
            statement.setInt(3, image.width);
            statement.setInt(4, image.height);
            statement.setBytes(5, bytes);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return result.getLong("id");
                }

                throw new SQLException(
                        "Не вдалося зберегти зображення"
                );
            }
        }
    }

    // Видалення зображення
    public void delete(long id) throws SQLException {

        String sql = "DELETE FROM images WHERE id = ?";

        try (Connection connection = db.connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            if (statement.executeUpdate() == 0) {
                throw new NotFoundException(
                        "Зображення не знайдено"
                );
            }
        }
    }

    // Перетворення запису БД на об'єкт ImageDto
    private ImageDto readImage(ResultSet result)
            throws SQLException {

        ImageDto image = new ImageDto();

        image.id = result.getLong("id");
        image.fileName = result.getString("file_name");
        image.format = result.getString("format");
        image.width = result.getInt("width");
        image.height = result.getInt("height");

        image.createdAt = result.getTimestamp("created_at")
                .toInstant().toString();

        return image;
    }

    // Перевірка вхідних даних
    private void validate(ImageDto image) {

        if (image == null) {
            throw new BadRequestException("Порожній запит");
        }

        if (image.fileName == null || image.fileName.isBlank()) {
            throw new BadRequestException(
                    "Не вказано назву файлу"
            );
        }

        if (image.fileName.length() > 255) {
            throw new BadRequestException(
                    "Назва файлу занадто довга"
            );
        }

        if (image.format == null) {
            throw new BadRequestException(
                    "Не вказано формат зображення"
            );
        }

        try {
            ImageFormat.valueOf(image.format);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                    "Непідтримуваний формат зображення"
            );
        }

        if (image.width < 1 || image.height < 1
                || image.width > 8192 || image.height > 8192
                || (long) image.width * image.height > 25_000_000L) {

            throw new BadRequestException(
                    "Некоректні розміри зображення"
            );
        }
    }

    // Перетворення Base64 на масив байтів
    private byte[] decodeImage(String data) {

        if (data == null || data.isBlank()) {
            throw new BadRequestException(
                    "Відсутні дані зображення"
            );
        }

        byte[] bytes;

        try {
            bytes = Base64.getDecoder().decode(data);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                    "Некоректні Base64-дані"
            );
        }

        if (bytes.length == 0) {
            throw new BadRequestException(
                    "Порожнє зображення"
            );
        }

        return bytes;
    }

    // Помилка: запис не знайдено
    public static class NotFoundException
            extends RuntimeException {

        public NotFoundException(String message) {
            super(message);
        }
    }

    // Помилка: некоректні вхідні дані
    public static class BadRequestException
            extends RuntimeException {

        public BadRequestException(String message) {
            super(message);
        }
    }
}
