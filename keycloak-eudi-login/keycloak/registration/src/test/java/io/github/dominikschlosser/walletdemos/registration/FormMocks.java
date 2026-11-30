package io.github.dominikschlosser.walletdemos.registration;

import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.Response;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.http.HttpRequest;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderStorageProvider;
import org.keycloak.models.KeycloakSession;

final class FormMocks {

    final KeycloakSession session = mock(KeycloakSession.class);

    final LoginFormsProvider form = mock(LoginFormsProvider.class, RETURNS_SELF);

    final Response page = mock(Response.class);

    final HttpRequest request = mock(HttpRequest.class);

    FormMocks() {
        IdentityProviderStorageProvider identityProviders = mock(IdentityProviderStorageProvider.class);
        IdentityProviderModel bundid = new IdentityProviderModel();
        bundid.setAlias("bundid");
        bundid.setDisplayName("BundID");
        bundid.setEnabled(true);
        when(session.identityProviders()).thenReturn(identityProviders);
        when(identityProviders.getByAlias("bundid")).thenReturn(bundid);
        when(form.createForm(LoginMethodForm.TEMPLATE)).thenReturn(page);
    }

    void submit(String method) {
        MultivaluedHashMap<String, String> parameters = new MultivaluedHashMap<>();
        if (method != null) {
            parameters.putSingle(LoginMethodForm.METHOD_PARAMETER, method);
        }
        when(request.getDecodedFormParameters()).thenReturn(parameters);
    }
}
