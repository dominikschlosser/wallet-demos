# Keycloak wallet login

Users log in to Keycloak with an EUDI wallet. The wallet presents the German PID and, once it has it,
a login credential that Keycloak issued for this demo. A user without a wallet link proves the account
with a password once. Recovery works with a password or with BundID.

| Component | Version |
|---|---|
| [Keycloak](https://www.keycloak.org) | 26.8.2 |
| [keycloak-extension-oid4vp](https://github.com/ba-itsys/keycloak-extension-oid4vp) | 0.18.0 |
| [keycloak-extension-filestore](https://github.com/ba-itsys/keycloak-extension-filestore) | 3.2.1 with a patch, see [Limitations](#filestore) |
| [keycloak-cassandra-extension](https://github.com/ba-itsys/keycloak-cassandra-extension) | 6.2.2 |
| [keycloak-extension-bundid](https://github.com/ba-itsys/keycloak-extension-bundid) | 2.9.2 |
| [bundid-simulator](https://github.com/ba-itsys/bundid-simulator) | 1.1.6 |
| [eudi-dev](https://github.com/eudi-dev/eudi-dev) wallet, registrar and trust lists | 3.11.1 |

## Start

```sh
docker compose up --build
```

Then open http://localhost:3000. The first start takes a few minutes: it builds the filestore and
waits for Cassandra. The realm is the files in `keycloak/realm-config/`.

| URL | Service |
|---|---|
| http://localhost:3000 | Demo app |
| http://localhost:8080 | Keycloak. `admin` / `admin` manages the master realm only, see [Limitations](#demo) |
| http://localhost:8085 | eudi-dev web wallet, registrar and trust lists |
| http://localhost:8090 | BundID simulator |

The wallet starts with two German PIDs:

- **Erika Mustermann**, born in Berlin. The wallet presents her PID by default.
- **Lena Fischer**, born in Hamburg.

Keycloak starts without user accounts.

The login page links to the web wallet ("Open wallet app"), which asks for consent: "Approve" sends
the credentials it picked. "Edit" picks others: the PID alone or with the login credential, and which
PID. The credential offer page opens the web wallet in a new tab ("Open in localhost:8085"): "Approve"
there, close the tab and "Continue" on the offer page.

The app loads keycloak-js from jsdelivr, so the browser needs internet access.

`docker compose down -v` deletes the accounts and the master realm.

## Walkthrough

1. **Registration.** "Register with the wallet", enter a username, an email address and Erika's name,
   approve the PID presentation in the wallet. Keycloak creates the account without a password and
   offers the login credential. Accept it in the wallet and continue.
2. **Returning login.** Log out and log in with the wallet again. The wallet presents the PID and the
   login credential, and Keycloak logs Erika in without a password.
3. **Recovery methods.** Logged in, "Set a password" adds a password. "Link BundID" links a BundID
   account: "Continue", pick any person in the simulator, enter any text as "fachlicher Kontext" and
   "Person übernehmen".
4. **PID-only login.** Delete the login credential in the web wallet ("Delete" on its card), log out and
   log in with the wallet. Keycloak gets the PID alone, asks for the username and password of the
   account, links the wallet anew and offers a new login credential.
5. **Recovery with BundID.** Delete the login credential again, log out, "Lost your wallet? Recover with
   BundID". After the BundID login, Keycloak asks for the PID, links the wallet anew and offers a new
   login credential.

A second account can use Lena's PID: in the consent dialog, "Edit", pick "pid" alone and Lena's PID,
"Done", "Approve".

The app shows the ID token claims and the userinfo response after each step. Both carry the claims
of the login:

| Claim | Source |
|---|---|
| `login_method` | `wallet` or `bundid`, missing after a password login |
| `given_name_pid`, `family_name_pid`, `birthplace_pid` | PID |
| `idp_link`, `pid_hash` | Login credential |
| `bundid_bpk2`, `given_name_bundid`, `family_name_bundid`, `birthplace_bundid` | BundID |

Keycloak keeps them as session notes, so they describe this login, not the account.

## How it works

### Login

The wallet identity provider of the oid4vp extension asks for the German PID and, optionally, the
login credential:

- **PID and login credential.** The account is the one whose wallet link equals `idp_link`. Keycloak
  recomputes `pid_hash` from the presented PID and refuses a login credential issued for another PID
  as the subject of the login.
- **PID alone.** The presentation gets a new random subject, so Keycloak runs the first broker login
  flow `wallet first login`. It asks for the username and password of the account, links the account to
  that subject, and offers the login credential with `verifiable_credential_offer`.

### Login credential

`urn:example:custom_login`, in the SD-JWT VC format. Keycloak issues it with OID4VCI and a
pre-authorized code to the client `wallet`. Both claims are always disclosed:

- `idp_link`: the random subject `oid4vp-<uuid>` the oid4vp extension links the account to.
- `pid_hash`: an HMAC of `family_name`, `given_name` and `place_of_birth.locality` of the PID, with a realm
  key of the oid4vp extension. A plain hash of names could be reversed from a list of candidates.

The credential has its own ES256 key, with a certificate from the demo's credential CA. The realm's
tokens keep their RS256 key. The wallet identity provider trusts that CA for this credential type, so
Keycloak checks the credentials it issued against it. The keys are fixed values in the realm file;
`wallet-config/custom-login-ca.pem` is the same CA for the wallet's catalog.

The credential configuration requires a key attestation in the proof (`key_attestations_required`).
Keycloak checks the attestation against the wallet providers list.

### Trust

Keycloak has no ETSI trust lists. The `etsi-trust-list` provider of the oid4vp extension reads them:

| Trust | Source | Used for |
|---|---|---|
| `pid-trust` | PID providers list of the wallet | PID issuers |
| `login-credential-trust` | The demo's credential CA | Login credential |
| `wallet-provider-trust` | Wallet providers list of the wallet | Key attestations at issuance |

The realm file pins the signer certificate of each list. Keycloak's verifier key has an access
certificate and a registration certificate from the registrar of the wallet. The wallet derives its
keys from a fixed seed (`EUDI_DEV_SEED` in `compose.yaml`), so these values stay valid when it
restarts and issues new certificates.
Keycloak trusts the wallet CA (`keycloak/wallet-ca.pem`) for the https status list of the PIDs.

### Registration

The registration flow `wallet registration` asks for username, email and name, without a password,
then for a PID presentation with `oid4vp-presentation`. That links the new account to a random subject
and offers the login credential.

### Recovery

| Recovery | How the app starts it |
|---|---|
| Set a password | `kc_action=UPDATE_PASSWORD` |
| Link BundID | `kc_action=idp_link:bundid` |
| Recover with BundID | `kc_idp_hint=bundid` and `kc_action=oid4vp-presentation` |
| Link a new wallet | `kc_action=oid4vp-presentation` |

BundID never creates an account: its first broker login flow `bundid link only` denies the login. The
BundID extension adds the online service details to the SAML request. Its mappers request the bPK2,
which identifies the BundID account, and the name and place of birth, and keep them as session notes.

### Who presents the PID

The demo assumes that the person who logs in to the account, with a password or BundID, or who
registers it, is the person who presents the PID. Keycloak does not compare the PID with the account,
since the accounts hold no verified attributes. The login credential ties the PID to an account from
then on. A service that needs the check compares the PID claims with business attributes of the
account, which is outside this demo.

### Storage

The filestore keeps a realm as YAML files. The demo realm is `keycloak/realm-config/`, mounted
read-only. Keycloak creates the master realm and the admin user in the volume `filestore` on the first
start. Users and sessions live in Cassandra. There is no SQL database.

### Files

| Path | Content |
|---|---|
| `compose.yaml` | Services. All share the network of `net`, so `localhost` is the same for the browser and every container |
| `keycloak/Dockerfile` | Keycloak with the extensions and the patched filestore |
| `keycloak/realm-config/` | The demo realm in the filestore format: flows, identity providers, keys, certificates, clients |
| `keycloak/wallet-ca.pem` | CA of the wallet's TLS certificates |
| `keycloak/patches/` | The filestore patch, see [Limitations](#filestore) |
| `keycloak/themes/wallet-demo/` | Login theme with a link to the web wallet on the credential offer page |
| `wallet-config/` | Wallet: PIDs, PID template, relying party, catalog entry of the login credential and its CA (`custom-login-ca.pem`) |
| `app/` | Demo app with [keycloak-js](https://www.npmjs.com/package/keycloak-js) |

## Limitations

### Filestore

The demo builds filestore 3.2.1 from its release commit with
[`keycloak/patches/filestore-oid4vc-client-scopes.patch`](keycloak/patches/filestore-oid4vc-client-scopes.patch).
Filestore 3.2.1 compares the protocol of a client scope with the client's protocol, so an OpenID Connect
client loses every OID4VC credential scope, without an error. Keycloak then refuses to issue the login
credential ("No client scopes found"). The patch accepts the protocols Keycloak's
`KeycloakModelUtils.getAcceptedClientScopeProtocols` returns, as Keycloak's JPA store does. Filestore
main has the same problem, and so does the Cassandra extension 6.2.2 for clients stored in Cassandra.
Clients live in the filestore here.

More gaps of filestore 3.2.1. These are gaps of the extension, not of Keycloak:

- **commons-text.** The filestore needs Apache Commons Text, which neither Keycloak nor the filestore jar
  ships. The Dockerfile adds it.
- **Required action configurations and `verifiableCredentialsEnabled`.** The admin API cannot store them
  in the filestore. The demo has them in the realm file.
- **No rollback.** A write the admin API refuses can still reach the realm file, for example a refused
  change of a client's protocol.
- **Realm deletion.** Deleting a realm leaves its users in Cassandra, and a new realm with the same name
  gets them back.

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

- **The wallet keeps everything in memory.** A wallet restart drops the login credentials. A PID-only
  login then asks for the password, see step 4 of the walkthrough.
- **Pinned certificates expire on 2027-11-27.** The trust list signers, the access certificate and the
  registration certificate in `keycloak/realm-config/demo.yaml` are certificates the wallet issued. When they
  expire, take new ones from the wallet (http://localhost:8085, "Trust & certificates" and
  "Registrar") and replace them in the file.
- **The admin console shows no demo realm.** Keycloak links a realm to the master realm's admin only
  when it creates the realm. The demo realm comes from files, so `admin` / `admin` gets an error for
  it. Its configuration is the files in `keycloak/realm-config/`, read-only.
- **Accounts without a password.** A user who registered with the wallet has no password. A PID-only
  login asks for one. Without a password or a linked BundID, that user cannot log in again after
  losing the login credential. Unchanged on Keycloak main.
- **Aborted registration.** The registration form creates the account before the PID presentation.
  If the presentation fails or is cancelled, the account stays, without a password or wallet link, and
  its username is taken. Unchanged on Keycloak main: the registration form creates the user when it
  succeeds.
- **"No client scopes found" warning.** Keycloak logs the warning "No client scopes found for credential configuration 'custom-login'" for
  each offer. It looks in the session's scopes first and then finds the scope in the realm. The
  warning matters only when the wallet cannot get the credential, see the filestore problem above.
  Unchanged on Keycloak main.
- **BundID assertions are not signed.** The simulator does not sign its SAML responses, so the BundID
  identity provider accepts unsigned ones. Anyone who knows the bPK2 of a linked account could log in
  as that user. A real BundID connection checks the signature. Not a Keycloak limitation.
- **The PID is not compared with the account.** See [Who presents the PID](#who-presents-the-pid).
  This is outside the demo, not a gap of Keycloak.
