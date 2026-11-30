package io.github.dominikschlosser.walletdemos.registration;

import org.keycloak.broker.provider.IdpLinkAction;
import org.keycloak.models.Constants;
import org.keycloak.models.UserModel;
import org.keycloak.sessions.AuthenticationSessionModel;

final class LoginMethodSetup {

    private LoginMethodSetup() {}

    static void setUpLogin(AuthenticationSessionModel authSession, LoginMethod method, String identityProviderAlias) {
        if (method == LoginMethod.IDENTITY_PROVIDER) {
            authSession.addRequiredAction(IdpLinkAction.PROVIDER_ID);
        }
        queue(authSession, method, identityProviderAlias);
    }

    static void setUpBackup(AuthenticationSessionModel authSession, LoginMethod method, String identityProviderAlias) {
        queue(authSession, method, identityProviderAlias);
    }

    private static void queue(
            AuthenticationSessionModel authSession, LoginMethod method, String identityProviderAlias) {
        switch (method) {
            case WALLET -> authSession.addRequiredAction(BackupLoginMethodActionFactory.PROVIDER_ID);
            case IDENTITY_PROVIDER -> linkIdentityProvider(authSession, identityProviderAlias);
            case PASSWORD_AND_TOTP -> {
                authSession.addRequiredAction(UserModel.RequiredAction.UPDATE_PASSWORD.name());
                authSession.addRequiredAction(UserModel.RequiredAction.CONFIGURE_TOTP.name());
            }
            case SKIP -> {}
        }
    }

    private static void linkIdentityProvider(AuthenticationSessionModel authSession, String identityProviderAlias) {
        authSession.setClientNote(Constants.KC_ACTION, IdpLinkAction.PROVIDER_ID);
        authSession.setClientNote(Constants.KC_ACTION_PARAMETER, identityProviderAlias);
    }
}
