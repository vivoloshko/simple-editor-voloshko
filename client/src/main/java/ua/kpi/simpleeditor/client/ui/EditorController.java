package ua.kpi.simpleeditor.client.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import ua.kpi.simpleeditor.client.facade.ImageEditorFacade;
import ua.kpi.simpleeditor.client.model.*;
import ua.kpi.simpleeditor.client.state.*;
import ua.kpi.simpleeditor.common.ImageDto;
import ua.kpi.simpleeditor.common.ImageFormat;
import ua.kpi.simpleeditor.client.service.ImageFilter;

import java.awt.Rectangle;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

public class EditorController {

    private final ImageEditorFacade facade;
    private final Stage stage;
    private final BorderPane root = new BorderPane();
    private final EditorCanvas canvas;

    private final TreeView<LayerComponent> layerTree = new TreeView<>();
    private final Slider opacity = new Slider(0, 100, 100);
    private final Label opacityValue = new Label("100%");

    private final Label statusTool = new Label();
    private final Label statusDoc = new Label();
    private final Label statusZoom = new Label();
    private final Label statusServer = new Label("Сервер: перевірка…");

    private final ToggleButton moveTool = new ToggleButton("Переміщення");
    private final ToggleButton cropTool = new ToggleButton("Кадрування");
    private final Button applyCrop = new Button("Застосувати");
    private final Button undoBtn = new Button("↶");
    private final Button redoBtn = new Button("↷");

    private final List<javafx.scene.Node> documentControls = new ArrayList<>();
    private final List<MenuItem> documentItems = new ArrayList<>();
    private final List<javafx.scene.Node> layerControls = new ArrayList<>();
    private final List<MenuItem> layerItems = new ArrayList<>();

    private boolean syncingUi;
    private boolean busy;
    private File lastDir;

    public EditorController(ImageEditorFacade facade, Stage stage) {
        this.facade = facade;
        this.stage = stage;
        canvas = new EditorCanvas(facade);

        canvas.setErrorHandler(this::showError);
        canvas.setOnViewChanged(this::updateToolUi);

        root.setTop(new VBox(buildMenu(), buildToolBar()));
        root.setCenter(canvas);
        root.setRight(buildLayersPanel());
        root.setBottom(buildStatusBar());

        setupDragAndDrop();
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (shortcut(KeyCode.Z).match(e)) {
                handleUndo();
                e.consume();
            } else if (shortcut(KeyCode.Y).match(e)) {
                handleRedo();
                e.consume();
            }
        });
        facade.addChangeListener(this::refresh);

        stage.setOnCloseRequest(e -> {
            if (busy || !confirmDiscard()) e.consume();
        });

        refresh();
        checkServer();
    }

    public Parent getRoot() {
        return root;
    }

    // Основні операції

    public void handleNew() {
        if (!confirmDiscard()) return;
        Dialogs.askNewCollage(stage).ifPresent(v ->
                run(() -> facade.newDocument(v[0], v[1], v[2] == 1)));
    }

    public void handleOpen() {
        if (!confirmDiscard()) return;
        File file = openChooser("Відкрити зображення").showOpenDialog(stage);
        if (file != null) openFile(file, null);
    }

    public void handleAddLayer() {
        if (!facade.hasDocument()) return;
        List<File> files = openChooser("Додати шар").showOpenMultipleDialog(stage);
        if (files != null) addLayers(files);
    }

    public void handleSave() {
        if (!facade.hasDocument()) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Зберегти зображення");

        if (lastDir != null && lastDir.isDirectory()) {
            chooser.setInitialDirectory(lastDir);
        }

        List<ImageFormat> formats = facade.getSupportedFormats();

        for (ImageFormat format : formats) {
            List<String> extensions = new ArrayList<>();
            for (String ext : format.extensions()) extensions.add("*." + ext);
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(format.displayName(), extensions));
        }

        chooser.setSelectedExtensionFilter(
                chooser.getExtensionFilters().get(formats.indexOf(ImageFormat.PNG)));
        chooser.setInitialFileName(facade.getDocument().getName());

        File file = chooser.showSaveDialog(stage);
        if (file == null) return;

        int index = chooser.getExtensionFilters()
                .indexOf(chooser.getSelectedExtensionFilter());
        ImageFormat format = index >= 0 ? formats.get(index) : ImageFormat.PNG;

        String name = file.getName();
        if (ImageFormat.fromFileName(name).orElse(null) != format) {
            int dot = name.lastIndexOf('.');
            if (dot > 0) name = name.substring(0, dot);
            file = new File(file.getParentFile(),
                    name + "." + format.defaultExtension());
        }

        File target = file;
        lastDir = target.getParentFile();

        if (target.exists() && !Dialogs.confirm(stage,
                "Перезаписати файл «" + target.getName() + "»?")) return;

        async("Збереження…", () -> facade.saveImage(target, format), () -> {
            statusTool.setText("Збережено: " + target.getName());
            checkServer();
        });
    }

    public void handleRotate(double degrees) {
        run(() -> facade.rotate(degrees));
    }

    public void handleRotateDialog() {
        run(() -> Dialogs.askAngle(stage).ifPresent(facade::rotate));
    }

    public void handleResize() {
        if (!facade.hasDocument()) return;

        ImageDocument doc = facade.getDocument();
        LayerComponent selected = facade.getSelection();

        Rectangle bounds = selected == null
                ? new Rectangle(0, 0, doc.getWidth(), doc.getHeight())
                : selected.getBounds();

        if (bounds == null) return;

        Dialogs.askSize(stage, "Змінити розмір",
                        bounds.width, bounds.height, true)
                .ifPresent(v -> run(() -> facade.resize(v[0], v[1])));
    }

    public void handleUndo() {
        run(facade::undo);
    }

    public void handleRedo() {
        run(facade::redo);
    }

    // Зображення з бази даних

    public void handleRecentImages() {
        if (busy) return;
        setBusy(true, "Завантаження списку…");

        facade.listImages().whenComplete((images, error) ->
                Platform.runLater(() -> {
                    setBusy(false, null);
                    if (error != null) showError(error);
                    else showRecentImages(images);
                }));
    }

    private void showRecentImages(List<ImageDto> images) {
        Dialog<ImageDto> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Нещодавні зображення");

        ListView<ImageDto> list = new ListView<>();
        list.getItems().setAll(images);
        list.setPrefSize(450, 300);
        list.setPlaceholder(new Label("Збережених зображень немає"));

        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(ImageDto image, boolean empty) {
                super.updateItem(image, empty);
                setText(empty || image == null ? null :
                        image.fileName + "\n" + image.format + " · "
                                + image.width + " × " + image.height + " px\n"
                                + image.createdAt);
            }
        });

        ButtonType open = new ButtonType("Відкрити", ButtonBar.ButtonData.OK_DONE);
        ButtonType delete = new ButtonType("Видалити", ButtonBar.ButtonData.LEFT);

        dialog.getDialogPane().setContent(list);
        dialog.getDialogPane().getButtonTypes().addAll(open, delete, ButtonType.CANCEL);

        var noSelection = list.getSelectionModel().selectedItemProperty().isNull();
        dialog.getDialogPane().lookupButton(open).disableProperty().bind(noSelection);
        dialog.getDialogPane().lookupButton(delete).disableProperty().bind(noSelection);

        dialog.getDialogPane().lookupButton(delete)
                .addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
                    e.consume();
                    ImageDto image = list.getSelectionModel().getSelectedItem();
                    if (image == null || !Dialogs.confirm(
                            dialog.getDialogPane().getScene().getWindow(),
                            "Видалити «" + image.fileName + "»?")) return;

                    dialog.getDialogPane().setDisable(true);
                    facade.deleteSavedImage(image.id).whenComplete((v, error) ->
                            Platform.runLater(() -> {
                                dialog.getDialogPane().setDisable(false);
                                if (error != null) showError(error);
                                else list.getItems().remove(image);
                            }));
                });

        list.getSelectionModel().selectFirst();
        dialog.setResultConverter(b ->
                b == open ? list.getSelectionModel().getSelectedItem() : null);

        dialog.showAndWait().ifPresent(image -> {
            if (confirmDiscard()) {
                async("Відкриття зображення…",
                        () -> facade.loadSavedImage(image.id), null);
            }
        });
    }

    // Головне меню

    private MenuBar buildMenu() {
        Menu file = new Menu("Файл");
        file.getItems().addAll(
                item("Новий колаж", KeyCode.N, this::handleNew, false),
                item("Відкрити", KeyCode.O, this::handleOpen, false),
                item("Додати шар", null, this::handleAddLayer, true),
                item("Зберегти як", KeyCode.S, this::handleSave, true),
                new SeparatorMenuItem(),
                item("Нещодавні зображення", null, this::handleRecentImages, false),
                item("Вихід", null, () -> {
                    if (confirmDiscard()) Platform.exit();
                }, false));

        Menu image = new Menu("Зображення");
        image.getItems().addAll(
                item("Повернути на 90° вправо", KeyCode.R, () -> handleRotate(90), true),
                item("Повернути на 90° вліво", null, () -> handleRotate(-90), true),
                item("Повернути на 180°", null, () -> handleRotate(180), true),
                item("Довільний кут", null, this::handleRotateDialog, true),
                item("Змінити розмір", null, this::handleResize, true),
                item("Кадрування", null, () -> selectTool(new CropState()), true));

        Menu filters = new Menu("Фільтри");

        filters.getItems().addAll(
                item("Чорно-білий", null,
                        () -> facade.applyFilter(ImageFilter.GRAYSCALE), true),
                item("Ретро (сепія)", null,
                        () -> facade.applyFilter(ImageFilter.SEPIA), true),
                item("Теплий", null,
                        () -> facade.applyFilter(ImageFilter.WARM), true),
                item("Холодний", null,
                        () -> facade.applyFilter(ImageFilter.COOL), true),
                item("Негатив", null,
                        () -> facade.applyFilter(ImageFilter.NEGATIVE), true)
        );
        Menu layers = new Menu("Шари");
        layers.getItems().addAll(
                item("Додати шар", null, this::handleAddLayer, true),
                layerItem("Дублювати", KeyCode.J, facade::duplicateSelected),
                layerItem("Видалити", null, facade::deleteSelected),
                layerItem("Підняти вище", null, () -> facade.moveSelected(1)),
                layerItem("Опустити нижче", null, () -> facade.moveSelected(-1)),
                layerItem("Групувати", KeyCode.G, facade::groupSelected),
                layerItem("Розгрупувати", null, facade::ungroupSelected));

        Menu view = new Menu("Вигляд");
        view.getItems().addAll(
                item("Вмістити у вікно", KeyCode.DIGIT0, canvas::fitToWindow, true),
                item("Масштаб 100%", KeyCode.DIGIT1, () -> canvas.zoomTo(1), true),
                item("Збільшити", null, () -> canvas.zoomBy(1.25), true),
                item("Зменшити", null, () -> canvas.zoomBy(0.8), true));

        Menu server = new Menu("Сервер");
        server.getItems().addAll(
                item("Перевірити з'єднання", null, this::checkServer, false),
                item("Нещодавні зображення", null, this::handleRecentImages, false));

        return new MenuBar(file, image, filters, layers, view, server);
    }

    // Панель інструментів

    private ToolBar buildToolBar() {
        ToggleGroup tools = new ToggleGroup();
        moveTool.setToggleGroup(tools);
        cropTool.setToggleGroup(tools);

        setup(moveTool, () -> selectTool(new MoveState()), true);
        setup(cropTool, () -> selectTool(new CropState()), true);
        setup(applyCrop, () -> {
            if (canvas.getTool().canApply()) canvas.getTool().apply(canvas);
        }, true);

        setup(undoBtn, this::handleUndo, true);
        setup(redoBtn, this::handleRedo, true);
        undoBtn.setTooltip(new Tooltip("Скасувати"));
        redoBtn.setTooltip(new Tooltip("Повторити"));
        applyCrop.getStyleClass().add("accent");

        return new ToolBar(
                button("Відкрити", this::handleOpen, false),
                button("Зберегти", this::handleSave, true),
                undoBtn, redoBtn,
                moveTool, cropTool, applyCrop,
                button("⟳ 90°", () -> handleRotate(90), true),
                button("Розмір", this::handleResize, true),
                button("Вмістити у вікно", canvas::fitToWindow, true)
        );
    }

    private void selectTool(ToolState tool) {
        canvas.setTool(tool);
        canvas.requestFocus();
    }

    // Панель шарів

    private VBox buildLayersPanel() {
        Label title = new Label("Шари");
        title.getStyleClass().add("panel-title");

        layerTree.setCellFactory(tree -> new LayerCell());
        layerTree.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, selected) -> {
                    if (!syncingUi && selected != null) {
                        facade.select(selected.getValue());
                    }
                });

        VBox.setVgrow(layerTree, Priority.ALWAYS);

        opacity.setOnMousePressed(e -> facade.beginInteractiveChange());
        opacity.setOnMouseReleased(e -> facade.endInteractiveChange());

        opacity.valueProperty().addListener((obs, old, value) -> {
            opacityValue.setText(Math.round(value.doubleValue()) + "%");

            if (!syncingUi && facade.getSelection() != null) {
                run(() -> facade.setSelectedOpacity(value.doubleValue() / 100));
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox opacityHeader = new HBox(
                new Label("Непрозорість"), spacer, opacityValue
        );

        opacity.setMaxWidth(Double.MAX_VALUE);

        VBox opacityBox = new VBox(6, opacityHeader, opacity);
        layerControls.add(opacityBox);

        HBox buttons = new HBox(5,
                button("+", this::handleAddLayer, true),
                layerButton("⧉", facade::duplicateSelected),
                layerButton("✕", facade::deleteSelected),
                layerButton("▲", () -> facade.moveSelected(1)),
                layerButton("▼", () -> facade.moveSelected(-1))
        );

        buttons.setAlignment(Pos.CENTER);

        Button recent = button(
                "Нещодавні зображення",
                this::handleRecentImages,
                false
        );

        recent.setMaxWidth(Double.MAX_VALUE);

        VBox panel = new VBox(
                10, title, layerTree, opacityBox,
                buttons, new Separator(), recent
        );

        panel.setPadding(new Insets(10));
        panel.setPrefWidth(280);
        panel.setStyle("-fx-min-width: 280px;");
        panel.getStyleClass().add("side-panel");

        return panel;
    }
    private HBox buildStatusBar() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        statusTool.setMaxWidth(420);
        statusTool.setMinWidth(0);

        HBox bar = new HBox(12, statusTool, spacer, statusDoc, statusZoom, statusServer);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(5, 10, 5, 10));
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    // Оновлення інтерфейсу

    private void refresh() {
        syncingUi = true;
        try {
            boolean hasDoc = facade.hasDocument();
            LayerComponent selected = facade.getSelection();

            documentControls.forEach(n -> n.setDisable(!hasDoc));
            documentItems.forEach(n -> n.setDisable(!hasDoc));
            layerControls.forEach(n -> n.setDisable(!hasDoc || selected == null));
            layerItems.forEach(n -> n.setDisable(!hasDoc || selected == null));

            undoBtn.setDisable(!facade.canUndo());
            redoBtn.setDisable(!facade.canRedo());

            refreshTree();

            opacity.setValue(selected == null ? 100 : selected.getOpacity() * 100);
            stage.setTitle(facade.getTitle());

            if (hasDoc) {
                ImageDocument doc = facade.getDocument();
                statusDoc.setText(doc.getWidth() + " × " + doc.getHeight()
                        + " px · Шарів: " + doc.getRoot().countImageLayers());
            } else {
                statusDoc.setText("");
            }
        } finally {
            syncingUi = false;
        }

        canvas.refresh();
        updateToolUi();
    }

    private void updateToolUi() {
        ToolState tool = canvas.getTool();
        boolean cropping = tool instanceof CropState;

        moveTool.setSelected(tool instanceof MoveState);
        cropTool.setSelected(cropping);
        applyCrop.setVisible(cropping);
        applyCrop.setManaged(cropping);
        applyCrop.setDisable(!facade.hasDocument() || !tool.canApply());

        if (!busy) statusTool.setText(tool.getName() + " — " + tool.getHint());

        statusZoom.setText(facade.hasDocument()
                ? Math.round(canvas.getZoom() * 100) + "%" : "");
    }

    // Дерево шарів

    private void refreshTree() {
        if (!facade.hasDocument()) {
            layerTree.setRoot(null);
            return;
        }

        LayerComponent documentRoot = facade.getDocument().getRoot();
        TreeItem<LayerComponent> treeRoot = layerTree.getRoot();

        if (!sameTree(treeRoot, documentRoot)) {
            treeRoot = buildTree(documentRoot);
            layerTree.setRoot(treeRoot);
        } else {
            layerTree.refresh();
        }

        LayerComponent selected = facade.getSelection();
        TreeItem<LayerComponent> item = selected == null
                ? treeRoot : findItem(treeRoot, selected);

        if (item != null) layerTree.getSelectionModel().select(item);
    }

    private boolean sameTree(TreeItem<LayerComponent> item, LayerComponent layer) {
        if (item == null || item.getValue() != layer) return false;

        List<LayerComponent> children = layer.getChildren();
        if (item.getChildren().size() != children.size()) return false;

        for (int i = 0; i < children.size(); i++) {
            if (!sameTree(item.getChildren().get(i),
                    children.get(children.size() - 1 - i))) return false;
        }
        return true;
    }

    private TreeItem<LayerComponent> buildTree(LayerComponent layer) {
        TreeItem<LayerComponent> item = new TreeItem<>(layer);
        item.setExpanded(true);
        List<LayerComponent> children = layer.getChildren();

        for (int i = children.size() - 1; i >= 0; i--) {
            item.getChildren().add(buildTree(children.get(i)));
        }
        return item;
    }

    private TreeItem<LayerComponent> findItem(
            TreeItem<LayerComponent> item, LayerComponent layer) {
        if (item.getValue() == layer) return item;

        for (TreeItem<LayerComponent> child : item.getChildren()) {
            TreeItem<LayerComponent> found = findItem(child, layer);
            if (found != null) return found;
        }
        return null;
    }

    private class LayerCell extends TreeCell<LayerComponent> {
        private final CheckBox visible = new CheckBox();
        private final ImageView preview = new ImageView();
        private final Label name = new Label();
        private final HBox content = new HBox(6, visible, preview, name);

        LayerCell() {
            content.setAlignment(Pos.CENTER_LEFT);
            preview.setFitWidth(32);
            preview.setFitHeight(32);
            preview.setPreserveRatio(true);

            visible.setOnAction(e -> {
                if (getItem() != null) {
                    run(() -> facade.setVisible(getItem(), visible.isSelected()));
                }
            });

            setOnMouseClicked(e -> {
                LayerComponent layer = getItem();
                if (e.getClickCount() == 2 && layer != null
                        && facade.hasDocument()
                        && layer != facade.getDocument().getRoot()) {
                    Dialogs.askText(stage, "Перейменування",
                                    "Назва шару:", layer.getName())
                            .ifPresent(text -> run(() -> facade.rename(layer, text)));
                }
            });
        }

        @Override
        protected void updateItem(LayerComponent layer, boolean empty) {
            super.updateItem(layer, empty);
            setText(null);

            if (empty || layer == null || !facade.hasDocument()) {
                preview.setImage(null);
                setGraphic(null);
                return;
            }

            boolean isRoot = layer == facade.getDocument().getRoot();
            visible.setVisible(!isRoot);
            visible.setManaged(!isRoot);
            visible.setSelected(layer.isVisible());
            name.setText(layer.getName());

            boolean isImage = layer instanceof ImageLayer;
            preview.setVisible(isImage);
            preview.setManaged(isImage);

            if (layer instanceof ImageLayer imageLayer) {
                preview.setImage(FxImages.thumbnail(imageLayer.getImage(), 32));
            } else {
                preview.setImage(null);
            }

            name.setOpacity(layer.isVisible() ? 1 : 0.45);
            setGraphic(content);
        }
    }

    // Робота з файлами

    private FileChooser openChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);

        if (lastDir != null && lastDir.isDirectory()) {
            chooser.setInitialDirectory(lastDir);
        }

        List<String> extensions = new ArrayList<>();
        for (ImageFormat format : facade.getSupportedFormats()) {
            for (String ext : format.extensions()) extensions.add("*." + ext);
        }

        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Зображення (JPEG, PNG, BMP, TIFF, GIF)", extensions));
        return chooser;
    }

    private void openFile(File file, Runnable onSuccess) {
        lastDir = file.getParentFile();
        async("Відкриття…", () -> facade.openImage(file), onSuccess);
    }

    private void addLayers(List<File> files) {
        if (files.isEmpty()) return;

        File file = files.get(0);
        lastDir = file.getParentFile();
        async("Додавання шару…", () -> facade.addImageLayer(file),
                () -> addLayers(files.subList(1, files.size())));
    }

    private void setupDragAndDrop() {
        root.setOnDragOver(e -> {
            if (!busy && e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });

        root.setOnDragDropped(e -> {
            List<File> files = e.getDragboard().getFiles();
            boolean accepted = !busy && !files.isEmpty();
            e.setDropCompleted(accepted);
            e.consume();

            if (!accepted) return;

            if (facade.hasDocument()) {
                addLayers(files);
            } else {
                openFile(files.get(0),
                        () -> addLayers(files.subList(1, files.size())));
            }
        });
    }

    private boolean confirmDiscard() {
        return !facade.hasDocument() || !facade.isDirty()
                || Dialogs.confirm(stage, "Є незбережені зміни. Продовжити?");
    }

    // Перевірка сервера

    private void checkServer() {
        statusServer.setText("Сервер: перевірка…");

        facade.checkServer().whenComplete((available, error) ->
                Platform.runLater(() -> {
                    boolean online = error == null && Boolean.TRUE.equals(available);
                    statusServer.setText(online ? "Сервер: онлайн" : "Сервер: офлайн");
                    statusServer.getStyleClass().removeAll("online", "offline");
                    statusServer.getStyleClass().add(online ? "online" : "offline");
                }));
    }

    // Виконання операцій

    private void run(Runnable action) {
        if (busy) return;
        try {
            action.run();
        } catch (RuntimeException e) {
            showError(e);
        }
    }

    private void async(String message, Supplier<CompletableFuture<?>> action,
                       Runnable onSuccess) {
        if (busy) return;
        setBusy(true, message);

        try {
            action.get().whenComplete((result, error) ->
                    Platform.runLater(() -> {
                        setBusy(false, null);
                        if (error != null) showError(error);
                        else if (onSuccess != null) onSuccess.run();
                    }));
        } catch (RuntimeException e) {
            setBusy(false, null);
            showError(e);
        }
    }

    private void setBusy(boolean value, String message) {
        busy = value;
        root.getTop().setDisable(value);
        root.getRight().setDisable(value);
        canvas.setDisable(value);

        if (value) statusTool.setText(message);
        else updateToolUi();
    }

    private void showError(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) {
            error = error.getCause();
        }
        Dialogs.error(stage, error);
    }

    // Створення кнопок і пунктів меню

    private MenuItem item(String text, KeyCode key, Runnable action, boolean needsDoc) {
        MenuItem item = new MenuItem(text);
        if (key != null) item.setAccelerator(shortcut(key));
        item.setOnAction(e -> run(action));
        if (needsDoc) documentItems.add(item);
        return item;
    }

    private MenuItem layerItem(String text, KeyCode key, Runnable action) {
        MenuItem item = item(text, key, action, true);
        layerItems.add(item);
        return item;
    }

    private KeyCombination shortcut(KeyCode key) {
        return new KeyCodeCombination(key, KeyCombination.SHORTCUT_DOWN);
    }

    private Button button(String text, Runnable action, boolean needsDoc) {
        Button button = new Button(text);
        setup(button, action, needsDoc);
        return button;
    }

    private Button layerButton(String text, Runnable action) {
        Button button = button(text, action, true);
        layerControls.add(button);
        return button;
    }

    private void setup(ButtonBase button, Runnable action, boolean needsDoc) {
        button.setOnAction(e -> run(action));
        button.setFocusTraversable(false);
        if (needsDoc) documentControls.add(button);
    }
}