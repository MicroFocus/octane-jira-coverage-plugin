/*******************************************************************************
 * Copyright 2017-2026 Open Text.
 *
 * The only warranties for products and services of Open Text and
 * its affiliates and licensors (“Open Text”) are as may be set forth
 * in the express warranty statements accompanying such products and services.
 * Nothing herein should be construed as constituting an additional warranty.
 * Open Text shall not be liable for technical or editorial errors or
 * omissions contained herein. The information contained herein is subject
 * to change without notice.
 *
 * Except as specifically indicated otherwise, this document contains
 * confidential information and a valid license is required for possession,
 * use or copying. If this work is provided to the U.S. Government,
 * consistent with FAR 12.211 and 12.212, Commercial Computer Software,
 * Computer Software Documentation, and Technical Data for Commercial Items are
 * licensed to the U.S. Government under vendor's standard commercial license.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *   http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/

package com.microfocus.octane.plugins.configuration.v3;


import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.microfocus.octane.plugins.configuration.LocationParts;
import com.microfocus.octane.plugins.configuration.OctaneClientType;
import com.microfocus.octane.plugins.configuration.OctaneClientTypeResolver;
import com.microfocus.octane.plugins.configuration.OctaneRestManager;
import com.microfocus.octane.plugins.rest.RestConnector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

@JsonIgnoreProperties(ignoreUnknown = true)
public class SpaceConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SpaceConfiguration.class);

    private String name;
    private String location;
    private LocationParts locationParts;
    private String clientId;
    private String clientSecret;
    private String id;
    private Boolean oidcEnabled;
    private String discoveryUrl;
    private String oidcClientId;
    private String oidcClientSecret;

    @JsonIgnore
    private volatile RestConnector restConnector;

    // the last logged client type decision of this space, so that a decision is logged only when it changes
    @JsonIgnore
    private volatile OctaneClientTypeResolver.Decision loggedClientTypeDecision;

    public SpaceConfiguration() {
    }

    public SpaceConfiguration(String name, String location, LocationParts locationParts, String clientId, String clientSecret, String id) {
        this.name = name;
        this.location = location;
        this.locationParts = locationParts;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.id = id;
    }

    public SpaceConfiguration(String name, String location, LocationParts locationParts, String clientId, String clientSecret, String id, Boolean oidcEnabled, String discoveryUrl, String oidcClientId, String oidcClientSecret) {
        this.name = name;
        this.location = location;
        this.locationParts = locationParts;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.id = id;
        this.oidcEnabled = oidcEnabled;
        this.discoveryUrl = discoveryUrl;
        this.oidcClientId = oidcClientId;
        this.oidcClientSecret = oidcClientSecret;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocationParts getLocationParts() {
        return locationParts;
    }

    public void setLocationParts(LocationParts locationParts) {
        this.locationParts = locationParts;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Boolean getOidcEnabled() {
        return oidcEnabled;
    }

    public void setOidcEnabled(Boolean oidcEnabled) {
        this.oidcEnabled = oidcEnabled;
    }

    public String getDiscoveryUrl() {
        return discoveryUrl;
    }

    public void setDiscoveryUrl(String discoveryUrl) {
        this.discoveryUrl = discoveryUrl;
    }

    public String getOidcClientId() {
        return oidcClientId;
    }

    public void setOidcClientId(String oidcClientId) {
        this.oidcClientId = oidcClientId;
    }

    public String getOidcClientSecret() {
        return oidcClientSecret;
    }

    public void setOidcClientSecret(String oidcClientSecret) {
        this.oidcClientSecret = oidcClientSecret;
    }

    /**
     * Returns the connector of this space, creating (and authenticating) it only once per client type.
     * The connector keeps the Octane session cookie / OIDC access token, so it must be reused:
     * a new connector per call means a new sign-in (or, with OIDC, an unauthenticated request
     * rejected with 401 + a token exchange + the retried request) for every single Octane call.
     * It is dropped by clearRestConnector() when the configuration (e.g. proxy) changes, and the
     * whole SpaceConfiguration is replaced when the space itself is edited.
     * <p>
     * The client type (see OctaneClientTypeResolver) is resolved here, on every call, before anything is sent
     * to Octane with this space's credentials: Octane checks it only when its license session is created, so a
     * connector (= session) is bound to the client type it was created with. If the resolved client type changes
     * (the legacy switch was toggled, Octane was upgraded past the cutoff and the cached version was refreshed),
     * the connector is dropped and a new one, with a new session, is created.
     * If the client type cannot be resolved (the Octane version cannot be read), the failure is propagated.
     */
    @JsonIgnore
    public RestConnector getRestConnector() {
        OctaneClientTypeResolver.Decision decision = OctaneClientTypeResolver.resolve(this);
        logClientTypeDecisionIfChanged(decision);

        RestConnector rc = restConnector;
        if (rc == null || rc.getClientType() != decision.getClientType()) {
            synchronized (this) {
                rc = restConnector;
                if (rc != null && rc.getClientType() != decision.getClientType()) {
                    clearRestConnector();
                    rc = null;
                }
                if (rc == null) {
                    rc = createRestConnector(decision.getClientType());
                    restConnector = rc;
                }
            }
        }
        return rc;
    }

    private void logClientTypeDecisionIfChanged(OctaneClientTypeResolver.Decision decision) {
        if (!decision.isSameAs(loggedClientTypeDecision)) {
            loggedClientTypeDecision = decision;
            log.info("Octane client type for space '{}' ({}): {}, because {}", name, getLocationParts().getBaseUrl(), decision.getClientType(), decision.describe());
        }
    }

    private RestConnector createRestConnector(OctaneClientType clientType) {
        if (Boolean.TRUE.equals(getOidcEnabled())) {
            // the access token is obtained lazily, on the first 401 (see RestConnector)
            RestConnector rc = new RestConnector();
            rc.setBaseUrl(getLocationParts().getBaseUrl());
            rc.setCredentials(getClientId(), getClientSecret());
            rc.setClientType(clientType);
            rc.setOidcConfiguration(getDiscoveryUrl(), getOidcClientId(), getOidcClientSecret(), getOidcEnabled());
            return rc;
        }
        // signs in immediately; throws (and nothing is cached) if the sign-in fails
        return OctaneRestManager.getRestConnector(getLocationParts().getBaseUrl(), getClientId(), getClientSecret(), clientType);
    }

    public void clearRestConnector() {
        restConnector = null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SpaceConfiguration that = (SpaceConfiguration) o;
        return location.equals(that.location) && locationParts.equals(that.locationParts) && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(location, locationParts, id);
    }
}
