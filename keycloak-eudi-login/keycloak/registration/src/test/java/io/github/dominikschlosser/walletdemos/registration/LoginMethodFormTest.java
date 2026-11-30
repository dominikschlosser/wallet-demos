package io.github.dominikschlosser.walletdemos.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.MultivaluedHashMap;
import org.junit.jupiter.api.Test;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderStorageProvider;
import org.keycloak.models.KeycloakSession;

class LoginMethodFormTest {

    private final KeycloakSession session = mock(KeycloakSession.class);

    private final IdentityProviderStorageProvider identityProviders = mock(IdentityProviderStorageProvider.class);

    LoginMethodFormTest() {
        when(session.identityProviders()).thenReturn(identityProviders);
    }

    @Test
    void offersAnEnabledIdentityProvider() {
        when(identityProviders.getByAlias("bundid")).thenReturn(identityProvider("bundid", true));

        LoginMethodForm form = registrationForm("bundid");

        assertThat(form.methods())
                .containsExactly(LoginMethod.WALLET, LoginMethod.IDENTITY_PROVIDER, LoginMethod.PASSWORD_AND_TOTP);
        assertThat(form.identityProviderAlias()).isEqualTo("bundid");
    }

    @Test
    void leavesOutADisabledIdentityProvider() {
        when(identityProviders.getByAlias("bundid")).thenReturn(identityProvider("bundid", false));

        assertThat(registrationForm("bundid").methods())
                .containsExactly(LoginMethod.WALLET, LoginMethod.PASSWORD_AND_TOTP);
    }

    @Test
    void leavesOutAnUnknownOrUnconfiguredIdentityProvider() {
        assertThat(registrationForm("missing").methods())
                .containsExactly(LoginMethod.WALLET, LoginMethod.PASSWORD_AND_TOTP);
        assertThat(registrationForm(null).methods()).containsExactly(LoginMethod.WALLET, LoginMethod.PASSWORD_AND_TOTP);
    }

    @Test
    void acceptsOnlyAnOfferedMethod() {
        LoginMethodForm form = registrationForm(null);

        assertThat(form.chosen(formWith("password-and-totp"))).contains(LoginMethod.PASSWORD_AND_TOTP);
        assertThat(form.chosen(formWith("identity-provider"))).isEmpty();
        assertThat(form.chosen(formWith("skip"))).isEmpty();
        assertThat(form.chosen(formWith("anything"))).isEmpty();
        assertThat(form.chosen(new MultivaluedHashMap<>())).isEmpty();
    }

    private LoginMethodForm registrationForm(String identityProviderAlias) {
        return LoginMethodForm.of(
                session,
                "title",
                "info",
                identityProviderAlias,
                LoginMethod.WALLET,
                LoginMethod.IDENTITY_PROVIDER,
                LoginMethod.PASSWORD_AND_TOTP);
    }

    private static IdentityProviderModel identityProvider(String alias, boolean enabled) {
        IdentityProviderModel model = new IdentityProviderModel();
        model.setAlias(alias);
        model.setEnabled(enabled);
        return model;
    }

    private static MultivaluedHashMap<String, String> formWith(String method) {
        MultivaluedHashMap<String, String> form = new MultivaluedHashMap<>();
        form.putSingle("method", method);
        return form;
    }
}
