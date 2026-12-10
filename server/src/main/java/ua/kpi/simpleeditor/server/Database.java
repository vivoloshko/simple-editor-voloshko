package ua.kpi.simpleeditor.server;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

// Підключення до бази даних PostgreSQL
public class Database {

    private final ServerConfig config;

    public Database(ServerConfig config) {
        this.config = config;
    }

    // Встановлення з'єднання з базою даних
    public Connection connect() throws SQLException {

        return DriverManager.getConnection(
                config.dbUrl(),
                config.dbUser(),
                config.dbPassword()
        );
    }

    // Створення таблиці бази даних
    public void initSchema() throws IOException, SQLException {

        String sql;

        try (InputStream input =
                     Database.class.getResourceAsStream("/schema.sql")) {

            if (input == null) {
                throw new IOException("Файл schema.sql не знайдено.");
            }

            sql = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }

        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {

            statement.execute(sql);
        }

        System.out.println("Базу даних успішно ініціалізовано.");
    }
}