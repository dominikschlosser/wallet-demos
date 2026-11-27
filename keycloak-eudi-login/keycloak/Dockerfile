# Keycloak 26.8.2 with the ba-itsys extensions. The released jars come from Maven Central and are checked
# against pinned sha256 sums; the filestore is built from source.

# Filestore 3.2.1, built from its release commit with patches/filestore-oid4vc-client-scopes.patch:
# the released jar drops OID4VC credential scopes from OpenID Connect clients, so Keycloak cannot
# issue the login credential. The patch accepts them as the JPA store does. Filestore main has the
# same problem.
FROM maven:3.9.11-eclipse-temurin-21 AS filestore
ADD https://github.com/ba-itsys/keycloak-extension-filestore.git#6809c65d43504ca7832236844e1b31bcd926e52e /src
COPY patches/filestore-oid4vc-client-scopes.patch /src/
WORKDIR /src
RUN --mount=type=cache,target=/root/.m2 \
    git apply filestore-oid4vc-client-scopes.patch \
    && mvn -B -q package -DskipTests -Dspotless.check.skip=true -Djacoco.skip=true -Dgpg.skip=true \
    && cp target/keycloak-extension-filestore-3.2.1.jar /keycloak-extension-filestore-3.2.1.jar

FROM quay.io/keycloak/keycloak:26.8.2

ARG MAVEN=https://repo1.maven.org/maven2/de/arbeitsagentur/opdt
ADD --checksum=sha256:41d098271a6f5f098ac1686ded35769a06334fe82ae52628c67d640dc8df0431 \
    ${MAVEN}/keycloak-extension-oid4vp/0.18.0/keycloak-extension-oid4vp-0.18.0.jar /opt/keycloak/providers/
ADD --checksum=sha256:9f5251aa21545faf835f3d10d285f022a80ac10400d8c4e0ee0a69e7c162832d \
    ${MAVEN}/keycloak-cassandra-extension/6.2.2/keycloak-cassandra-extension-6.2.2.jar /opt/keycloak/providers/
COPY --from=filestore /keycloak-extension-filestore-3.2.1.jar /opt/keycloak/providers/
# The filestore extension reads its files with commons-text, which Keycloak 26.8.2 does not ship
# and the extension jar does not bundle. Without it, every start after the first one fails.
ADD --checksum=sha256:58d2da30f058512a1e7f914e39241deca4dff5c27a085b4ed2faa9e7208067f6 \
    https://repo1.maven.org/maven2/org/apache/commons/commons-text/1.15.0/commons-text-1.15.0.jar /opt/keycloak/providers/
ADD --checksum=sha256:8c58e4e28cd8408c0f6a1e997a8aacb4fc97700e9e0682aa36e25c8f20f0d559 \
    ${MAVEN}/keycloak-extension-bundid/2.9.2/keycloak-extension-bundid-2.9.2.jar /opt/keycloak/providers/

USER root
RUN chown keycloak /opt/keycloak/providers/*.jar \
    && install -d -o keycloak /opt/keycloak/data/filestore
USER keycloak
COPY --chown=keycloak themes/ /opt/keycloak/themes/
