# Keycloak wallet login

Users log in to Keycloak with an EUDI wallet. The wallet presents the German PID and, once it has it,
a login credential that Keycloak issued for this demo. A user without a wallet link proves the account
with a password once. Recovery works with a password or with BundID.

This README explains the configuration: what Keycloak, the extensions and the wallet need for these
flows, and where each setting lives.

| Component | Version |
|---|---|
| [Keycloak](https://www.keycloak.org) | 26.8.2 |
| [keycloak-extension-oid4vp](https://github.com/ba-itsys/keycloak-extension-oid4vp) | 0.18.0 |
| [keycloak-extension-filestore](https://github.com/ba-itsys/keycloak-extension-filestore) | 3.2.1 with a patch, see [Limitations](#filestore) |
| [keycloak-cassandra-extension](https://github.com/ba-itsys/keycloak-cassandra-extension) | 6.2.2 |
| [keycloak-extension-bundid](https://github.com/ba-itsys/keycloak-extension-bundid) | 2.9.2 |
| [bundid-simulator](https://github.com/ba-itsys/bundid-simulator) | 1.1.6 |
| [eudi-dev](https://github.com/eudi-dev/eudi-dev) wallet, registrar and trust lists | 3.11.1 |

## Run it

```sh
docker compose up --build
```

Then open http://localhost:3000. The first start takes a few minutes: it builds the filestore and
waits for Cassandra.

| URL | Service |
|---|---|
| http://localhost:3000 | Demo app |
| http://localhost:8080 | Keycloak. `admin` / `admin` manages the master realm only, see [Limitations](#demo) |
| http://localhost:8085 | eudi-dev web wallet, registrar and trust lists |
| https://localhost:8086 | eudi-dev issuer: the PIDs' status list |
| http://localhost:8090 | BundID simulator |

Keycloak starts without user accounts. The wallet holds two German PIDs: the default one of Erika
Mustermann, born in Berlin, and one of Lena Fischer, born in Hamburg. `docker compose down -v`
deletes the accounts and the master realm.

"Open wallet app" on the login page opens the web wallet. It asks for consent. "Approve" sends the
credentials the wallet picked. "Edit" picks others. The credential offer page opens the web wallet in
a new tab ("Open in localhost:8085"). Approve the offer there, close the tab and click "Continue" on
the offer page.

The app loads keycloak-js from jsdelivr, so the browser needs internet access.

### Walkthrough

1. Click "Register with the wallet", enter a username, an email address and Erika's name, and approve
   the PID presentation. Keycloak creates the account without a password and offers the login
   credential.
2. Log out and click "Log in with the wallet". The wallet presents the PID and the login credential,
   and Keycloak logs Erika in without a password.
3. Click "Set a password" to add a password. Click "Link BundID", then "Continue". In the simulator,
   enter any text as "fachlicher Kontext" and click "Person übernehmen".
4. Delete the login credential in the web wallet ("Delete" on its card), log out and log in with the
   wallet. Keycloak asks for the username and password, links the wallet again and offers a new login
   credential.
5. Delete the login credential again, log out and click "Lost your wallet? Recover with BundID". After
   the BundID login, Keycloak asks for the PID and offers a new login credential.

To register a second account with Lena's PID, click "Edit" in the consent dialog, pick "pid" alone,
select Lena's PID and click "Done". If the wallet presents the login credential of another account during a
registration, Keycloak refuses it (`oid4vpPresentationOtherUser`).

The app shows the ID token claims and the userinfo response after each step.

## Files

| Path | Content |
|---|---|
| `compose.yaml` | All services, Keycloak's server options |
| `keycloak/Dockerfile` | Keycloak with the extensions and the patched filestore |
| `keycloak/patches/` | The filestore patch, see [Limitations](#filestore) |
| `keycloak/realm-config/demo.yaml` | The demo realm: identity providers, mappers, flows, required actions, keys |
| `keycloak/realm-config/demo/` | Its clients, client scopes and roles |
| `keycloak/wallet-ca.pem` | CA of the wallet's TLS certificates, in Keycloak's truststore |
| `keycloak/themes/wallet-demo/` | Login theme: the offer page links to the web wallet. `oid4vc-credential-offer.ftl` is adapted from the offer page of eudi-dev v3.11.1 (Apache-2.0), which is based on Keycloak's `keycloak.v2` template. Compare it with Keycloak's template after an upgrade |
| `wallet-config/` | Wallet: PIDs, relying party registration, catalog entry of the login credential |
| `app/` | Demo app with [keycloak-js](https://www.npmjs.com/package/keycloak-js) |

There is no setup script. Everything is in these files, including keys and certificates as plain
values. The realm files are mounted read-only. After a change, run `docker compose restart keycloak`.

## Keycloak server

The server options are in `compose.yaml`.

| Option | Why |
|---|---|
| `start-dev`, `--cache=local` | One node, no cluster |
| `--features=stateless,oid4vc-vci,oid4vc-vci-preauth-code` | No SQL database, and OID4VCI with the pre-authorized code grant for the login credential |
| `--features-disabled=authorization,admin-fine-grained-authz,organization`, `--spi-connections-jpa--legacy-enabled=false` | Features that need the SQL database, which a stateless Keycloak does not have |
| `--spi-datastore--provider=file`, `--spi-map-storage--file--dir` | The filestore keeps realms, clients, flows and identity providers as YAML |
| `--spi-datastore--cassandra--areas=user,user-session,...` | Users and sessions live in Cassandra (`KC_SPI_CASSANDRA_CONNECTION_*`) |
| `--spi-oid4vp-reference-credential-binding--pid--credential-types`, `--...--claims` | The PID claims the oid4vp extension hashes into `pid_hash` |
| `KC_TRUSTSTORE_PATHS` | Trusts the wallet CA. The wallet's issuer serves the status list of the PIDs over https |
| `KC_SPI_SAML_AUTHENTICATION_PREPROCESSOR_BUNDID_*` | Online service details the BundID extension adds to each SAML request |
| `WALLET_URL` | The web wallet the offer page links to (`theme.properties`) |
| `KC_BOOTSTRAP_ADMIN_*` | The `admin` user of the master realm |
| `KC_HEALTH_ENABLED` | The health endpoint for the compose healthcheck |

Keycloak creates the master realm and the `admin` user in the `filestore` volume on the first start.
The demo realm files are mounted into the same directory.

## Realm configuration

All of this is in `keycloak/realm-config/demo.yaml` unless a file under `demo/` is named.

The realm holds only what the flows use:

| Kind | Content |
|---|---|
| Clients | `demo-app`, `wallet`, and `account` for its roles: the `idp_link` required action links BundID only for a user with `manage-account` or `manage-account-links` of the `account` client. The realm's default role grants `manage-account` |
| Client scopes | `basic` (`sub`, `auth_time`), `profile`, `email`, `web-origins` (CORS for the app), `custom-login` |
| Flows | `browser` with its subflow `forms`, `clients` (client authentication at the token endpoint) and the flows under [Flows](#flows) |
| Required actions | `UPDATE_PASSWORD`, `idp_link`, `verifiable_credential_offer`, `oid4vp-presentation` |

There is no direct grant, password reset, OTP or WebAuthn, and no client registration policy.
The `account` client has no login of its own: there is no account console.

### Trust

Keycloak has no ETSI trust lists, see [Limitations](#keycloak-2682). The oid4vp extension's
`etsi-trust-list` identity providers hold the trust material: a trust list or pinned certificates. They
are hidden on the login page:

| Alias | Trusts | Config |
|---|---|---|
| `pid-trust` | PID issuers | `trustListUrl` of the wallet's PID providers list, the pinned signer in `trustListSigningCertPem`, `servedCredentialTypes: urn:eudi:pid:de:1` |
| `login-credential-trust` | Issuer of the login credential | The demo's credential CA in `trustedCertificates`, `servedCredentialTypes: urn:example:custom_login` |
| `wallet-provider-trust` | Key attestations of wallets | `trustListUrl` of the wallet providers list, the pinned signer |

### Wallet login

The identity provider `wallet` (provider `oid4vp`) is the verifier:

| Config | Value | Effect |
|---|---|---|
| `credentialSets` | `[{"options": [["pid", "custom_login"], ["pid"]]}]` | Asks for the PID and the login credential, or the PID alone |
| `principalAttributes` | `custom_login:idp_link` | The login credential's `idp_link` is the subject of the login, so it finds the linked account |
| `referenceBindingClaim` | `pid_hash` | Keycloak recomputes `pid_hash` from the presented PID and refuses a login credential issued for another PID |
| `allowMissingSubjectCredential` | `true` | A PID alone gets a new random subject `oid4vp-<uuid>` and runs the first broker login flow |
| `trustMaterialIdps` | `pid-trust,login-credential-trust` | The trust lists above |
| `clientIdScheme`, `x509CertificatePem` | `x509_hash`, key and access certificate | The verifier identity. The access certificate comes from the wallet's registrar |
| `verifierInfo` | Registration certificate | Shows the wallet the intended use `wallet-login` and the claims the registrar allowed (`relying-parties/keycloak.yaml`) |
| `responseMode`, `walletScheme` | `direct_post.jwt`, `http://localhost:8085/authorize` | The "Open wallet app" link goes to the web wallet |
| `sameDeviceEnabled`, `crossDeviceEnabled` | `true` | The login page offers the link and the QR code |
| `syncMode` | `IMPORT` | The mappers set their own sync mode, see below |
| `clientId`, `clientSecret` | `not-used` | Placeholders. The oid4vp provider does not use them |
| `firstBrokerLoginFlowId` | Id of the flow `wallet first login` | See [Flows](#flows) |

Its identity provider mappers (`oid4vp-sd-jwt-user-session-attribute-idp-mapper`) copy PID and login
credential claims into user session notes. Their sync mode is `FORCE`, see
[Limitations](#keycloak-2682).

### Login credential

`urn:example:custom_login`, in the SD-JWT VC format, with two claims:

- `idp_link`: the random subject the wallet identity provider links the account to.
- `pid_hash`: an HMAC of `family_name`, `given_name` and `place_of_birth.locality` of the PID, with the
  realm key `fallback-OID4VP-REFERENCE-BINDING`. It is an HMAC, not a plain hash, because anyone
  could find the PID values behind a plain hash by hashing likely values.

It needs:

- `verifiableCredentialsEnabled: true` on the realm.
- The client scope `demo/client-scopes/custom-login.yaml` (protocol `oid4vc`). Its `vc.*` attributes
  set the credential type and format. The credential is signed with ES256 and the key
  `login-credential-signing-key` (`vc.signing_key_id`). It is bound to a wallet key that the wallet
  proves with a JWT, and that key needs a key attestation (`vc.key_attestations_required`). Its mapper `oid4vp-bound-subject-mapper` fills `idp_link` and
  `pid_hash` from what the extension recorded for the user when it linked the wallet.
- The client `demo/clients/wallet.yaml`: the public client the offer is issued to. `oid4vci.enabled`
  and `oid4vci.attester_trust_idps: wallet-provider-trust`, so Keycloak checks the key attestation of
  the proof against the wallet providers list.
- The key component `login-credential-signing-key`: an ES256 key with a certificate of the demo's
  credential CA. The realm's tokens keep their RS256 key.

### Flows

| Flow | Executions | Used for |
|---|---|---|
| `wallet first login` | `idp-username-password-form`, `oid4vp-subject-binding` | A PID without a link: asks for the account's password, links the wallet and offers the login credential (config `wallet-subject-binding`) |
| `wallet registration` | `registration-page-form` with the subflow `wallet registration form` (`registration-user-creation`), `oid4vp-presentation` | The realm's registration flow: an account without a password, then a PID presentation that links it and offers the credential (config `wallet-registration-presentation`) |
| `bundid link only` | `deny-access-authenticator` | First broker login of BundID: BundID logs in linked accounts only, it never creates one |

The browser flow is Keycloak's without the OTP subflow: cookie, `identity-provider-redirector` for
`kc_idp_hint`, then the username and password form. The login page shows the wallet. BundID is hidden
(`hideOnLogin`). The app's "Link BundID" and recovery buttons reach it.

### Required actions

`oid4vp-presentation` (oid4vp extension) asks for a PID presentation, links the wallet to the logged-in
account and offers the login credential. Its configuration is in `requiredActionConfigs`. The app
starts the actions with keycloak-js:

| App button | Request |
|---|---|
| Set a password | `kc_action=UPDATE_PASSWORD` |
| Link BundID | `kc_action=idp_link:bundid` |
| Lost your wallet? Recover with BundID | `kc_idp_hint=bundid` and `kc_action=oid4vp-presentation` |
| Link a new wallet | `kc_action=oid4vp-presentation` |

`verifiable_credential_offer` shows the offer page. This is Keycloak's own required action. Whenever the
oid4vp extension links a wallet, it adds this action to the current login, not to the account. The
authenticators `oid4vp-subject-binding` and `oid4vp-presentation` and the required action
`oid4vp-presentation` all link wallets.

### BundID

The identity provider `bundid` (SAML) points to the simulator, with the bPK2 attribute as principal.
Its mappers (`saml-bundid-session-attribute-idp-mapper`, prefix `bundid_`) keep the bPK2, the name and
the place of birth as session notes.

### Claims in the ID token and userinfo

The client `demo/clients/demo-app.yaml` maps the session notes to claims with
`oidc-usersessionmodel-note-mapper`:

| Claim | Source |
|---|---|
| `login_method` | `wallet` or `bundid`, missing after a password login |
| `given_name_pid`, `family_name_pid`, `birthplace_pid` | PID |
| `idp_link`, `pid_hash` | Login credential |
| `bundid_bpk2`, `given_name_bundid`, `family_name_bundid`, `birthplace_bundid` | BundID |

The claims describe the current login, not the account.

## Wallet configuration

The wallet reads `wallet-config/`:

| File | Content |
|---|---|
| `credentials.yaml`, `templates/german-pid-lena.yaml` | The two PIDs. `EUDI_DEV_PID=false` drops the built-in EUDI PIDs |
| `relying-parties/keycloak.yaml` | Keycloak's registration with the registrar: the intended use `wallet-login` and the claims it may request |
| `catalog.yaml`, `custom-login-ca.pem` | The login credential type and its CA, so the wallet shows it as trusted |

`EUDI_DEV_AUTO_ACCEPT=false` shows the consent dialog. With `EUDI_DEV_SEED`, the wallet derives the same
keys on every start. It issues new certificates each time, but with these keys. The trust list signers, access
and registration certificates pinned in the realm therefore stay valid.

## Values that must match

| Value | Places |
|---|---|
| PID claims of `pid_hash` | `compose.yaml` (binding claims), the mappers of the `wallet` identity provider, `relying-parties/keycloak.yaml`, the registration certificate in `verifierInfo` |
| Claim names `idp_link`, `pid_hash` | `custom-login.yaml` (`visible_claims`, `oid4vp-bound-subject-mapper`), `principalAttributes` and `referenceBindingClaim` of `wallet`, its mappers, `catalog.yaml`, `relying-parties/keycloak.yaml`, the registration certificate |
| Credential type `urn:example:custom_login` | `custom-login.yaml`, `servedCredentialTypes` of `login-credential-trust`, the `wallet` mappers, `catalog.yaml`, `relying-parties/keycloak.yaml` |
| Credential ids `pid`, `custom_login` | `credentialSets`, `principalAttributes`, the mappers' `credential.id` |
| `credentialConfigurationId: custom-login`, `offerClientId: wallet` | `wallet-subject-binding`, `wallet-registration-presentation` and `requiredActionConfigs` must name `vc.credential_configuration_id` of `custom-login.yaml` and the client `wallet` |
| Session note names | The identity provider mappers write them (`pid_*`, `idp_link`, `pid_hash`, `bundid_*`), the `demo-app` mappers read them |
| Signing key | `vc.signing_key_id` of `custom-login.yaml` is the kid of `login-credential-signing-key`, the SHA-256 of its public key |
| Credential CA | `login-credential-trust`, the certificate of `login-credential-signing-key`, `wallet-config/custom-login-ca.pem` |
| Wallet seed | `EUDI_DEV_SEED`, every pinned wallet certificate, `keycloak/wallet-ca.pem` |

## Who presents the PID

The demo assumes that the person who presents the PID is the person who registers the account or
logs in to it with a password or BundID. Keycloak does not compare the PID with the account,
since the accounts hold no verified attributes. The login credential ties the PID to an account from
then on. A service that needs the check compares the PID claims with business attributes of the
account, which is outside this demo.

## Limitations

### Filestore

The demo builds filestore 3.2.1 from its release commit with
[`keycloak/patches/filestore-oid4vc-client-scopes.patch`](keycloak/patches/filestore-oid4vc-client-scopes.patch).
Filestore 3.2.1 compares the protocol of a client scope with the client's protocol, so an OpenID Connect
client loses every OID4VC credential scope, without an error. Keycloak then refuses to issue the login
credential ("No client scopes found"). The patch accepts the protocols Keycloak's
`KeycloakModelUtils.getAcceptedClientScopeProtocols` returns, as Keycloak's JPA store does.

The patch is the change of
[filestore PR #148](https://github.com/ba-itsys/keycloak-extension-filestore/pull/148) and is temporary.
Once a filestore release contains it, switch the Dockerfile to the released jar and delete the patch.

The Cassandra extension 6.2.2 has the same problem for clients stored in Cassandra. Clients live in
the filestore here.

Other gaps of filestore 3.2.1:

- It needs Apache Commons Text, which neither Keycloak nor the filestore jar ships. Without it, every
  start after the first one fails. The Dockerfile adds it.
- The admin API cannot store required action configurations or `verifiableCredentialsEnabled`. The
  demo has them in the realm file.
- A write the admin API refuses can still reach the realm file, for example a refused change of a
  client's protocol.
- Deleting a realm leaves its users in Cassandra, and a new realm with the same name gets them back.

### Keycloak 26.8.2

| Limitation | In the demo | Keycloak main |
|---|---|---|
| The first broker login clears the session notes the identity provider mappers set. When it links an existing account, the mappers run again only with sync mode `FORCE` | The wallet and BundID mappers use `FORCE` | Unchanged |
| A re-authentication with another linked identity provider during a first broker login ends that flow and skips its remaining steps, including the wallet link and the offer | BundID is hidden on the login page and recovers through its own login with `kc_action=oid4vp-presentation` | Unchanged |
| Attestation-based client authentication (ABCA) finds the attester key by `kid` only and ignores `x5c` | No ABCA. Keycloak checks the key attestations of the proofs at issuance instead | Fixed by [#52883](https://github.com/keycloak/keycloak/pull/52883). With `x5c`, the trust lists of the oid4vp extension can serve ABCA |
| The token endpoint does not authenticate the client for the pre-authorized code grant, so a client cannot require ABCA there | No ABCA, see above | Fixed by [#54236](https://github.com/keycloak/keycloak/pull/54236) |
| Keycloak authenticates a public client with the client secret authenticator and ignores the ABCA result, so ABCA needs a confidential client | No ABCA, see above | Unchanged |
| Keycloak adds the ABCA step to the clients flow only for realms it creates with the feature on, not for imported realms | None, the demo uses no ABCA | Unchanged |
| No ETSI trust lists | The oid4vp extension reads them | Unchanged |

### Demo

- The wallet keeps everything in memory. After a wallet restart the login credentials are gone, and
  a wallet login asks for the password as in step 4 of the walkthrough.
- The trust list signers, the access certificate and the registration certificate in
  `keycloak/realm-config/demo.yaml` were issued by the wallet and expire on 2027-11-27. Take new ones
  from the wallet (http://localhost:8085, "Trust & certificates" and "Registrar") and replace them in
  the file.
- The admin console does not show the demo realm. Keycloak gives the master realm's admin access to a
  realm only when it creates the realm, and the demo realm comes from files. Change the files in
  `keycloak/realm-config/` instead.
- A user who registered with the wallet has no password. Without a password or a linked BundID, that
  user cannot log in again after losing the login credential.
- The registration form creates the account before the PID presentation. If the presentation fails
  or is cancelled, the account stays without a password or wallet link, and its username is taken.
- Keycloak logs "No client scopes found for credential configuration 'custom-login'" when the wallet
  redeems the offer's pre-authorized code. It looks for the scope in the session first and then finds
  it in the realm, so the offer works. If the message comes when Keycloak issues the
  credential, the issuance fails, see the filestore problem above.
- The BundID simulator does not sign its SAML responses, so the `bundid` identity provider accepts
  unsigned ones. Anyone who knows the bPK2 of a linked account could log in as that user. A real
  BundID connection checks the signature.

Keycloak's main branch shows the same behaviour for accounts without a password, aborted
registrations and the "No client scopes found" warning.
