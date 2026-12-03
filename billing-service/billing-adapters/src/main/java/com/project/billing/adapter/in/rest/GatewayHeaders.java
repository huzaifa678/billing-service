package com.project.billing.adapter.in.rest;

/**
 * Names of the trusted headers the api-gateway injects after authenticating a request. The gateway
 * validates the JWT, strips any client-supplied copy of these headers, and sets them from the
 * token's claims — so a controller may treat {@link #USER_ID} as the authenticated caller's identity
 * without re-validating the token.
 */
public final class GatewayHeaders {

    /** The authenticated user's id (Keycloak subject), set by the gateway's IdentityForwardMiddleware. */
    public static final String USER_ID = "X-User-Id";

    private GatewayHeaders() {
    }
}
