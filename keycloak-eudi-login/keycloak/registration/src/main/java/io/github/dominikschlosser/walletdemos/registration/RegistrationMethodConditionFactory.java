package io.github.dominikschlosser.walletdemos.registration;

import java.util.Arrays;
import java.util.List;
import org.keycloak.Config;
import org.keycloak.authentication.authenticators.conditional.ConditionalAuthenticator;
import org.keycloak.authentication.authenticators.conditional.ConditionalAuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.provider.ProviderConfigurationBuilder;

public final class RegistrationMethodConditionFactory implements ConditionalAuthenticatorFactory {

    public static final String PROVIDER_ID = "conditional-registration-method";

    public static final String METHOD = "method";

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "Condition - registration method";
    }

    @Override
    public String getHelpText() {
        return "Matches when the user chose the configured method in the 'Registration method' step.";
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return ProviderConfigurationBuilder.create()
                .property()
                .name(METHOD)
                .label("Method")
                .helpText("The method that makes this condition true.")
                .type(ProviderConfigProperty.LIST_TYPE)
                .options(Arrays.stream(LoginMethod.values())
                        .filter(method -> method != LoginMethod.SKIP)
                        .map(LoginMethod::formValue)
                        .toList())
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
    public ConditionalAuthenticator getSingleton() {
        return RegistrationMethodCondition.SINGLETON;
    }

    @Override
    public void init(Config.Scope config) {}

    @Override
    public void postInit(KeycloakSessionFactory factory) {}

    @Override
    public void close() {}
}
