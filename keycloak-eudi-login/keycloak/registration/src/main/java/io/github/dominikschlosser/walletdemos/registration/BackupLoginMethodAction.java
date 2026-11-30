package io.github.dominikschlosser.walletdemos.registration;

import java.util.Optional;
import org.keycloak.authentication.RequiredActionContext;
import org.keycloak.authentication.RequiredActionProvider;
import org.keycloak.models.RequiredActionConfigModel;

final class BackupLoginMethodAction implements RequiredActionProvider {

    @Override
    public void evaluateTriggers(RequiredActionContext context) {}

    @Override
    public void requiredActionChallenge(RequiredActionContext context) {
        context.challenge(form(context).render(context.getSession(), context.form()));
    }

    @Override
    public void processAction(RequiredActionContext context) {
        LoginMethodForm form = form(context);
        Optional<LoginMethod> chosen = form.chosen(context.getHttpRequest().getDecodedFormParameters());
        if (chosen.isEmpty()) {
            context.challenge(
                    form.render(context.getSession(), context.form().setError(LoginMethodForm.UNKNOWN_METHOD_MESSAGE)));
            return;
        }
        LoginMethodSetup.setUpBackup(context.getAuthenticationSession(), chosen.get(), form.identityProviderAlias());
        context.success();
    }

    private static LoginMethodForm form(RequiredActionContext context) {
        RequiredActionConfigModel config = context.getConfig();
        String identityProviderAlias =
                config == null ? null : config.getConfigValue(BackupLoginMethodActionFactory.IDENTITY_PROVIDER);
        return LoginMethodForm.of(
                context.getSession(),
                "backupLoginMethodTitle",
                "backupLoginMethodInfo",
                identityProviderAlias,
                LoginMethod.IDENTITY_PROVIDER,
                LoginMethod.PASSWORD_AND_TOTP,
                LoginMethod.SKIP);
    }

    @Override
    public void close() {}
}
