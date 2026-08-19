package net.security.infosec.models.entity;

public enum DocumentVisibility {
    COMMON("Общая"),
    PRIVATE("Приватная"),
    MANAGER("Руководительская");

    private final String title;

    DocumentVisibility(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}
