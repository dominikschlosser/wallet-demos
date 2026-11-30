package io.github.dominikschlosser.walletdemos.registration;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.conditional.ConditionalAuthenticator;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

final class RegistrationMethodCondition implements ConditionalAuthenticator {

    static final RegistrationMethodCondition SINGLETON = new RegistrationMethodCondition();

    @Override
    public boolean matchCondition(AuthenticationFlowContext context) {
        AuthenticatorConfigModel config = context.getAuthenticatorConfig();
        if (config == null) {
            return false;
        }
        String method = config.getConfig().get(RegistrationMethodConditionFactory.METHOD);
        return method != null
                && method.equals(
                        context.getAuthenticationSession().getAuthNote(RegistrationMethodAuthenticator.METHOD_NOTE));
    }

    @Override
    public void action(AuthenticationFlowContext context) {}

    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {}

    @Override
    public void close() {}
}
