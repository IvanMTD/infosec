package net.security.infosec.services;

import org.springframework.security.core.AuthenticationException;

public class LdapUnavailableException extends AuthenticationException {
    public LdapUnavailableException(String message) {
        super(message);
    }

    public LdapUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
