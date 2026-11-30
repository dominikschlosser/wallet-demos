package io.github.dominikschlosser.walletdemos.registration;

import java.util.List;
import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.provider.ProviderConfigurationBuilder;

public final class RegistrationMethodAuthenticatorFactory implements AuthenticatorFactory {

    public static final String PROVIDER_ID = "registration-method";

    public static final String IDENTITY_PROVIDER = "identityProvider";

    private static final RegistrationMethodAuthenticator SINGLETON = new RegistrationMethodAuthenticator();

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "Registration method";
    }

    @Override
    public String getHelpText() {
        return "Lets a newly registered user choose a login method: the wallet, the identity provider, or a "
                + "password and authenticator app. For the wallet, put 'OID4VP presentation' after this step, "
                + "under the condition 'Condition - registration method', and enable the required action "
                + "'Add a backup login'.";
    }

    @Override
    public String getReferenceCategory() {
        return null;
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return ProviderConfigurationBuilder.create()
                .property()
                .name(IDENTITY_PROVIDER)
                .label("Identity provider")
                .helpText("Alias of the identity provider the user can link instead of the wallet. When empty, "
                        + "the page offers no identity provider.")
                .type(ProviderConfigProperty.STRING_TYPE)
                .add()
                .build();
    }

    @Override
    public AuthenticationExecutionModel.Requirement[] getRequirementChoices() {
        return new AuthenticationExecutionModel.Requirement[] {
            AuthenticationExecutionModel.Requirement.REQUIRED, AuthenticationExecutionModel.Requirement.DISABLED
        };
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public Authenticator create(KeycloakSession session) {
        return SINGLETON;
    }

    @Override
    public void init(Config.Scope config) {}

    @Override
    public void postInit(KeycloakSessionFactory factory) {}

    @Override
    public void close() {}
}
