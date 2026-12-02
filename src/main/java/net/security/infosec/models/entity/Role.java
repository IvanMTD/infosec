package net.security.infosec.models.entity;

public enum Role {
    WORKER("Пользователь"),
    MANAGER("Управляющий"),
    DIRECTOR("Контролирующий"),
    ADMIN("Администратор"),
    GUIDE_ADMIN("Администратор справочника");

    private final String title;

    Role(String title){
        this.title = title;
    }

    public String getTitle(){
        return title;
    }
}
