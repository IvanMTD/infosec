package net.security.infosec.models.entity;

import java.util.List;

public record LdapUser(
        String dn,
        String email,
        String login,
        String firstName,
        String lastName,
        String middleName,
        String position,
        String phone,
        String personalPhone,
        int userAccountControl,
        long lockoutTime,
        List<String> orgChain,
        List<String> orgDns
) {
    public boolean disabled() {
        return (userAccountControl >= 0 && (userAccountControl & 2) != 0) || lockoutTime > 0;
    }

    public String fullName() {
        StringBuilder builder = new StringBuilder();
        append(builder, lastName);
        append(builder, firstName);
        append(builder, middleName);
        return builder.toString().trim();
    }

    private void append(StringBuilder builder, String value) {
        if (value != null && !value.isBlank()) {
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(value.trim());
        }
    }
}
