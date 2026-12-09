package ua.kpi.simpleeditor.common;

import java.util.ArrayList;
import java.util.List;

/** Проєкт (колаж), що передається між клієнтом і сервером у JSON. */
public class ProjectDto {
    public Long id;
    public String name;
    public int width;
    public int height;
    public String updatedAt;
    public int layerCount;
    /** Дерево шарів верхнього рівня (порядок: 0 = нижній). У списку проєктів = null. */
    public List<LayerDto> layers = new ArrayList<>();

    @Override
    public String toString() {
        return name + "  (" + width + "×" + height + ", шарів: " + layerCount + ")";
    }
}
