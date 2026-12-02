package net.security.infosec.models.entity;

public enum Role {
    WORKER("Пользователь"),
    MANAGER("Управляющий"),
    MANAGER_ADN_KEP("Менеджер AD и КЭП"),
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

    public boolean isManager() {
        return this == MANAGER || this == MANAGER_ADN_KEP;
    }
}
