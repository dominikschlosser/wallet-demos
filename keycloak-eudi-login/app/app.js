import Keycloak from "https://cdn.jsdelivr.net/npm/keycloak-js@26.2.1/lib/keycloak.js";

const keycloak = new Keycloak({ url: "http://localhost:8080", realm: "demo", clientId: "demo-app" });
const redirectUri = window.location.origin + "/";

const actions = {
  "wallet-login": () => keycloak.login({ redirectUri, idpHint: "wallet" }),
  register: async () => {
    sessionStorage.setItem("registering", "true");
    window.location.assign(`${await keycloak.createRegisterUrl({ redirectUri })}&kc_action=UPDATE_PASSWORD`);
  },
  login: () => keycloak.login({ redirectUri }),
  "bundid-recovery": () => keycloak.login({ redirectUri, idpHint: "bundid", action: "oid4vp-presentation" }),
  "add-password": () => keycloak.login({ redirectUri, action: "UPDATE_PASSWORD" }),
  "link-bundid": () => keycloak.login({ redirectUri, action: "idp_link:bundid" }),
  "link-wallet": () => keycloak.login({ redirectUri, action: "oid4vp-presentation" }),
  logout: () => keycloak.logout({ redirectUri }),
};

const callback = new URLSearchParams(window.location.hash.slice(1) || window.location.search);
const registering = sessionStorage.getItem("registering") === "true";
sessionStorage.removeItem("registering");

function actionStatus() {
  const status = callback.get("kc_action_status");
  return status ? `${callback.get("kc_action")}: ${status}` : "";
}

async function show(authenticated) {
  document.getElementById("signed-out").hidden = authenticated;
  document.getElementById("signed-in").hidden = !authenticated;
  if (authenticated) {
    const claims = keycloak.idTokenParsed;
    document.getElementById("username").textContent = claims.preferred_username;
    document.getElementById("login-method").textContent = claims.login_method ? ` with ${claims.login_method}` : "";
    document.getElementById("claims").textContent = JSON.stringify(claims, null, 2);
    try {
      document.getElementById("userinfo").textContent = JSON.stringify(await keycloak.loadUserInfo(), null, 2);
    } catch (error) {
      document.getElementById("userinfo").textContent = `The userinfo request failed: ${error?.message ?? error}`;
    }
  }
}

document.addEventListener("click", (event) => {
  const action = event.target.closest("[data-action]")?.dataset.action;
  if (action) actions[action]();
});

const status = actionStatus();
let authenticated;
try {
  authenticated = await keycloak.init({ onLoad: "check-sso", pkceMethod: "S256", checkLoginIframe: false });
} catch (error) {
  document.getElementById("status").textContent = `Keycloak is not reachable: ${error?.error ?? error}`;
}
if (authenticated && registering && callback.get("kc_action") === "UPDATE_PASSWORD") {
  await keycloak.login({ redirectUri, action: "idp_link:bundid" });
} else if (authenticated !== undefined) {
  await show(authenticated);
  document.getElementById("status").textContent = status;
}
