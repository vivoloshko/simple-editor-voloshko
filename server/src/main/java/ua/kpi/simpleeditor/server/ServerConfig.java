package ua.kpi.simpleeditor.server;

// Налаштування сервера та бази даних
public record ServerConfig(
        int port,
        String dbUrl,
        String dbUser,
        String dbPassword
) {

    public static ServerConfig fromEnv() {

        return new ServerConfig(
                Integer.parseInt(env("PORT", "8080")),
                env("DB_URL",
                        "jdbc:postgresql://localhost:5432/simple_editor"),
                env("DB_USER", "editor"),
                env("DB_PASSWORD", "")
        );
    }

    private static String env(String key, String defaultValue) {

        String value = System.getenv(key);

        if (value == null || value.isBlank()) {
            return defaultValue;
        }

        return value;
    }
}