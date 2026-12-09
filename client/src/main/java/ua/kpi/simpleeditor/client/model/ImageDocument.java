package ua.kpi.simpleeditor.client.model;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Документ редактора, який містить полотно
 * та дерево шарів зображення.
 */
public class ImageDocument {

    public static final String ROOT_NAME = "Документ";

    private String name;
    private int width;
    private int height;

    private LayerGroup root = new LayerGroup(ROOT_NAME);

    public ImageDocument(String name, int width, int height) {
        this.name = name;
        this.width = width;
        this.height = height;
    }

    // Створення документа із зображення

    public static ImageDocument fromImage(String name,
                                          BufferedImage image) {

        ImageDocument document = new ImageDocument(
                name,
                image.getWidth(),
                image.getHeight()
        );

        document.root.add(new ImageLayer(name, image, 0, 0));

        return document;
    }

    // Об'єднання всіх шарів в одне зображення

    public BufferedImage render() {

        BufferedImage result = new BufferedImage(
                width,
                height,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D graphics = result.createGraphics();

        graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR
        );

        root.render(graphics, 1f);

        graphics.dispose();

        return result;
    }

    // Копіювання документа — Prototype

    public ImageDocument copy() {

        ImageDocument copy = new ImageDocument(
                name, width, height
        );

        copy.root = root.clone();

        return copy;
    }

    // Збереження стану — Memento

    public DocumentMemento createMemento(
            List<Integer> selectionPath) {

        return new DocumentMemento(
                name,
                width,
                height,
                root.clone(),
                selectionPath
        );
    }

    // Відновлення попереднього стану

    public List<Integer> restore(DocumentMemento memento) {

        this.name = memento.name();
        this.width = memento.width();
        this.height = memento.height();
        this.root = memento.root().clone();

        return memento.selectionPath();
    }

    // Властивості документа

    public LayerGroup getRoot() {
        return root;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public void setSize(int width, int height) {
        this.width = width;
        this.height = height;
    }
}
