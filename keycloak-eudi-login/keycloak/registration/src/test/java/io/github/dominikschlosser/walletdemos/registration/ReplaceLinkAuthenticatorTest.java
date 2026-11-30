package io.github.dominikschlosser.walletdemos.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.sessions.AuthenticationSessionModel;

class ReplaceLinkAuthenticatorTest {

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);

    private final ReplaceLinkAuthenticator authenticator = new ReplaceLinkAuthenticator();

    ReplaceLinkAuthenticatorTest() {
        when(context.getAuthenticationSession()).thenReturn(authSession);
    }

    @Test
    void asksKeycloakToReplaceTheLinkAtTheEndOfTheFirstBrokerLogin() {
        authenticator.authenticate(context);

        verify(authSession).setAuthNote("OVERRIDE_LINK", "true");
        verify(context).success();
    }

    @Test
    void runsBeforeTheUserIsKnown() {
        assertThat(authenticator.requiresUser()).isFalse();
    }
}
