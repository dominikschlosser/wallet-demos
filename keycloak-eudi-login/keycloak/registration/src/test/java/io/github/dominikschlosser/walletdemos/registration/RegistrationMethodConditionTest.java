package io.github.dominikschlosser.walletdemos.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.sessions.AuthenticationSessionModel;

class RegistrationMethodConditionTest {

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);

    RegistrationMethodConditionTest() {
        when(context.getAuthenticationSession()).thenReturn(authSession);
    }

    @Test
    void matchesTheChosenMethod() {
        configure("wallet");
        when(authSession.getAuthNote("registration-method")).thenReturn("wallet");

        assertThat(RegistrationMethodCondition.SINGLETON.matchCondition(context))
                .isTrue();
    }

    @Test
    void doesNotMatchAnotherMethod() {
        configure("wallet");
        when(authSession.getAuthNote("registration-method")).thenReturn("password-and-totp");

        assertThat(RegistrationMethodCondition.SINGLETON.matchCondition(context))
                .isFalse();
    }

    @Test
    void doesNotMatchWithoutAChoice() {
        configure("wallet");

        assertThat(RegistrationMethodCondition.SINGLETON.matchCondition(context))
                .isFalse();
    }

    @Test
    void doesNotMatchWithoutConfiguration() {
        when(authSession.getAuthNote("registration-method")).thenReturn("wallet");

        assertThat(RegistrationMethodCondition.SINGLETON.matchCondition(context))
                .isFalse();
    }

    private void configure(String method) {
        AuthenticatorConfigModel config = new AuthenticatorConfigModel();
        config.setConfig(Map.of("method", method));
        when(context.getAuthenticatorConfig()).thenReturn(config);
    }
}
