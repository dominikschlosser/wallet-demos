# Keycloak wallet login

Users log in to Keycloak with an EUDI wallet. The wallet presents the German PID (person
identification data, the ID card in the wallet). After the first login it also presents a login
credential that Keycloak issued for this demo. Users can also register with BundID or with a password
and an authenticator app. A wallet user can add one of them as a backup login at registration, and gets
back in with it after losing the login credential.

This README explains the configuration: what Keycloak, the extensions and the wallet need for these
flows, and where each setting lives.

| Component | Version |
|---|---|
| [Keycloak](https://www.keycloak.org) | 26.8.2 |
| [keycloak-extension-oid4vp](https://github.com/ba-itsys/keycloak-extension-oid4vp) | 0.18.1 |
| [keycloak-extension-filestore](https://github.com/ba-itsys/keycloak-extension-filestore) | 3.2.2 |
| [keycloak-cassandra-extension](https://github.com/ba-itsys/keycloak-cassandra-extension) | 6.2.2 |
| [keycloak-extension-bundid](https://github.com/ba-itsys/keycloak-extension-bundid) | 2.9.2 |
| [bundid-simulator](https://github.com/ba-itsys/bundid-simulator) | 1.1.6 |
| [eudi-dev](https://github.com/eudi-dev/eudi-dev) wallet, registrar and trust lists | 3.11.1 |

## Run it

```sh
docker compose up --build
```

Then open http://localhost:3000. The first start takes a few minutes: it builds the providers in
`keycloak/registration/` with Maven and waits for Cassandra.

| URL | Service |
|---|---|
| http://localhost:3000 | Demo app |
| http://localhost:8080 | Keycloak. `admin` / `admin` manages the master realm only, see [Limitations](#demo) |
| http://localhost:8085 | eudi-dev web wallet, registrar and trust lists |
| https://localhost:8086 | eudi-dev issuer: the PIDs' status list |
| http://localhost:8090 | BundID simulator |

Other image names and a Maven mirror can be set in the environment or in a `.env` file next to
`compose.yaml`:

| Variable | Default |
|---|---|
| `EUDI_DEV_IMAGE` | `ghcr.io/eudi-dev/eudi-dev:v3.11.1` |
| `CASSANDRA_IMAGE` | `cassandra:5.0` |
| `BUNDID_SIMULATOR_IMAGE` | `ghcr.io/ba-itsys/bundid-simulator:v1.1.6` |
| `NGINX_IMAGE` | `nginx:1.29-alpine` |
| `ALPINE_IMAGE` | `alpine:3.22` |
| `KEYCLOAK_IMAGE` | `quay.io/keycloak/keycloak:26.8.2`, the base of the Keycloak build |
| `MAVEN_IMAGE` | `maven:3.9.11-eclipse-temurin-21`, builds `keycloak/registration/` |
| `MAVEN_REPOSITORY` | `https://repo1.maven.org/maven2`, for the extension jars and the Maven build |
| `DEMO_KEYCLOAK_IMAGE` | `keycloak-eudi-login-keycloak`, the name of the built Keycloak image |

The Dockerfile checks the extension jars against their SHA-256, so a mirror must serve the same
files. `docker compose build` then `docker compose push keycloak` pushes the built image to the
registry in `DEMO_KEYCLOAK_IMAGE`. A mirror that needs a login does not work.

Keycloak starts without accounts. `docker compose down -v` deletes the accounts and the master realm.
The app loads keycloak-js from jsdelivr, so the browser needs internet access.

| Wallet test PID | Use |
|---|---|
| Erika Mustermann, born in Berlin | Default PID |
| Lena Fischer, born in Hamburg | A second account: "Edit" in the consent dialog, pick "pid" alone, select Lena, "Done" |

## How it works

The app only starts a login or an account action (a Keycloak required action, `kc_action`). The
user then works on Keycloak's pages, in the wallet and in the BundID simulator. Keycloak keeps the
realm in files, and users and sessions in Cassandra.

```mermaid
flowchart TB
  B([Browser]) --> App["Demo app :3000"]
  App -- "redirect: login or kc_action" --> KC["Keycloak :8080"]
  B -- "login, registration, offer pages" --> KC
  B -- "Open wallet app" --> W["Web wallet :8085"]
  B -- "simulator page" --> BID["BundID simulator :8090"]
  W -- "OID4VP: PID, login credential" --> KC
  W -- "OID4VCI: redeem offer" --> KC
  KC -- SAML --> BID
  KC -. "fetches" .-> TL["eudi-dev trust lists :8085, PID status list :8086"]
  KC --> FS[("filestore: realm YAML")]
  KC --> C[("Cassandra: users, sessions")]
```

The login credential holds two claims. `idp_link` is the account's link to the wallet. `pid_hash` is a
keyed hash of the PID it was issued for, so it only works together with that PID.

### Wallet login

The app has one "Log in" button. Keycloak's login page offers the password, BundID and the wallet, and
links to the registration. The wallet presents the PID, and the login credential if it has one. Without
a login credential, the user proves the account once, either with the account's password and OTP, if
it has one, or with BundID, if the account linked it. Keycloak runs the flows `wallet first login` and
`wallet post login` for this.

```mermaid
flowchart TD
  P["Wallet presents the PID, and the login credential if it has one"] --> T{"Issuers trusted?"}
  T -- no --> X["Refused"]
  T -- yes --> L{"Login credential?"}
  L -- yes --> H{"pid_hash matches the PID?"}
  H -- no --> X
  H -- yes --> OK["Logged in to the account linked to idp_link"]
  L -- no --> F["Asks for username, password and OTP of the existing account, or BundID"]
  F --> K["Links the wallet, replacing an existing link, offers a new login credential"]
  K --> OK
```

### Registration

The registration form asks for the email address only, which is also the username. Keycloak then
creates the account. The step `registration-method` of the flow `wallet registration` asks how the
user logs in:

```mermaid
flowchart TD
  R["Registration form: email"] --> M{"How do you want to log in?"}
  M -- "EUDI Wallet" --> P["PID presentation links the wallet"]
  P --> O["Offer page: login credential"]
  O --> BK{"Add a backup login"}
  BK -- BundID --> L["BundID login, links it"]
  BK -- "Password and authenticator app" --> PT["Set a password, set up the app"]
  BK -- Skip --> OK
  M -- BundID --> L
  M -- "Password and authenticator app" --> PT
  L --> OK["Back to the app, logged in"]
  PT --> OK
```

These steps are one registration flow. Its providers live in `keycloak/registration/`:

| Provider | Kind | Does |
|---|---|---|
| `registration-method` | Authenticator | Shows the method page and sets up the choice for the current login: BundID as the required action `idp_link`, which the user cannot cancel, password and authenticator app as the required actions `UPDATE_PASSWORD` and `CONFIGURE_TOTP`, the wallet with the required action `backup-login-method` |
| `conditional-registration-method` | Condition | True when the user picked the method in its config (`method: wallet`), so the subflow with `oid4vp-presentation` runs |
| `backup-login-method` | Required action | After the offer page, offers BundID, a password with an authenticator app, or "Skip". Its config names the identity provider |

The required actions run in the order of their priorities, so the backup page comes after the offer
page (`verifiable_credential_offer`, 130, then `backup-login-method`, 140). The backup page links
BundID with `kc_action=idp_link:bundid`. Keycloak runs `kc_action` last, after the offer. The user
can cancel the link there. An account that registers with the wallet or BundID has no password until
the user sets one.

A registration that presents another account's login credential is refused
(`oid4vpPresentationOtherUser`).

### Recovery

A user who lost the login credential logs in with the wallet again. The wallet presents the PID alone.
Keycloak asks for the account's username and password, and for its OTP if the account has one. The
same page offers BundID instead. Keycloak then replaces the wallet link with a new random subject and
offers a new login credential.

Keycloak writes the wallet link when the first broker login flow ends. After a password login,
`oid4vp-subject-binding` at the end of `wallet first login` removes the existing link and offers the
credential.

When the user logs in with BundID on the password page, `wallet first login` ends there, and its last
step does not run. For this login, `replace-identity-provider-link` from `keycloak/registration/` runs
at the start of `wallet first login`. It asks Keycloak to remove the existing link when it writes the
new one. `oid4vp-subject-binding` in `wallet post login` then offers the credential.

Every login with the PID alone that proves the account replaces the link, also when the user still
holds the login credential. The old login credential then no longer matches any account.

BundID only logs in accounts that linked it before. Keycloak uses the first broker login flow for an
identity provider login without a linked account. For BundID that flow is `bundid link only`, which
denies access. A BundID login on the password page for a person whose account did not link BundID
shows the password page again with an error.

```mermaid
sequenceDiagram
  actor U as User
  participant KC as Keycloak
  participant W as Wallet
  participant BID as BundID
  U->>KC: Log in, Sign in with EUDI Wallet
  KC->>W: PID request
  W->>KC: PID, no login credential
  KC->>U: password page, also offers BundID
  U->>KC: Sign in with BundID
  KC->>BID: SAML request
  U->>BID: log in
  BID->>KC: bPK2, the pseudonymous person id
  KC->>KC: find the account linked to the bPK2
  KC->>KC: replace the wallet link
  KC->>W: offer of a new login credential
  KC->>U: back to the app, logged in
```

### Who presents the PID

Keycloak does not compare the PID with the account, since the accounts hold no verified attributes.
The demo assumes that the person who presents the PID owns the account. The login credential ties the
PID to the account from then on. A service that needs the check compares the PID claims with
business attributes of the account.

## Try it

| Step | Do | Result |
|---|---|---|
| 1 | "Log in", "Register", enter an email address, pick "EUDI Wallet", approve the PID, approve the offer, "Continue" | Login credential in the wallet, page "Add a backup login" |
| 2 | Pick "BundID", "Continue". In the simulator enter any "fachlicher Kontext", click "Person übernehmen" | BundID linked, logged in |
| 3 | Log out, "Log in", "Sign in with EUDI Wallet" | Logged in with PID and login credential |
| 4 | "Set a password" | Password set |
| 5 | Delete the login credential in the web wallet ("Delete" on its card), log out, "Log in", "Sign in with EUDI Wallet" | Asks for username and password, replaces the wallet link, offers a new login credential |
| 6 | Delete it again, log out, "Log in", "Sign in with EUDI Wallet", then "Sign in with BundID" on the password page | BundID login, replaces the wallet link, offers a new login credential |

- In the web wallet's consent dialog, "Approve" sends what the wallet picked, "Edit" picks other
  credentials.
- The credential offer page opens the wallet in a new tab ("Open in localhost:8085"). Approve there,
  close the tab and click "Continue".
- The app shows the ID token claims and the userinfo response.

## Files

| Path | Content |
|---|---|
| `compose.yaml` | All services, Keycloak's server options |
| `keycloak/Dockerfile` | Keycloak with the extensions and the providers of `keycloak/registration/` |
| `keycloak/maven-settings.xml` | Sends the Maven build to `MAVEN_REPOSITORY` |
| `keycloak/registration/` | Maven module: the registration method page, its condition, the backup login action, with their template and messages, and the step that replaces the wallet link |
| `keycloak/realm-config/demo.yaml` | The demo realm: identity providers, mappers, flows, required actions, keys |
| `keycloak/realm-config/demo/` | Its clients, client scopes and roles |
| `keycloak/wallet-ca.pem` | CA of the wallet's TLS certificates, in Keycloak's truststore |
| `keycloak/themes/wallet-demo/` | Login theme: the offer page links to the web wallet |
| `wallet-config/` | Wallet: PIDs, relying party registration, catalog entry of the login credential |
| `app/` | Demo app with [keycloak-js](https://www.npmjs.com/package/keycloak-js) |

`oid4vc-credential-offer.ftl` is adapted from the offer page of eudi-dev v3.11.1 (Apache-2.0), which
is based on Keycloak's `keycloak.v2` template. Compare it with Keycloak's template after an upgrade.

Everything is in these files. Keys and certificates are in plain text.
The realm files are mounted read-only. After a change to them, run `docker compose restart keycloak`.
After a change under `keycloak/registration/`, run `docker compose up --build`.

## Keycloak server

The server options are in `compose.yaml`.

| Option | Why |
|---|---|
| `start-dev`, `--cache=local` | One node, no cluster |
| `--features=stateless,oid4vc-vci,oid4vc-vci-preauth-code` | No SQL database, and OID4VCI with the pre-authorized code grant for the login credential |
| `--features-disabled=authorization,admin-fine-grained-authz,organization`, `--spi-connections-jpa--legacy-enabled=false` | Features that need the SQL database, which a stateless Keycloak does not have |
| `--spi-datastore--provider=file`, `--spi-map-storage--file--dir` | The filestore keeps realms, clients, flows and identity providers as YAML |
| `--spi-datastore--file--resources-version-seed` | Pins the theme resources tag. Without it the login pages load no CSS, see [Limitations](#filestore) |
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
| Required actions | `UPDATE_PASSWORD`, `CONFIGURE_TOTP`, `idp_link`, `verifiable_credential_offer`, `backup-login-method` |
| Registration form | `registrationEmailAsUsername: true`, and the user profile component `user-profile` with username and email only: the form asks for the email address alone |
| Admin client in master | `masterAdminClient: master-realm`, so the admin of the master realm can manage the demo realm in the admin console. Without it the console lists no realms. See [Demo](#demo) |

There is no direct grant, password reset or WebAuthn, and no client registration policy. OTP is
available only as the authenticator app that comes with a password.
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

### Wallet identity provider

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
| `firstBrokerLoginFlowId`, `postBrokerLoginFlowId` | Ids of the flows `wallet first login` and `wallet post login` | See [Flows](#flows) |

Its identity provider mappers (`oid4vp-sd-jwt-user-session-attribute-idp-mapper`) copy PID and login
credential claims into user session notes. Their sync mode is `FORCE`, see
[Limitations](#keycloak-2682).

### Login credential

`urn:example:custom_login`, SD-JWT VC, with two claims:

| Claim | Value |
|---|---|
| `idp_link` | The random subject the `wallet` identity provider links the account to |
| `pid_hash` | HMAC of the PID's `family_name`, `given_name` and `place_of_birth.locality` with the realm key `fallback-OID4VP-REFERENCE-BINDING`. A plain hash could be reversed by hashing likely values |

| Setting | Where | Why |
|---|---|---|
| `verifiableCredentialsEnabled: true` | `demo.yaml` | OID4VCI for the realm |
| Client scope `custom-login`, protocol `oid4vc` | `demo/client-scopes/custom-login.yaml` | The credential configuration |
| `vc.format`, `vc.credential_configuration_id`, `vc.verifiable_credential_type` | same | SD-JWT VC of type `urn:example:custom_login` |
| `vc.credential_signing_alg`, `vc.signing_key_id` | same | ES256 with the key `login-credential-signing-key` |
| `vc.binding_required`, `jwt` proofs, `vc.key_attestations_required` | same | Bound to a wallet key with a key attestation |
| Mapper `oid4vp-bound-subject-mapper` | same | Fills `idp_link` and `pid_hash` from what the extension recorded when it linked the wallet |
| Client `wallet`, `oid4vci.enabled` | `demo/clients/wallet.yaml` | The public client the offer is issued to |
| `custom-login` as optional client scope | same | Without it Keycloak cannot issue the credential to the client. |
| `oid4vci.attester_trust_idps: wallet-provider-trust` | same | Key attestations are checked against the wallet providers list |
| Key component `login-credential-signing-key` | `demo.yaml` | ES256 key with a certificate of the demo's credential CA. Tokens keep the RS256 key |

### Flows

| Flow | Executions | Used for |
|---|---|---|
| `wallet first login` | `replace-identity-provider-link`, `idp-username-password-form`, the subflow `wallet first login conditional otp`, `oid4vp-subject-binding` | A PID without a link: asks for the account's password and its OTP if it has one, or BundID, links the wallet, replacing an existing link, and offers the login credential (config `wallet-subject-binding`) |
| `wallet post login` | `oid4vp-subject-binding` | Offers the login credential after a BundID login on the password page, where `wallet first login` ends early (config `wallet-post-login-subject-binding`). After a password, `oid4vp-subject-binding` runs in both flows and the user sees one offer |
| `wallet registration` | `registration-page-form` with the subflow `wallet registration form` (`registration-user-creation`), `registration-method` (config `registration-method`), the conditional subflow `wallet registration wallet` | The realm's registration flow, see [Registration](#registration) |
| `wallet registration wallet` | `conditional-registration-method` (config `registration-method-wallet`), `oid4vp-presentation` | Runs for the wallet only: a PID presentation that links the account and offers the credential (config `wallet-registration-presentation`) |
| `bundid link only` | `deny-access-authenticator` | First broker login of BundID: BundID logs in linked accounts only, it never creates one |
| `browser` | `auth-cookie`, `identity-provider-redirector` (`kc_idp_hint`), `forms` with the username and password form and the subflow `browser conditional otp` | Login page with the password, BundID and the wallet |
| `browser conditional otp`, `wallet first login conditional otp` | `conditional-user-configured`, `auth-otp-form` | Asks for the OTP when the account has one |

Two authenticators link wallets and add the offer: `oid4vp-subject-binding`, which runs in both broker
login flows, and `oid4vp-presentation`. Their configs name the credential and the client of the offer, see
[Values that must match](#values-that-must-match).

### Required actions

The app starts logins and required actions with keycloak-js:

| App button | Request |
|---|---|
| Log in | The login page, no parameters |
| Set a password | `kc_action=UPDATE_PASSWORD` |
| Link BundID | `kc_action=idp_link:bundid` |

| Required action | From | Does |
|---|---|---|
| `verifiable_credential_offer` | Keycloak | Shows the offer page. The extension adds it to the current login, not to the account, whenever it links a wallet |
| `UPDATE_PASSWORD`, `CONFIGURE_TOTP`, `idp_link` | Keycloak | Set a password, set up the authenticator app, link BundID |
| `backup-login-method` | `keycloak/registration/`, config in `requiredActionConfigs` | The backup page after the wallet registration |

### BundID

The identity provider `bundid` (SAML) points to the simulator, with the bPK2 attribute as principal.
Its mappers (`saml-bundid-session-attribute-idp-mapper`, prefix `bundid_`) keep the bPK2, the name and
the place of birth as session notes.

### Claims in the ID token and userinfo

The client `demo/clients/demo-app.yaml` maps the session notes to claims with
`oidc-usersessionmodel-note-mapper`. The identity providers `wallet` and `bundid` set the note
`login_method` with `hardcoded-user-session-attribute-idp-mapper`. When a user registers or
recovers an account with the wallet, the note is `wallet`. The `bundid` mapper also runs when a user links
BundID: at registration, as backup login or with "Link BundID". After such a link the note is
`bundid`, whatever the user logged in with.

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

`EUDI_DEV_AUTO_ACCEPT=false` shows the consent dialog. The wallet issues new certificates on each
start, but `EUDI_DEV_SEED` keeps the keys the same, so the certificates pinned in the realm still
verify.

## Values that must match

| Value | Places |
|---|---|
| PID claims of `pid_hash` | `compose.yaml` (binding claims), the mappers of the `wallet` identity provider, `relying-parties/keycloak.yaml`, the registration certificate in `verifierInfo` |
| Claim names `idp_link`, `pid_hash` | `custom-login.yaml` (`visible_claims`, `oid4vp-bound-subject-mapper`), `principalAttributes` and `referenceBindingClaim` of `wallet`, its mappers, `catalog.yaml`, `relying-parties/keycloak.yaml`, the registration certificate |
| Credential type `urn:example:custom_login` | `custom-login.yaml`, `servedCredentialTypes` of `login-credential-trust`, the `wallet` mappers, `catalog.yaml`, `relying-parties/keycloak.yaml` |
| Credential ids `pid`, `custom_login` | `credentialSets`, `principalAttributes`, the mappers' `credential.id` |
| `credentialConfigurationId: custom-login`, `offerClientId: wallet` | `wallet-subject-binding`, `wallet-post-login-subject-binding` and `wallet-registration-presentation` must name `vc.credential_configuration_id` of `custom-login.yaml` and the client `wallet` |
| BundID alias `bundid` | `identityProvider` in the config `registration-method` and in `requiredActionConfigs` of `backup-login-method`, `kc_action=idp_link:bundid` in `app/app.js` |
| Session note names | The identity provider mappers write them (`pid_*`, `idp_link`, `pid_hash`, `bundid_*`, `login_method`), the `demo-app` mappers read them |
| Signing key | `vc.signing_key_id` of `custom-login.yaml` is the kid of `login-credential-signing-key`, the SHA-256 of its public key |
| Credential CA | `login-credential-trust`, the certificate of `login-credential-signing-key`, `wallet-config/custom-login-ca.pem` |
| Wallet seed | `EUDI_DEV_SEED`, every pinned wallet certificate, `keycloak/wallet-ca.pem` |

## Limitations

### Filestore

Gaps of filestore 3.2.2:

- It needs Apache Commons Text, which neither Keycloak nor the filestore jar ships. Without it, every
  start after the first one fails. The Dockerfile adds it.
- The admin API cannot store required action configurations or `verifiableCredentialsEnabled`. The
  demo has them in the realm file.
- A write the admin API refuses can still reach the realm file, for example a refused change of a
  client's protocol.
- Without a database and without `--spi-datastore--file--resources-version-seed`, it sets no theme
  resources tag. Keycloak then puts its version (`26.8.2`) into the resource URLs, which its
  `/resources` endpoint rejects with 404, so the login pages show no styles.
- Deleting a realm leaves its users in Cassandra, and a new realm with the same name gets them back.

### Cassandra extension 6.2.2

Adding a link to an identity provider the user is already linked to overwrites the link but keeps the
old lookup, so the old subject still finds the user. The demo removes the link first
(`replace-identity-provider-link`, `oid4vp-subject-binding`), which removes the old lookup too.

### Keycloak 26.8.2

| Limitation | In the demo | Keycloak main |
|---|---|---|
| The first broker login clears the session notes the identity provider mappers set. When it links an existing account, the mappers run again only with sync mode `FORCE` | The wallet and BundID mappers use `FORCE` | Unchanged |
| A login with another linked identity provider during a first broker login ends that flow and skips its remaining steps | `replace-identity-provider-link` runs before the password page, `oid4vp-subject-binding` in `wallet post login` offers the credential | Unchanged |
| Attestation-based client authentication (ABCA) finds the attester key by `kid` only and ignores `x5c` | No ABCA. Keycloak checks the key attestations of the proofs at issuance instead | Fixed by [#52883](https://github.com/keycloak/keycloak/pull/52883). With `x5c`, the trust lists of the oid4vp extension can serve ABCA |
| The token endpoint does not authenticate the client for the pre-authorized code grant, so a client cannot require ABCA there | No ABCA, see above | Fixed by [#54236](https://github.com/keycloak/keycloak/pull/54236) |
| Keycloak authenticates a public client with the client secret authenticator and ignores the ABCA result, so ABCA needs a confidential client | No ABCA, see above | Unchanged |
| Keycloak adds the ABCA step to the clients flow only for realms it creates with the feature on, not for imported realms | None, the demo uses no ABCA | Unchanged |
| No ETSI trust lists | The oid4vp extension reads them | Unchanged |

### Demo

| Limitation | Consequence |
|---|---|
| The wallet keeps everything in memory | After a wallet restart the login credentials are gone and a wallet login asks for the password, as in step 5 |
| The trust list signers, access and registration certificates in `demo.yaml` expire on 2027-11-27 | Take new ones from the wallet ("Trust & certificates", "Registrar") and replace them in the file |
| The demo realm uses the master realm's own admin client `master-realm` | Deleting the demo realm deletes `master-realm` with it, and the admin console of the master realm stops working |
| A wallet user who skips the backup login has only the login credential | Losing the login credential locks the user out. While logged in, the user can still set a password or link BundID |
| The registration form creates the account before the login method is set up | A cancelled PID presentation or a failed BundID login leaves an account without a way to log in, and its email address is taken. Picking a BundID person that is already linked to another account fails the same way |
| "No client scopes found for credential configuration 'custom-login'" at the redemption of the pre-authorized code | Harmless: Keycloak then finds the scope in the realm. Keycloak main logs it too |
| The BundID simulator does not sign its SAML responses | The `bundid` identity provider accepts unsigned ones, so anyone who knows a linked bPK2 can log in. A real BundID connection checks the signature |
