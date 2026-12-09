package ua.kpi.simpleeditor.client.service;

import ua.kpi.simpleeditor.client.model.LayerComponent;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * Сервіс обробки зображень.
 * Кожна операція створює нове зображення.
 */
public class ImageProcessor {

    private final OperationValidator validator;

    public ImageProcessor(OperationValidator validator) {
        this.validator = validator;
    }

    public OperationValidator getValidator() {
        return validator;
    }

    // Поворот зображення

    public BufferedImage rotate(BufferedImage src, double degrees) {

        validator.validateAngle(degrees);

        double angle = ((degrees % 360) + 360) % 360;
        double radians = Math.toRadians(angle);

        int width = src.getWidth();
        int height = src.getHeight();

        double cos = Math.abs(Math.cos(radians));
        double sin = Math.abs(Math.sin(radians));

        int newWidth;
        int newHeight;

        if (angle == 90 || angle == 270) {
            newWidth = height;
            newHeight = width;
        } else if (angle == 0 || angle == 180) {
            newWidth = width;
            newHeight = height;
        } else {
            newWidth = (int) Math.ceil(
                    width * cos + height * sin
            );

            newHeight = (int) Math.ceil(
                    width * sin + height * cos
            );
        }

        validator.validateSize(newWidth, newHeight);

        BufferedImage result = new BufferedImage(
                newWidth, newHeight,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        applyQualityHints(graphics);

        AffineTransform transform = new AffineTransform();

        transform.translate(newWidth / 2.0, newHeight / 2.0);

        if (angle % 90 == 0) {
            transform.quadrantRotate((int) (angle / 90));
        } else {
            transform.rotate(radians);
        }

        transform.translate(-width / 2.0, -height / 2.0);

        graphics.drawImage(src, transform, null);
        graphics.dispose();

        return result;
    }

    // Розтягування та стиснення

    public BufferedImage resize(BufferedImage src,
                                int targetWidth,
                                int targetHeight) {

        validator.validateSize(targetWidth, targetHeight);

        BufferedImage result = new BufferedImage(
                targetWidth, targetHeight,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        applyQualityHints(graphics);

        graphics.drawImage(
                src, 0, 0,
                targetWidth, targetHeight, null
        );

        graphics.dispose();

        return result;
    }

    // Кадрування

    public BufferedImage crop(BufferedImage src, Rectangle area) {

        Rectangle imageBounds = new Rectangle(
                0, 0, src.getWidth(), src.getHeight()
        );

        Rectangle cropArea = area.intersection(imageBounds);

        validator.validateCropArea(
                cropArea, src.getWidth(), src.getHeight()
        );

        BufferedImage result = new BufferedImage(
                cropArea.width,
                cropArea.height,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        graphics.drawImage(
                src, -cropArea.x, -cropArea.y, null
        );

        graphics.dispose();

        return result;
    }

    // Створення колажу

    public BufferedImage createCollage(LayerComponent layers,
                                       int width, int height) {

        validator.validateSize(width, height);

        BufferedImage result = new BufferedImage(
                width, height,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        applyQualityHints(graphics);

        layers.render(graphics, 1f);

        graphics.dispose();

        return result;
    }

    // Перетворення у внутрішній формат ARGB

    public static BufferedImage toArgb(BufferedImage src) {

        if (src.getType() == BufferedImage.TYPE_INT_ARGB) {
            return src;
        }

        return copy(src);
    }

    // Копіювання зображення

    public static BufferedImage copy(BufferedImage src) {

        BufferedImage result = new BufferedImage(
                src.getWidth(),
                src.getHeight(),
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        graphics.drawImage(src, 0, 0, null);

        graphics.dispose();

        return result;
    }

    // Налаштування якості обробки

    private static void applyQualityHints(Graphics2D graphics) {

        graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR
        );
    }
}
