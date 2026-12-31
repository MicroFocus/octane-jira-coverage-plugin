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

import com.microfocus.octane.plugins.rest.RestStatusException;

import java.util.Optional;

/**
 * Recognizes the Octane errors that come from the licensed (JIRA_PLUGIN_CLIENT) integration and turns them into
 * messages for the admin / user. The plugin never reacts to these errors by switching to another client type.
 */
public final class OctaneAccessErrors {

    public enum Kind {
        /**
         * 403 business_error.basic_integration_request_not_allowed: a Basic Integration API key is used with JIRA_PLUGIN_CLIENT.
         */
        BASIC_INTEGRATION_KEY_NOT_ALLOWED,
        /**
         * The 3rd-party Integration API key has no license type ("No license type is assigned to the 3rd party API key ...").
         */
        NO_LICENSE_TYPE
    }

    static final String BASIC_INTEGRATION_KEY_ERROR_CODE = "business_error.basic_integration_request_not_allowed";
    static final String NO_LICENSE_TYPE_TEXT = "No license type is assigned";

    private static final int MAX_CAUSE_DEPTH = 10;

    private OctaneAccessErrors() {
    }

    /**
     * Looks for the error in the exception and in its causes: the Octane error is wrapped, for example, when it is
     * received while signing in.
     */
    public static Optional<Kind> classify(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH; depth++, current = current.getCause()) {
            if (current instanceof RestStatusException
                    && BASIC_INTEGRATION_KEY_ERROR_CODE.equals(((RestStatusException) current).getErrorCode())) {
                return Optional.of(Kind.BASIC_INTEGRATION_KEY_NOT_ALLOWED);
            }

            String message = current.getMessage();
            if (message != null) {
                if (message.contains(BASIC_INTEGRATION_KEY_ERROR_CODE)) {
                    return Optional.of(Kind.BASIC_INTEGRATION_KEY_NOT_ALLOWED);
                }
                if (message.toLowerCase().contains(NO_LICENSE_TYPE_TEXT.toLowerCase())) {
                    return Optional.of(Kind.NO_LICENSE_TYPE);
                }
            }
        }
        return Optional.empty();
    }

    public static String describe(Kind kind) {
        switch (kind) {
            case BASIC_INTEGRATION_KEY_NOT_ALLOWED:
                return "The API key configured for this space is a Basic Integration API key. From Core Software Delivery Platform version "
                        + PluginConstants.JIRA_PLUGIN_CLIENT_VERSION + " the plugin requires a 3rd-party Integration API key with a license type. "
                        + "Create a 3rd-party Integration API key with a license type in Core Software Delivery Platform and use it in the space configuration.";
            default:
                return "No license type is assigned to the 3rd-party Integration API key used by the plugin. "
                        + "Assign a license type to the API key in Core Software Delivery Platform.";
        }
    }

    /**
     * @return the message to show for a licensed-integration error, empty if the exception is not one
     */
    public static Optional<String> userMessage(Throwable throwable) {
        return classify(throwable).map(OctaneAccessErrors::describe);
    }
}
