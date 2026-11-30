package io.github.dominikschlosser.walletdemos.registration;

import java.util.List;
import org.keycloak.Config;
import org.keycloak.authentication.RequiredActionFactory;
import org.keycloak.authentication.RequiredActionProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.provider.ProviderConfigurationBuilder;

public final class BackupLoginMethodActionFactory implements RequiredActionFactory {

    public static final String PROVIDER_ID = "backup-login-method";

    public static final String IDENTITY_PROVIDER = "identityProvider";

    private static final BackupLoginMethodAction SINGLETON = new BackupLoginMethodAction();

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayText() {
        return "Add a backup login";
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public List<ProviderConfigProperty> getConfigMetadata() {
        return ProviderConfigurationBuilder.create()
                .property()
                .name(IDENTITY_PROVIDER)
                .label("Identity provider")
                .helpText("Alias of the identity provider the user can link as backup. When empty, the page "
                        + "offers no identity provider.")
                .type(ProviderConfigProperty.STRING_TYPE)
                .add()
                .build();
    }

    @Override
    public RequiredActionProvider create(KeycloakSession session) {
        return SINGLETON;
    }

    @Override
    public void init(Config.Scope config) {}

    @Override
    public void postInit(KeycloakSessionFactory factory) {}

    @Override
    public void close() {}
}
