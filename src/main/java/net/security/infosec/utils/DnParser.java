package net.security.infosec.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Разбор Distinguished Name из Active Directory.
 * OU-цепочка возвращается от ближайшего подразделения к корню.
 */
public final class DnParser {

    private DnParser() {
    }

    public static List<String> ous(String dn) {
        return ous(dn, null);
    }

    public static List<String> ous(String dn, String ignoreOu) {
        if (dn == null || dn.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String rdn : split(dn, ',')) {
            int eq = indexOfUnescaped(rdn, '=');
            if (eq <= 0) {
                continue;
            }
            String type = rdn.substring(0, eq).trim();
            if (!"OU".equalsIgnoreCase(type)) {
                continue;
            }
            String value = unescape(rdn.substring(eq + 1).trim());
            if (value.isBlank()) {
                continue;
            }
            if (ignoreOu != null && !ignoreOu.isBlank() && ignoreOu.equalsIgnoreCase(value)) {
                continue;
            }
            result.add(value);
        }
        return result;
    }

    public static String deepest(String dn, String ignoreOu) {
        List<String> ous = ous(dn, ignoreOu);
        return ous.isEmpty() ? null : ous.get(0);
    }

    /**
     * DN-адреса OU из DN, от ближайшего к корню. Список согласован с {@link #ous(String, String)}.
     */
    public static List<String> ouDns(String dn, String ignoreOu) {
        if (dn == null || dn.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        String current = dn;
        while (true) {
            String parent = parent(current);
            if (parent.isEmpty()) {
                break;
            }
            current = parent;
            List<String> rdns = split(current, ',');
            if (rdns.isEmpty()) {
                break;
            }
            int eq = indexOfUnescaped(rdns.get(0), '=');
            if (eq <= 0) {
                break;
            }
            String type = rdns.get(0).substring(0, eq).trim();
            String value = unescape(rdns.get(0).substring(eq + 1).trim());
            if ("DC".equalsIgnoreCase(type)) {
                break;
            }
            if ("OU".equalsIgnoreCase(type)) {
                if (ignoreOu != null && !ignoreOu.isBlank() && ignoreOu.equalsIgnoreCase(value)) {
                    continue;
                }
                result.add(current);
            }
        }
        return result;
    }

    /**
     * Родительский DN: всё, что после первого RDN.
     */
    public static String parent(String dn) {
        if (dn == null || dn.isBlank()) {
            return "";
        }
        List<String> parts = split(dn, ',');
        if (parts.size() <= 1) {
            return "";
        }
        return String.join(",", parts.subList(1, parts.size()));
    }

    /**
     * Экранирование значения для LDAP-фильтра по RFC 4515.
     */
    public static String escapeFilter(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (char ch : value.toCharArray()) {
            switch (ch) {
                case '\\' -> builder.append("\\5c");
                case '*' -> builder.append("\\2a");
                case '(' -> builder.append("\\28");
                case ')' -> builder.append("\\29");
                case '\u0000' -> builder.append("\\00");
                default -> builder.append(ch);
            }
        }
        return builder.toString();
    }

    private static List<String> split(String value, char separator) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        for (char ch : value.toCharArray()) {
            if (escaped) {
                current.append('\\').append(ch);
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == separator) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (escaped) {
            current.append('\\');
        }
        parts.add(current.toString());
        return parts;
    }

    private static int indexOfUnescaped(String value, char target) {
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == target) {
                return i;
            }
        }
        return -1;
    }

    private static String unescape(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && i + 1 < value.length()) {
                char next = value.charAt(i + 1);
                if (isHex(next) && i + 2 < value.length() && isHex(value.charAt(i + 2))) {
                    builder.append((char) Integer.parseInt(value.substring(i + 1, i + 3), 16));
                    i += 2;
                } else {
                    builder.append(next);
                    i++;
                }
            } else {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private static boolean isHex(char ch) {
        return (ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f') || (ch >= 'A' && ch <= 'F');
    }
}
