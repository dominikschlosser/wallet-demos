package io.github.dominikschlosser.walletdemos.registration;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.keycloak.models.Constants;
import org.keycloak.sessions.AuthenticationSessionModel;

class LoginMethodSetupTest {

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);

    @AfterEach
    void noOtherChanges() {
        verifyNoMoreInteractions(authSession);
    }

    @Test
    void walletLoginQueuesTheBackupPage() {
        LoginMethodSetup.setUpLogin(authSession, LoginMethod.WALLET, "bundid");

        verify(authSession).addRequiredAction("backup-login-method");
    }

    @Test
    void identityProviderLoginLinksTheIdentityProviderAsEnforcedAction() {
        LoginMethodSetup.setUpLogin(authSession, LoginMethod.IDENTITY_PROVIDER, "bundid");

        verify(authSession).addRequiredAction("idp_link");
        verify(authSession).setClientNote(Constants.KC_ACTION, "idp_link");
        verify(authSession).setClientNote(Constants.KC_ACTION_PARAMETER, "bundid");
    }

    @Test
    void identityProviderBackupLinksTheIdentityProviderAsApplicationInitiatedActionOnly() {
        LoginMethodSetup.setUpBackup(authSession, LoginMethod.IDENTITY_PROVIDER, "bundid");

        verify(authSession).setClientNote(Constants.KC_ACTION, "idp_link");
        verify(authSession).setClientNote(Constants.KC_ACTION_PARAMETER, "bundid");
    }

    @Test
    void passwordAndTotpQueuesBothRequiredActions() {
        LoginMethodSetup.setUpLogin(authSession, LoginMethod.PASSWORD_AND_TOTP, "bundid");

        verify(authSession).addRequiredAction("UPDATE_PASSWORD");
        verify(authSession).addRequiredAction("CONFIGURE_TOTP");
    }

    @Test
    void passwordAndTotpBackupQueuesBothRequiredActions() {
        LoginMethodSetup.setUpBackup(authSession, LoginMethod.PASSWORD_AND_TOTP, "bundid");

        verify(authSession).addRequiredAction("UPDATE_PASSWORD");
        verify(authSession).addRequiredAction("CONFIGURE_TOTP");
    }

    @Test
    void skipQueuesNothing() {
        LoginMethodSetup.setUpBackup(authSession, LoginMethod.SKIP, "bundid");

        verifyNoInteractions(authSession);
    }
}
