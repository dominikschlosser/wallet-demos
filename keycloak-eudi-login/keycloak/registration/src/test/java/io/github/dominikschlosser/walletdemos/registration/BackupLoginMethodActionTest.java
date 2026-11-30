package io.github.dominikschlosser.walletdemos.registration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.RequiredActionContext;
import org.keycloak.models.Constants;
import org.keycloak.models.RequiredActionConfigModel;
import org.keycloak.sessions.AuthenticationSessionModel;

class BackupLoginMethodActionTest {

    private final FormMocks mocks = new FormMocks();

    private final RequiredActionContext context = mock(RequiredActionContext.class);

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);

    private final BackupLoginMethodAction action = new BackupLoginMethodAction();

    BackupLoginMethodActionTest() {
        when(context.getSession()).thenReturn(mocks.session);
        when(context.form()).thenReturn(mocks.form);
        when(context.getHttpRequest()).thenReturn(mocks.request);
        when(context.getAuthenticationSession()).thenReturn(authSession);
        RequiredActionConfigModel config = new RequiredActionConfigModel();
        config.setConfig(Map.of(BackupLoginMethodActionFactory.IDENTITY_PROVIDER, "bundid"));
        when(context.getConfig()).thenReturn(config);
    }

    @Test
    void showsTheBackupMethodsWithSkip() {
        action.requiredActionChallenge(context);

        verify(mocks.form).setAttribute("loginMethodTitle", "backupLoginMethodTitle");
        verify(mocks.form).setAttribute("loginMethods", List.of("identity-provider", "password-and-totp", "skip"));
        verify(context).challenge(mocks.page);
    }

    @Test
    void leavesOutTheIdentityProviderWithoutAConfig() {
        when(context.getConfig()).thenReturn(null);

        action.requiredActionChallenge(context);

        verify(mocks.form).setAttribute("loginMethods", List.of("password-and-totp", "skip"));
        verify(context).challenge(mocks.page);
    }

    @Test
    void linksTheIdentityProviderAsSkippableAction() {
        mocks.submit("identity-provider");

        action.processAction(context);

        verify(authSession).setClientNote(Constants.KC_ACTION, "idp_link");
        verify(authSession).setClientNote(Constants.KC_ACTION_PARAMETER, "bundid");
        verify(authSession, never()).addRequiredAction(any(String.class));
        verify(context).success();
    }

    @Test
    void skipSetsUpNothing() {
        mocks.submit("skip");

        action.processAction(context);

        verifyNoInteractions(authSession);
        verify(context).success();
    }

    @Test
    void refusesTheWallet() {
        mocks.submit("wallet");

        action.processAction(context);

        verify(mocks.form).setError(LoginMethodForm.UNKNOWN_METHOD_MESSAGE);
        verify(context).challenge(mocks.page);
        verify(context, never()).success();
        verify(authSession, never()).setClientNote(anyString(), anyString());
    }
}
