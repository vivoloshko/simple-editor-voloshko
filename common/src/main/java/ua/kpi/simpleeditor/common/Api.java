package ua.kpi.simpleeditor.common;

/**
 * REST-маршрути сервера,
 * спільні для клієнта і сервера.
 */
public final class Api {

    public static final String HEALTH = "/api/health";

    /**
     * GET — отримання списку проєктів.
     * POST — створення або оновлення проєкту.
     */
    public static final String PROJECTS = "/api/projects";

    private Api() {
    }
}
