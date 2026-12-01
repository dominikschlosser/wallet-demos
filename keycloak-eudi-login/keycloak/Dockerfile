ARG KEYCLOAK_IMAGE=quay.io/keycloak/keycloak:26.8.2
ARG MAVEN_IMAGE=maven:3.9.11-eclipse-temurin-21
ARG MAVEN_REPOSITORY=https://repo1.maven.org/maven2

FROM ${MAVEN_IMAGE} AS registration
ARG MAVEN_REPOSITORY
COPY maven-settings.xml /root/maven-settings.xml
COPY registration /src
WORKDIR /src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -s /root/maven-settings.xml verify

FROM ${MAVEN_IMAGE} AS datastax-timeout
COPY datastax-timeout/application.conf /src/application.conf
WORKDIR /src
RUN jar cf datastax-timeout.jar application.conf

FROM ${KEYCLOAK_IMAGE}

ARG MAVEN_REPOSITORY
ARG MAVEN=${MAVEN_REPOSITORY}/de/arbeitsagentur/opdt
ADD --checksum=sha256:f05e7c8eaa1eae683732611175ec686ca7b2b687932a0111889f0910b0e13ec6 \
    ${MAVEN}/keycloak-extension-oid4vp/0.18.1/keycloak-extension-oid4vp-0.18.1.jar /opt/keycloak/providers/
ADD --checksum=sha256:9f5251aa21545faf835f3d10d285f022a80ac10400d8c4e0ee0a69e7c162832d \
    ${MAVEN}/keycloak-cassandra-extension/6.2.2/keycloak-cassandra-extension-6.2.2.jar /opt/keycloak/providers/
ADD --checksum=sha256:a641b0f3d48f5f3503f106ef5e5d9e3d3781cca0fae9c8be9ad3f63461c2ea13 \
    ${MAVEN}/keycloak-extension-filestore/3.2.2/keycloak-extension-filestore-3.2.2.jar /opt/keycloak/providers/
ADD --checksum=sha256:58d2da30f058512a1e7f914e39241deca4dff5c27a085b4ed2faa9e7208067f6 \
    ${MAVEN_REPOSITORY}/org/apache/commons/commons-text/1.15.0/commons-text-1.15.0.jar /opt/keycloak/providers/
ADD --checksum=sha256:8c58e4e28cd8408c0f6a1e997a8aacb4fc97700e9e0682aa36e25c8f20f0d559 \
    ${MAVEN}/keycloak-extension-bundid/2.9.2/keycloak-extension-bundid-2.9.2.jar /opt/keycloak/providers/

COPY --from=registration /src/target/keycloak-registration-1.0.0.jar /opt/keycloak/providers/

USER root
RUN chown keycloak /opt/keycloak/providers/*.jar \
    && install -d -o keycloak /opt/keycloak/data/filestore
USER keycloak
COPY --chown=keycloak themes/ /opt/keycloak/themes/
COPY --from=datastax-timeout --chown=keycloak /src/datastax-timeout.jar /opt/keycloak/providers/
