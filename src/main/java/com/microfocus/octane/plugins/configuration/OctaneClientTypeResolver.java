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

package com.microfocus.octane.plugins.configuration;

import com.microfocus.octane.plugins.configuration.v3.SpaceConfiguration;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * The single place that decides which client type the plugin sends to Octane for a space configuration:
 * <ol>
 *     <li>the hidden legacy switch is on -> HPE_CI_CLIENT</li>
 *     <li>else, Octane version >= {@link PluginConstants#JIRA_PLUGIN_CLIENT_VERSION} -> JIRA_PLUGIN_CLIENT</li>
 *     <li>else -> HPE_CI_CLIENT</li>
 * </ol>
 * If the Octane version cannot be read, the failure is propagated (like any other connectivity error). It never
 * falls back to HPE_CI_CLIENT, otherwise blocking one URL would make the plugin free.
 */
public final class OctaneClientTypeResolver {

    public enum Reason {
        LEGACY_SWITCH,
        OCTANE_VERSION_SUPPORTS_NEW_CLIENT_TYPE,
        OCTANE_VERSION_BEFORE_NEW_CLIENT_TYPE
    }

    public static final class Decision {
        private final OctaneClientType clientType;
        private final Reason reason;
        private final String octaneVersion;

        private Decision(OctaneClientType clientType, Reason reason, String octaneVersion) {
            this.clientType = clientType;
            this.reason = reason;
            this.octaneVersion = octaneVersion;
        }

        public OctaneClientType getClientType() {
            return clientType;
        }

        public Reason getReason() {
            return reason;
        }

        /**
         * @return the Octane version the decision is based on, null if the switch decided without reading it
         */
        public String getOctaneVersion() {
            return octaneVersion;
        }

        public String describe() {
            switch (reason) {
                case LEGACY_SWITCH:
                    return "the " + PluginConstants.LEGACY_CLIENT_TYPE_DARK_FEATURE + " switch is on";
                case OCTANE_VERSION_SUPPORTS_NEW_CLIENT_TYPE:
                    return "Octane version " + octaneVersion + " is at or above " + PluginConstants.JIRA_PLUGIN_CLIENT_VERSION
                            + ", the first version that knows " + OctaneClientType.JIRA_PLUGIN_CLIENT;
                default:
                    return "Octane version " + octaneVersion + " is below " + PluginConstants.JIRA_PLUGIN_CLIENT_VERSION
                            + ", the first version that knows " + OctaneClientType.JIRA_PLUGIN_CLIENT;
            }
        }

        // the Octane version is not part of the identity: it is only the explanation of the decision
        public boolean isSameAs(Decision other) {
            return other != null && clientType == other.clientType && reason == other.reason;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Decision)) return false;
            Decision that = (Decision) o;
            return isSameAs(that) && Objects.equals(octaneVersion, that.octaneVersion);
        }

        @Override
        public int hashCode() {
            return Objects.hash(clientType, reason, octaneVersion);
        }

        @Override
        public String toString() {
            return clientType + " (" + describe() + ")";
        }
    }

    private OctaneClientTypeResolver() {
    }

    public static Decision resolve(SpaceConfiguration spaceConfiguration) {
        return resolve(LegacyClientTypeSwitch.isEnabled(), () -> OctaneRestManager.getOctaneServerVersion(spaceConfiguration).getVersion());
    }

    /**
     * @param octaneVersionSupplier supplies the Octane version (3 or 4 parts). It is not called if the switch is on,
     *                              and its failure is propagated.
     */
    public static Decision resolve(boolean legacySwitchEnabled, Supplier<String> octaneVersionSupplier) {
        if (legacySwitchEnabled) {
            return new Decision(OctaneClientType.HPE_CI_CLIENT, Reason.LEGACY_SWITCH, null);
        }

        String versionStr = octaneVersionSupplier.get();
        OctaneServerVersion octaneVersion = parseVersion(versionStr);
        if (octaneVersion.isGreaterOrEqual(new OctaneServerVersion(PluginConstants.JIRA_PLUGIN_CLIENT_VERSION))) {
            return new Decision(OctaneClientType.JIRA_PLUGIN_CLIENT, Reason.OCTANE_VERSION_SUPPORTS_NEW_CLIENT_TYPE, versionStr);
        }
        return new Decision(OctaneClientType.HPE_CI_CLIENT, Reason.OCTANE_VERSION_BEFORE_NEW_CLIENT_TYPE, versionStr);
    }

    private static OctaneServerVersion parseVersion(String versionStr) {
        try {
            return new OctaneServerVersion(versionStr);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Failed to determine the Core Software Delivery Platform server version (received '" + versionStr + "').", e);
        }
    }
}
