# Core Software Delivery Platform Quality Insight Plugin for Atlassian Jira

[Official documentation](https://admhelp.microfocus.com/octane/en/latest/Online/Content/UserGuide/jira-octane-plugin.htm)

[OpenText Marketplace]( https://marketplace.microfocus.com/appdelivery/content/alm-octane-test-management-for-jira-plugin)

 
## Overview:
The test coverage plugin enables you to see quality from Core Software Delivery Platform within JIRA, for JIRA issues that have parallel
Core Software Delivery Platform features/users stories/defects/tasks/requirements/application modules. To do this, you need to have a user-defined field (UDF) 
in the entity in Core Software Delivery Platform which contains its corresponding JIRA issue key. After you configure the plugin,
JIRA shows the Core Software Delivery Platform test coverage and latest run statuses. For example, this is useful if you manage development
in JIRA, and QA in Core Software Delivery Platform.

The plugin is for JIRA on-premises versions 8.x and 9.x.

Supported Core Software Delivery Platform versions: CP10 and later.
We strongly recommend upgrading Core Software Delivery Platform to version 27.1.30 or later (see [Client type and licensing](#client-type-and-licensing)).

## Client type and licensing:
The plugin identifies itself to Core Software Delivery Platform with a client type (the `HPECLIENTTYPE` request header).
Starting with plugin version 27.1.1, the client type is `JIRA_PLUGIN_CLIENT`, so Core Software Delivery Platform treats the plugin
as a licensed integration. The client type is chosen per space configuration, from the version of Core Software Delivery Platform
(read without signing in, so it is known before the first authenticated call):

| Core Software Delivery Platform version | Client type sent by plugin 27.1.1 and later |
|---|---|
| 27.1.30 and later | `JIRA_PLUGIN_CLIENT` |
| Earlier than 27.1.30 | `HPE_CI_CLIENT` (as in previous plugin versions) |

Requirements and behavior:
* With `JIRA_PLUGIN_CLIENT`, the client ID and client secret in the space configuration must belong to a **3rd-party Integration API key
with a license type**. The key consumes a Core Software Delivery Platform license.
* A **Basic Integration API key** is rejected by Core Software Delivery Platform (403, `business_error.basic_integration_request_not_allowed`). 
A 3rd-party API key without a license type is rejected too (“No license type is assigned to the 3rd party API key”). 
The plugin shows these errors in Test Connection, in the workspace dialog and in the coverage widget, and never switches to another client type by itself.
* Plugin versions earlier than 27.1.1 are not changed: they keep sending `HPE_CI_CLIENT` to every Core Software Delivery Platform version.
Upgrade the plugin to 27.1.1 or later, together with Core Software Delivery Platform, to use the licensed client type.
* Plugin 27.1.1 and later on Core Software Delivery Platform earlier than 27.1.30 sends `HPE_CI_CLIENT`. 
Upgrade Core Software Delivery Platform to 27.1.30 or later to use the licensed client type.
* If the version of Core Software Delivery Platform cannot be read, the plugin reports a connection error. It does not fall back to another client type.

### Fallback to the previous client type
If there is a problem with the new client type, contact Support. Support can make the plugin send `HPE_CI_CLIENT` again,
without a new plugin release.

## Configuration:
The plugin configuration is for one Core Software Delivery Platform space. You can configure multiple workspaces in this space.

1. Create a UDF of type string in your Core Software Delivery Platform features and user stories, containing the entity’s JIRA issue key. You 
can do this when you synchronize JIRA with Core Software Delivery Platform, or without synchronization. For example, if you have a user story 
in Core Software Delivery Platform to cover the quality of a user story in JIRA, you can create a UDF and manually enter its JIRA issue key.
2. In the plugin configuration screen enter your Core Software Delivery Platform space details: Core Software Delivery Platform URL, and client ID and client secret
used to access the space.
3. Create one or more workspace configurations for the space as follows:
    * Select a workspace or multiple workspaces.
    * Enter the Core Software Delivery Platform UDF in the Mapping field area (for example, jira_key_udf). The icon next to the mapping field 
area provides suggestions for relevant UDFs based on the workspace you selected. These are the fields that include 
"jira" in their name.
    * The Entity types field is automatically populated with the Core Software Delivery Platform entities that have this UDF defined, to help 
you verify that you entered the correct mapping field.
    * Select one or more JIRA projects and JIRA issue types where you want to see quality from Core Software Delivery Platform. Each JIRA 
project can be mapped to one workspace only.

Note: 
* If you experience connection problems, add a proxy in the upper right corner of the screen.
* You can edit a workspace configuration using the ellipses (…) at the right of the workspace configuration table.
 
## Core Software Delivery Platform Test Coverage Widget Summary:
After setting up the plugin, the Core Software Delivery Platform Test Coverage widget is added to issue details. The widget shows the number 
of tests related to the entity, and the summary of the last runs of these tests.

Each test can be executed using more than one configuration, for example using different browsers. The widget shows 
a summary of the last run status of all the configurations. As a result, an entity might have (for example) 1 test and 
3 test runs, since each run reflects a different configuration. You can drill from the widget to the entity in Core Software Delivery Platform, 
and to its related test details. 



## Dev

The plugin is build by using [Atlassian Sdk](https://developer.atlassian.com/server/framework/atlassian-sdk/).

Here are the SDK commands you'll use :

* atlas-run         -- installs this plugin into the product and starts it on localhost
* atlas-debug       -- same as atlas-run, but allows a debugger to attach at port 5005
* atlas-package     -- packages the plugin artifacts 
* atlas-help        -- prints description for all commands in the SDK

//deprecated
* atlas-mvn package -- after atlas-run or atlas-debug, reinstalls the plugin into the running product instance
* atlas-mvn package spotbugs:check --spotbug check



Full documentation is always available at:
https://developer.atlassian.com/display/DOCS/Introduction+to+the+Atlassian+Plugin+SDK
https://developer.atlassian.com/server/framework/atlassian-sdk/atlas-package/
