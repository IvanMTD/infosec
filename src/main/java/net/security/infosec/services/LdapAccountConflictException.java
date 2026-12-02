package net.security.infosec.services;

import org.springframework.security.core.AuthenticationException;

public class LdapAccountConflictException extends AuthenticationException {
    public LdapAccountConflictException(String message) {
        super(message);
    }
}
