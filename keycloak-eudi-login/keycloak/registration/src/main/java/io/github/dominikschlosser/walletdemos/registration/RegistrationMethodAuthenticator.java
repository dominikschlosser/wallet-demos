package io.github.dominikschlosser.walletdemos.registration;

import java.util.Optional;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

final class RegistrationMethodAuthenticator implements Authenticator {

    static final String METHOD_NOTE = "registration-method";

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        context.challenge(form(context).render(context.getSession(), context.form()));
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        LoginMethodForm form = form(context);
        Optional<LoginMethod> chosen = form.chosen(context.getHttpRequest().getDecodedFormParameters());
        if (chosen.isEmpty()) {
            context.challenge(
                    form.render(context.getSession(), context.form().setError(LoginMethodForm.UNKNOWN_METHOD_MESSAGE)));
            return;
        }
        context.getAuthenticationSession().setAuthNote(METHOD_NOTE, chosen.get().formValue());
        LoginMethodSetup.setUpLogin(context.getAuthenticationSession(), chosen.get(), form.identityProviderAlias());
        context.success();
    }

    private static LoginMethodForm form(AuthenticationFlowContext context) {
        AuthenticatorConfigModel config = context.getAuthenticatorConfig();
        String identityProviderAlias = config == null
                ? null
                : config.getConfig().get(RegistrationMethodAuthenticatorFactory.IDENTITY_PROVIDER);
        return LoginMethodForm.of(
                context.getSession(),
                "registrationMethodTitle",
                "registrationMethodInfo",
                identityProviderAlias,
                LoginMethod.WALLET,
                LoginMethod.IDENTITY_PROVIDER,
                LoginMethod.PASSWORD_AND_TOTP);
    }

    @Override
    public boolean requiresUser() {
        return true;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {}

    @Override
    public void close() {}
}
