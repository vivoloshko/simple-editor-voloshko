package ua.kpi.simpleeditor.common;

/**
 * Дані збереженого зображення для передачі
 * між клієнтом та сервером.
 */
public class ImageDto {

    public Long id;
    public String fileName;
    public String format;
    public int width;
    public int height;
    public String createdAt;
    public String imageData;
}