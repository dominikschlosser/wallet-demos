package io.github.dominikschlosser.walletdemos.registration;

import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.utils.KeycloakModelUtils;

record LoginMethodForm(
        String titleKey, String infoKey, List<LoginMethod> methods, IdentityProviderModel identityProvider) {

    static final String TEMPLATE = "login-method.ftl";

    static final String METHOD_PARAMETER = "method";

    static final String UNKNOWN_METHOD_MESSAGE = "loginMethodUnknown";

    static LoginMethodForm of(
            KeycloakSession session,
            String titleKey,
            String infoKey,
            String identityProviderAlias,
            LoginMethod... offered) {
        IdentityProviderModel identityProvider = enabledIdentityProvider(session, identityProviderAlias);
        List<LoginMethod> methods = Arrays.stream(offered)
                .filter(method -> method != LoginMethod.IDENTITY_PROVIDER || identityProvider != null)
                .toList();
        return new LoginMethodForm(titleKey, infoKey, methods, identityProvider);
    }

    Optional<LoginMethod> chosen(MultivaluedMap<String, String> formParameters) {
        return LoginMethod.ofFormValue(formParameters.getFirst(METHOD_PARAMETER))
                .filter(methods::contains);
    }

    String identityProviderAlias() {
        return identityProvider == null ? null : identityProvider.getAlias();
    }

    Response render(KeycloakSession session, LoginFormsProvider form) {
        form.setAttribute("loginMethodTitle", titleKey)
                .setAttribute("loginMethodInfo", infoKey)
                .setAttribute(
                        "loginMethods",
                        methods.stream().map(LoginMethod::formValue).toList());
        if (identityProvider != null) {
            form.setAttribute(
                    "identityProviderName",
                    KeycloakModelUtils.getIdentityProviderDisplayName(session, identityProvider));
        }
        return form.createForm(TEMPLATE);
    }

    private static IdentityProviderModel enabledIdentityProvider(KeycloakSession session, String alias) {
        if (alias == null || alias.isBlank()) {
            return null;
        }
        IdentityProviderModel identityProvider = session.identityProviders().getByAlias(alias);
        return identityProvider != null && identityProvider.isEnabled() ? identityProvider : null;
    }
}
