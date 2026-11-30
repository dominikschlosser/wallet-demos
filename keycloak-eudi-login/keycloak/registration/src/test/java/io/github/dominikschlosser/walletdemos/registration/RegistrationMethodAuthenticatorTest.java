package io.github.dominikschlosser.walletdemos.registration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.sessions.AuthenticationSessionModel;

class RegistrationMethodAuthenticatorTest {

    private final FormMocks mocks = new FormMocks();

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);

    private final RegistrationMethodAuthenticator authenticator = new RegistrationMethodAuthenticator();

    RegistrationMethodAuthenticatorTest() {
        when(context.getSession()).thenReturn(mocks.session);
        when(context.form()).thenReturn(mocks.form);
        when(context.getHttpRequest()).thenReturn(mocks.request);
        when(context.getAuthenticationSession()).thenReturn(authSession);
        AuthenticatorConfigModel config = new AuthenticatorConfigModel();
        config.setConfig(Map.of(RegistrationMethodAuthenticatorFactory.IDENTITY_PROVIDER, "bundid"));
        when(context.getAuthenticatorConfig()).thenReturn(config);
    }

    @Test
    void showsTheRegistrationMethods() {
        authenticator.authenticate(context);

        verify(mocks.form).setAttribute("loginMethodTitle", "registrationMethodTitle");
        verify(mocks.form).setAttribute("loginMethods", List.of("wallet", "identity-provider", "password-and-totp"));
        verify(mocks.form).setAttribute("identityProviderName", "BundID");
        verify(context).challenge(mocks.page);
    }

    @Test
    void recordsTheChosenMethodForTheConditionAndSetsItUp() {
        mocks.submit("wallet");

        authenticator.action(context);

        verify(authSession).setAuthNote(RegistrationMethodAuthenticator.METHOD_NOTE, "wallet");
        verify(authSession).addRequiredAction("backup-login-method");
        verify(context).success();
    }

    @Test
    void makesTheIdentityProviderLinkMandatory() {
        mocks.submit("identity-provider");

        authenticator.action(context);

        verify(authSession).addRequiredAction("idp_link");
        verify(context).success();
    }

    @Test
    void showsTheMethodsAgainWithAnErrorForAMethodItDoesNotOffer() {
        mocks.submit("skip");

        authenticator.action(context);

        verify(mocks.form).setError(LoginMethodForm.UNKNOWN_METHOD_MESSAGE);
        verify(context).challenge(mocks.page);
        verify(context, never()).success();
        verify(authSession, never()).setAuthNote(anyString(), anyString());
    }

    @Test
    void offersNoIdentityProviderWithoutConfiguration() {
        when(context.getAuthenticatorConfig()).thenReturn(null);
        mocks.submit("identity-provider");

        authenticator.action(context);

        verify(mocks.form).setAttribute("loginMethods", List.of("wallet", "password-and-totp"));
        verify(context, never()).success();
        verify(authSession, never()).addRequiredAction(any(String.class));
    }
}
