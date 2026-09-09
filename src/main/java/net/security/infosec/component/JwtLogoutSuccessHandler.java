package net.security.infosec.component;

import net.security.infosec.utils.NamingUtil;
import org.springframework.http.ResponseCookie;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.WebFilterExchange;
import org.springframework.security.web.server.authentication.logout.RedirectServerLogoutSuccessHandler;
import reactor.core.publisher.Mono;

public class JwtLogoutSuccessHandler extends RedirectServerLogoutSuccessHandler {
    private final boolean cookieSecure;

    public JwtLogoutSuccessHandler(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    @Override
    public Mono<Void> onLogoutSuccess(WebFilterExchange webFilterExchange, Authentication authentication) {
        ServerHttpResponse response = webFilterExchange.getExchange().getResponse();

        response.addCookie(ResponseCookie.from(NamingUtil.getInstance().getAccessName(), "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build());
        response.addCookie(ResponseCookie.from(NamingUtil.getInstance().getRefreshName(), "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build());

        return super.onLogoutSuccess(webFilterExchange, authentication);
    }
}
