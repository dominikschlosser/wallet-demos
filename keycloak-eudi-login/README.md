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

Keycloak starts without accounts. `docker compose down -v` deletes the accounts and the master realm.
The app loads keycloak-js from jsdelivr, so the browser needs internet access.

| Wallet test data | |
|---|---|
| Erika Mustermann, born in Berlin | Default PID |
| Lena Fischer, born in Hamburg | Second PID: "Edit" in the consent dialog, pick "pid" alone, select Lena, "Done" |

## How it works

```mermaid
flowchart TB
  B([Browser]) --> App["Demo app :3000"]
  B -- "Open wallet app" --> W["eudi-dev wallet :8085"]
  App -- "OIDC, kc_action" --> KC["Keycloak :8080"]
  W -- "OID4VP: PID, login credential" --> KC
  W -- "OID4VCI: redeem offer" --> KC
  KC -. "trust lists, PID status list" .-> W
  KC -- SAML --> BID["BundID simulator :8090"]
  KC --> FS[("filestore: realm YAML")]
  KC --> C[("Cassandra: users, sessions")]
```

A wallet login finds the account through the login credential. Without one, the user proves the
account once:

```mermaid
flowchart TD
  P["Wallet presents the PID, and the login credential if it has one"] --> T{"Issuers trusted?"}
  T -- no --> X["Refused"]
  T -- yes --> L{"Login credential?"}
  L -- yes --> H{"pid_hash matches the PID?"}
  H -- no --> X
  H -- yes --> OK["Logged in to the account linked to idp_link"]
  L -- no --> F["wallet first login: username and password"]
  F --> K["Link the wallet, offer a new login credential"]
  K --> OK
```

Registration creates the account without a password and binds it to the PID:

```mermaid
sequenceDiagram
  actor U as User
  participant App
  participant KC as Keycloak
  participant W as Wallet
  U->>App: Register with the wallet
  App->>KC: registration
  U->>KC: username, email, name
  KC->>KC: create the account
  KC->>W: PID request
  W->>KC: PID
  KC->>KC: link the wallet: new idp_link, pid_hash
  KC->>W: credential offer
  W->>KC: pre-authorized code, proof with key attestation
  KC->>W: login credential (idp_link, pid_hash)
  KC->>App: ID token
```

Recovery after a lost wallet goes through BundID, which only logs in accounts that linked it:

```mermaid
sequenceDiagram
  actor U as User
  participant App
  participant KC as Keycloak
  participant BID as BundID
  participant W as New wallet
  U->>App: Lost your wallet? Recover with BundID
  App->>KC: kc_idp_hint=bundid, kc_action=oid4vp-presentation
  KC->>BID: SAML request
  BID->>KC: bPK2
  KC->>KC: account linked to the bPK2, or deny
  KC->>W: PID request
  W->>KC: PID
  KC->>KC: link the new wallet
  KC->>W: offer of a new login credential
  KC->>App: ID token
```

### Walkthrough

| Step | In the app | Result |
|---|---|---|
| 1 | "Register with the wallet", fill in Erika's name, approve the PID | Account without a password, login credential in the wallet |
| 2 | Log out, "Log in with the wallet" | Logged in with PID and login credential |
| 3 | "Set a password", "Link BundID" (in the simulator: any "fachlicher Kontext", "Person übernehmen") | Two recovery methods |
| 4 | Delete the login credential in the web wallet, log in with the wallet | Password prompt, wallet linked again, new login credential |
| 5 | Delete it again, "Lost your wallet? Recover with BundID" | BundID login, PID presentation, new login credential |

In the web wallet, "Approve" sends what the wallet picked and "Edit" picks other credentials. The
offer page opens the wallet in a new tab: approve there, close the tab, click "Continue". A
registration that presents another account's login credential is refused
(`oid4vpPresentationOtherUser`). The app shows the ID token claims and the userinfo response.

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

`urn:example:custom_login`, SD-JWT VC, with two claims:

| Claim | Value |
|---|---|
| `idp_link` | The random subject the `wallet` identity provider links the account to |
| `pid_hash` | HMAC of the PID's `family_name`, `given_name` and `place_of_birth.locality` with the realm key `fallback-OID4VP-REFERENCE-BINDING`. A plain hash could be reversed by hashing likely values |

| Setting | Where | Why |
|---|---|---|
| `verifiableCredentialsEnabled: true` | `demo.yaml` | OID4VCI for the realm |
| Client scope `custom-login`, protocol `oid4vc` | `demo/client-scopes/custom-login.yaml` | The credential configuration |
| `vc.format`, `vc.credential_configuration_id`, type | same | SD-JWT VC of type `urn:example:custom_login` |
| `vc.signing_key_id` | same | ES256 with the key `login-credential-signing-key` |
| `vc.binding_required`, `jwt` proofs, `vc.key_attestations_required` | same | Bound to a wallet key with a key attestation |
| Mapper `oid4vp-bound-subject-mapper` | same | Fills `idp_link` and `pid_hash` from what the extension recorded when it linked the wallet |
| Client `wallet`, `oid4vci.enabled` | `demo/clients/wallet.yaml` | The public client the offer is issued to |
| `oid4vci.attester_trust_idps: wallet-provider-trust` | same | Key attestations are checked against the wallet providers list |
| Key component `login-credential-signing-key` | `demo.yaml` | ES256 key with a certificate of the demo's credential CA. Tokens keep the RS256 key |

### Flows

| Flow | Executions | Used for |
|---|---|---|
| `wallet first login` | `idp-username-password-form`, `oid4vp-subject-binding` | A PID without a link: asks for the account's password, links the wallet and offers the login credential (config `wallet-subject-binding`) |
| `wallet registration` | `registration-page-form` with the subflow `wallet registration form` (`registration-user-creation`), `oid4vp-presentation` | The realm's registration flow: an account without a password, then a PID presentation that links it and offers the credential (config `wallet-registration-presentation`) |
| `bundid link only` | `deny-access-authenticator` | First broker login of BundID: BundID logs in linked accounts only, it never creates one |
| `browser` | `auth-cookie`, `identity-provider-redirector` (`kc_idp_hint`), `forms` with the username and password form | Login page with the wallet. BundID is hidden (`hideOnLogin`), the app reaches it with `kc_idp_hint` and `kc_action` |

### Required actions

The app starts required actions with keycloak-js:

| App button | Request |
|---|---|
| Set a password | `kc_action=UPDATE_PASSWORD` |
| Link BundID | `kc_action=idp_link:bundid` |
| Lost your wallet? Recover with BundID | `kc_idp_hint=bundid` and `kc_action=oid4vp-presentation` |
| Link a new wallet | `kc_action=oid4vp-presentation` |

| Required action | From | Does |
|---|---|---|
| `oid4vp-presentation` | oid4vp extension, config in `requiredActionConfigs` | Asks for a PID, links the wallet to the logged-in account |
| `verifiable_credential_offer` | Keycloak | Shows the offer page. The extension adds it to the current login whenever it links a wallet |
| `UPDATE_PASSWORD`, `idp_link` | Keycloak | Set a password, link BundID |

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

| Limitation | Consequence |
|---|---|
| The wallet keeps everything in memory | After a wallet restart the login credentials are gone and a wallet login asks for the password, as in step 4 |
| The trust list signers, access and registration certificates in `demo.yaml` expire on 2027-11-27 | Take new ones from the wallet ("Trust & certificates", "Registrar") and replace them in the file |
| The admin console does not show the demo realm | Keycloak grants the master realm's admin access only to realms it creates. Change the files in `keycloak/realm-config/` |
| A user who registered with the wallet has no password | Without a password or BundID, losing the login credential locks the user out |
| The registration form creates the account before the PID presentation | A failed or cancelled presentation leaves an account without password or wallet link, and its username is taken |
| "No client scopes found for credential configuration 'custom-login'" at the redemption of the pre-authorized code | Harmless: Keycloak then finds the scope in the realm. At issuance it means the filestore problem above |
| The BundID simulator does not sign its SAML responses | The `bundid` identity provider accepts unsigned ones, so anyone who knows a linked bPK2 can log in. A real BundID connection checks the signature |

Keycloak's main branch shows the same behaviour for accounts without a password, aborted
registrations and the "No client scopes found" warning.
