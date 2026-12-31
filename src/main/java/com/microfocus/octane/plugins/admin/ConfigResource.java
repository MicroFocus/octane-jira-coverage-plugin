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

package com.microfocus.octane.plugins.admin;

import com.atlassian.jira.component.ComponentAccessor;
import jakarta.inject.Named;
import com.atlassian.plugin.spring.scanner.annotation.imports.ComponentImport;
import com.atlassian.sal.api.user.UserManager;
import com.atlassian.sal.api.user.UserProfile;
import com.microfocus.octane.plugins.configuration.*;
import com.microfocus.octane.plugins.configuration.adminparameters.AdminParameterCatalog;
import com.microfocus.octane.plugins.configuration.adminparameters.AdminParameterDefinition;
import com.microfocus.octane.plugins.configuration.v3.SpaceConfiguration;
import com.microfocus.octane.plugins.configuration.v3.WorkspaceConfiguration;
import com.microfocus.octane.plugins.descriptors.OctaneEntityTypeManager;
import com.microfocus.octane.plugins.rest.ProxyConfiguration;
import org.apache.commons.lang.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import java.util.*;
import java.util.stream.Collectors;

@Consumes({MediaType.APPLICATION_JSON})
@Produces({MediaType.APPLICATION_JSON})
@Path("/")
@Named
public class ConfigResource {

    private static final Logger log = LoggerFactory.getLogger(ConfigResource.class);

    @Context
    HttpServletRequest request;

    private final UserManager userManager;

    @Inject
    public ConfigResource(@ComponentImport UserManager userManager) {
        this.userManager = userManager;
    }

    @GET
    @Path("/workspaces-dialog/additional-data")
    public Response getDataForWorkspaceDialog(@QueryParam("space-config-id") String spaceConfId, @QueryParam("workspace-config-id") String workspaceConfId) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            SpaceConfiguration spaceConfig = ConfigurationManager.getInstance().getSpaceConfigurationById(spaceConfId, true).get();
            ConfigurationUtil.validateSpaceConfigurationConnectivity(spaceConfig);

            Collection<KeyValueItem> select2workspaces = ConfigurationUtil.getValidWorkspaces(spaceConfId);

            Collection<KeyValueItem> select2Projects = ConfigurationUtil.getValidProjectsMap();

            Collection<KeyValueItem> select2IssueTypes = ComponentAccessor.getConstantsManager().getAllIssueTypeObjects()
                    .stream()
                    .map(e -> new KeyValueItem(e.getName(), e.getName()))
                    .sorted(Comparator.comparing(KeyValueItem::getId))
                    .collect(Collectors.toList());

            Map<String, Object> data = new HashMap<>();
            data.put("workspaces", select2workspaces);
            data.put("issueTypes", select2IssueTypes);
            data.put("projects", select2Projects);

            return Response.ok(data).build();
        } catch (Exception e) {
            log.error(String.format("Cause: %s, Message: %s, Stack trace: %s" , e.getCause(), e.getMessage(), Arrays.toString(e.getStackTrace())));
            return Response.status(Status.INTERNAL_SERVER_ERROR).entity(e.getMessage()).build();
        }
    }

    @GET
    @Path("/workspaces")
    public Response getAllWorkspaceConfigurations() {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }
        Collection<WorkspaceConfigurationDto> result = ConfigurationManager.getInstance().getWorkspaceConfigurations()
                .stream().map(wc -> ConfigurationUtil.convertToDto(wc, getSpaceConfigurationId2Name()))
                //.sorted((h1, h2) -> h1.getWorkspace().getText().compareTo(h2.getWorkspace().getText()))
                .collect(Collectors.toList());

        return Response.ok(result).build();
    }

    @GET
    @Path("/workspaces/{id}")
    public Response getWorkspaceConfigurationById(@PathParam("id") String id) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        Optional<WorkspaceConfiguration> optResult = ConfigurationManager.getInstance().getWorkspaceConfigurationById(id, false);

        if (optResult.isPresent()) {
            return Response.ok(ConfigurationUtil.convertToDto(optResult.get(), getSpaceConfigurationId2Name())).build();
        } else {
            return Response.status(Status.NOT_FOUND).build();
        }
    }

    @GET
    @Path("/workspaces/supported-octane-types")
    public Response getSupportedOctaneTypes(@QueryParam("space-config-id") String spaceConfigurationId, @QueryParam("workspace-ids") String workspaceIds, @QueryParam("udf-name") String udfName) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        List<Long> workspaceIdsList;
        try {
            workspaceIdsList = Arrays.stream(workspaceIds.split(",")).map(Long::parseLong).collect(Collectors.toList());
        } catch (NumberFormatException e) {
            log.error(e.getMessage());

            return Response.serverError().entity("Workspace id not a valid number: " + e.getMessage()).build();
        }

        SpaceConfiguration sc = ConfigurationManager.getInstance().getSpaceConfigurationById(spaceConfigurationId, true).get();
        List<Set<String>> types;
        try {
            types = workspaceIdsList.stream()
                    .map(wsId -> OctaneRestManager.getSupportedOctaneTypes(sc, wsId, udfName))
                        .collect(Collectors.toList());
        } catch (RuntimeException e) {
            return toAccessErrorResponseOrRethrow(e);
        }

        Set<String> commonEntityTypes = ConfigurationUtil.retainAllSets(types);

        List<String> names = commonEntityTypes.stream().map(t -> OctaneEntityTypeManager.getByTypeName(t).getLabel()).sorted().collect(Collectors.toList());

        return Response.ok(names).build();
    }

    @GET
    @Path("/workspaces/possible-jira-fields")
    public Response getPossibleJiraFields(@QueryParam("space-config-id") String spaceConfigurationId, @QueryParam("workspace-ids") String workspaceIds) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        List<Long> workspaceIdsList;
        try {
            workspaceIdsList = Arrays.stream(workspaceIds.split(",")).map(Long::parseLong).collect(Collectors.toList());
        } catch (NumberFormatException e) {
            log.error(e.getMessage());

            return Response.serverError().entity("Workspace id not a valid number: " + e.getMessage()).build();
        }

        SpaceConfiguration sc = ConfigurationManager.getInstance().getSpaceConfigurationById(spaceConfigurationId, true).get();
        List<Set<String>> allPossibleUdfs;
        try {
            allPossibleUdfs = workspaceIdsList.stream()
                    .map(wsId -> OctaneRestManager.getPossibleJiraFields(sc, wsId))
                    .collect(Collectors.toList());
        } catch (RuntimeException e) {
            return toAccessErrorResponseOrRethrow(e);
        }

        Set<String> commonPossibleUdfNames = ConfigurationUtil.retainAllSets(allPossibleUdfs);

        return Response.ok(commonPossibleUdfNames).build();
    }

    @POST
    @Path("/workspaces")
    public Response addWorkspaceConfiguration(WorkspaceConfigurationDto wco) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            WorkspaceConfiguration wc = ConfigurationUtil.validateRequiredAndConvertToInternal(wco, true);
            if (doesWorkspaceConfigurationAlreadyExists(wc)) {
                return Response.status(Response.Status.CONFLICT).entity("This configuration is identical to one that currently exists.").build();
            }
            wc = ConfigurationManager.getInstance().addWorkspaceConfiguration(wc);
            WorkspaceConfigurationDto outputWco = ConfigurationUtil.convertToDto(wc, getSpaceConfigurationId2Name());
            return Response.ok(outputWco).build();
        } catch (Exception e) {
            return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
        }
    }

    @PUT
    @Path("/workspaces/{workspaceConfigurationId}")
    public Response updateWorkspaceConfiguration(@PathParam("workspaceConfigurationId") String workspaceConfigurationId, WorkspaceConfigurationDto wco) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            wco.setId(workspaceConfigurationId);
            WorkspaceConfiguration wc = ConfigurationUtil.validateRequiredAndConvertToInternal(wco, false);
            WorkspaceConfiguration updatedWc = ConfigurationManager.getInstance().updateWorkspaceConfiguration(wc);
            WorkspaceConfigurationDto outputWco = ConfigurationUtil.convertToDto(updatedWc, getSpaceConfigurationId2Name());
            return Response.ok(outputWco).build();
        } catch (Exception e) {
            return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
        }
    }


    @DELETE
    @Path("/workspaces/{id}")
    public Response deleteWorkspaceConfigurationById(@PathParam("id") String id) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        boolean deleted = ConfigurationManager.getInstance().removeWorkspaceConfiguration(id);
        if (deleted) {
            return Response.ok().build();
        } else {
            return Response.status(Status.NOT_FOUND).build();
        }
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path("/proxy")
    public Response getProxy() {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        ProxyConfigurationDto outgoing = new ProxyConfigurationDto();
        ProxyConfiguration config = ConfigurationManager.getInstance().getProxySettings();
        if (config != null) {
            outgoing.setHost(config.getHost());
            outgoing.setPort(config.getPort() == null ? "" : config.getPort().toString());
            outgoing.setUsername(config.getUsername());

            if (StringUtils.isNotEmpty(config.getPassword())) {
                outgoing.setPassword(PluginConstants.PASSWORD_REPLACE);
            } else {
                outgoing.setPassword("");
            }

            outgoing.setNonProxyHost(config.getNonProxyHost());
        }

        return Response.ok(outgoing).build();
    }

    @PUT
    @Produces(MediaType.APPLICATION_JSON)
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("/proxy")
    public Response setProxy(final ProxyConfigurationDto proxyDto) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        Integer port = null;
        if (StringUtils.isNotEmpty(proxyDto.getHost())) {
            try {
                port = Integer.parseInt(proxyDto.getPort());
                if (!(port >= 0 && port <= 65535)) {
                    return Response.status(Status.CONFLICT).entity("Port must range from 0 to 65,535.").build();
                }

            } catch (NumberFormatException e) {
                return Response.status(Status.CONFLICT).entity("Port must be numeric value.").build();
            }
        }

        ConfigurationManager.getInstance().saveProxyConfiguration(proxyDto);
        return Response.ok().build();
    }

    /** All admin-tunable parameters: definition (name, default, range, description) + current effective value. */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path("/parameters")
    public Response getParameters() {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        return Response.ok(toParameterDtos()).build();
    }

    /**
     * Saves parameter values, sent as a JSON object {"PARAMETER_NAME": value, ...}. Parameters not included
     * keep their current value. All-or-nothing: if any entry is unknown or invalid, nothing is saved.
     */
    @PUT
    @Produces(MediaType.APPLICATION_JSON)
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("/parameters")
    public Response setParameters(final Map<String, Object> newValues) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        if (newValues == null || newValues.isEmpty()) {
            return Response.status(Status.CONFLICT).entity("No parameter values were provided.").build();
        }

        Map<AdminParameterDefinition<?>, Object> validatedAdminParametersMap = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();

        newValues.forEach((name, rawValue) -> {
            Optional<AdminParameterDefinition<?>> parameter = AdminParameterCatalog.getByName(name);

            if (!parameter.isPresent()) {
                errors.add("Unknown parameter: " + name + ".");
                return;
            }

            Object value = parameter.get().validateAndConvert(rawValue);
            if (value == null) {
                errors.add("Invalid value for parameter: " + name + ".");
                return;
            }
            validatedAdminParametersMap.put(parameter.get(), value);
        });

        if (!errors.isEmpty()) {
            return Response.status(Status.CONFLICT).entity(String.join(" ", errors)).build();
        }

        ConfigurationManager.getInstance().saveParameterValues(validatedAdminParametersMap);

        return Response.ok(toParameterDtos()).build();
    }

    private static List<AdminParameterDto> toParameterDtos() {
        Map<String, Object> values = ConfigurationManager.getInstance().getParameterValues();

        return AdminParameterCatalog.getAll().stream()
                .map(p -> new AdminParameterDto(p, values.get(p.getName())))
                .collect(Collectors.toList());
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path("/spaces")
    public Response getSpaceConfigurations() {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        List<SpaceConfigurationDto> outgoing = ConfigurationManager.getInstance().getSpaceConfigurations()
                .stream().map(ConfigurationUtil::convertToDto).collect(Collectors.toList());

        return Response.ok(outgoing).build();
    }

    @POST
    @Path("spaces")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response addSpaceConfiguration(SpaceConfigurationDto sco) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            ConfigurationUtil.validateName(sco);
            SpaceConfiguration spaceConfig = ConfigurationUtil.validateRequiredAndConvertToInternal(sco, true);
            ConfigurationUtil.doSpaceConfigurationUniquenessValidation(spaceConfig, false);
            ConfigurationManager.getInstance().addSpaceConfiguration(spaceConfig);
            return Response.ok(ConfigurationUtil.convertToDto(spaceConfig)).build();
        } catch (IllegalArgumentException e) {
            return Response.status(Status.CONFLICT).entity("Failed to add configuration : " + e.getMessage()).build();
        }
    }

    @PUT
    @Produces(MediaType.APPLICATION_JSON)
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("spaces/{id}")
    public Response updateSpaceConfiguration(@PathParam("id") String id, final SpaceConfigurationDto sco) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            sco.setId(id);
            ConfigurationUtil.validateName(sco);
            SpaceConfiguration spaceConfig = ConfigurationUtil.validateRequiredAndConvertToInternal(sco, false);
            ConfigurationUtil.doSpaceConfigurationUniquenessValidation(spaceConfig, false);
            SpaceConfiguration updated = ConfigurationManager.getInstance().updateSpaceConfiguration(spaceConfig);
            return Response.ok(ConfigurationUtil.convertToDto(updated)).build();
        } catch (IllegalArgumentException e) {
            return Response.status(Status.CONFLICT).entity("Failed to update configuration : " + e.getMessage()).build();
        }
    }

    @DELETE
    @Path("spaces/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response deleteSpaceConfiguration(@PathParam("id") String id) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        boolean deleted = ConfigurationManager.getInstance().removeSpaceConfiguration(id);
        if (deleted) {
            return Response.ok().build();
        } else {
            return Response.status(Status.NOT_FOUND).build();
        }
    }

    @POST
    @Path("spaces/test-connection")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response testSpaceConfiguration(SpaceConfigurationDto spaceConfigurationDto) {
        if (!hasPermission()) {
            return Response.status(Status.FORBIDDEN).build();
        }

        try {
            boolean isNewConfig = StringUtils.isEmpty(spaceConfigurationDto.getId());
            SpaceConfiguration spaceConfig = ConfigurationUtil.validateRequiredAndConvertToInternal(spaceConfigurationDto, isNewConfig);
            ConfigurationUtil.validateSpaceConfigurationConnectivity(spaceConfig);
            ConfigurationUtil.doSpaceConfigurationUniquenessValidation(spaceConfig, true);
            return Response.ok().build();
        } catch (Exception e) {
            return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
        }
    }

    // the licensed-integration errors (Basic Integration key, no license type) get a clear message, other errors are not handled here
    private static Response toAccessErrorResponseOrRethrow(RuntimeException e) {
        Optional<String> accessError = OctaneAccessErrors.userMessage(e);
        if (accessError.isPresent()) {
            return Response.status(Status.CONFLICT).entity(accessError.get()).build();
        }
        throw e;
    }

    private boolean doesWorkspaceConfigurationAlreadyExists(WorkspaceConfiguration wscToBeAdded) {
        return ConfigurationManager.getInstance().getWorkspaceConfigurations().stream()
                .anyMatch(wsc -> wsc.getSpaceConfigurationId().equals(wscToBeAdded.getSpaceConfigurationId()) &&
                        wsc.getOctaneConfigGrouping().equals(wscToBeAdded.getOctaneConfigGrouping()) &&
                        wsc.getJiraConfigGrouping().equals(wscToBeAdded.getJiraConfigGrouping()));
    }

    private boolean hasPermission() {
        UserProfile username = userManager.getRemoteUser(request);
        return isAdministrator(userManager, username);
    }

    private Map<String, String> getSpaceConfigurationId2Name() {
        Map<String, String> spaceConfigurationId2Name = ConfigurationManager.getInstance().getSpaceConfigurations().stream()
                .collect(Collectors.toMap(SpaceConfiguration::getId, SpaceConfiguration::getName));
        return spaceConfigurationId2Name;
    }

    public static boolean isAdministrator(UserManager userManager, UserProfile username) {
        return username != null && (userManager.isSystemAdmin(username.getUserKey()) || userManager.isAdmin(username.getUserKey()));
    }
}


