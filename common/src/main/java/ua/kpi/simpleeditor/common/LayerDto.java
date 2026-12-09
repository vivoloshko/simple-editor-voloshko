package ua.kpi.simpleeditor.common;

import java.util.ArrayList;
import java.util.List;

/** Вузол дерева шарів (Composite): IMAGE — лист із картинкою, GROUP — група. */
public class LayerDto {
    public static final String KIND_IMAGE = "IMAGE";
    public static final String KIND_GROUP = "GROUP";

    public String kind;
    public String name;
    public int x;
    public int y;
    public float opacity = 1f;
    public boolean visible = true;
    /** PNG у Base64 (тільки для IMAGE). */
    public String imagePng;
    public List<LayerDto> children = new ArrayList<>();
}
