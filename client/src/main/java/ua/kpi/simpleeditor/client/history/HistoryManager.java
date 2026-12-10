package ua.kpi.simpleeditor.client.history;

import ua.kpi.simpleeditor.client.model.DocumentMemento;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Керування історією змін документа.
 * Патерн Memento — Caretaker.
 */
public class HistoryManager {

    private final int limit;

    private final Deque<DocumentMemento> undoStack =
            new ArrayDeque<>();

    private final Deque<DocumentMemento> redoStack =
            new ArrayDeque<>();

    public HistoryManager(int limit) {

        if (limit < 1) {
            throw new IllegalArgumentException(
                    "Розмір історії має бути більше нуля."
            );
        }

        this.limit = limit;
    }

    // Збереження стану перед зміною

    public void push(DocumentMemento beforeChange) {

        undoStack.push(beforeChange);

        if (undoStack.size() > limit) {
            undoStack.removeLast();
        }

        redoStack.clear();
    }

    // Скасування останньої операції

    public DocumentMemento undo(DocumentMemento current) {

        if (undoStack.isEmpty()) {
            return null;
        }

        redoStack.push(current);

        return undoStack.pop();
    }

    // Повторення скасованої операції

    public DocumentMemento redo(DocumentMemento current) {

        if (redoStack.isEmpty()) {
            return null;
        }

        undoStack.push(current);

        return redoStack.pop();
    }

    // Перевірка можливості скасування

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    // Перевірка можливості повторення

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    // Очищення історії

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }
}
