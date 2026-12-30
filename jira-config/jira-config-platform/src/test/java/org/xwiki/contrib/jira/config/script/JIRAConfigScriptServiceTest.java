/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.xwiki.contrib.jira.config.script;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Named;
import javax.inject.Provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.ArgumentCaptor;
import org.xwiki.component.descriptor.ComponentDescriptor;
import org.xwiki.component.descriptor.DefaultComponentDescriptor;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.context.Execution;
import org.xwiki.context.ExecutionContext;
import org.xwiki.contrib.jira.config.JIRAAuthenticationSettingsStore;
import org.xwiki.contrib.jira.config.JIRAConfigurationException;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.LogLevel;
import org.xwiki.test.junit5.LogCaptureExtension;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.XWikiContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link JIRAConfigScriptService}.
 *
 * @version $Id$
 */
@ComponentTest
class JIRAConfigScriptServiceTest
{
    private static final WikiReference WIKI = new WikiReference("wiki");

    private static final DocumentReference USER = new DocumentReference("wiki", "XWiki", "Admin");

    private static final DocumentReference AUTHOR = new DocumentReference("wiki", "XWiki", "Author");

    @RegisterExtension
    private LogCaptureExtension logCapture = new LogCaptureExtension(LogLevel.WARN);

    @InjectMockComponents
    private JIRAConfigScriptService scriptService;

    @MockComponent
    @Named("context")
    private ComponentManager contextComponentManager;

    @MockComponent
    private AuthorizationManager authorization;

    @MockComponent
    private Provider<XWikiContext> contextProvider;

    @MockComponent
    private Execution execution;

    private final JIRAAuthenticationSettingsStore basicAuthStore = mock(JIRAAuthenticationSettingsStore.class);

    private final JIRAAuthenticationSettingsStore oauthStore = mock(JIRAAuthenticationSettingsStore.class);

    @BeforeEach
    void setUp() throws Exception
    {
        when(this.execution.getContext()).thenReturn(new ExecutionContext());
        XWikiContext xcontext = mock(XWikiContext.class);
        when(this.contextProvider.get()).thenReturn(xcontext);
        when(xcontext.getWikiId()).thenReturn("wiki");
        when(xcontext.getUserReference()).thenReturn(USER);
        when(xcontext.getAuthorReference()).thenReturn(AUTHOR);
        when(this.authorization.hasAccess(Right.ADMIN, USER, WIKI)).thenReturn(true);
        when(this.authorization.hasAccess(Right.ADMIN, AUTHOR, WIKI)).thenReturn(true);

        Map<String, JIRAAuthenticationSettingsStore> stores = new LinkedHashMap<>();
        stores.put("basicAuth", this.basicAuthStore);
        stores.put("oauth", this.oauthStore);
        List<ComponentDescriptor<Object>> descriptors = new ArrayList<>();
        for (Map.Entry<String, JIRAAuthenticationSettingsStore> store : stores.entrySet()) {
            DefaultComponentDescriptor<Object> descriptor = new DefaultComponentDescriptor<>();
            descriptor.setRoleType(JIRAAuthenticationSettingsStore.class);
            descriptor.setRoleHint(store.getKey());
            descriptors.add(descriptor);
            when(this.contextComponentManager.hasComponent(JIRAAuthenticationSettingsStore.class, store.getKey()))
                .thenReturn(true);
            when(this.contextComponentManager.getInstance(JIRAAuthenticationSettingsStore.class, store.getKey()))
                .thenReturn(store.getValue());
        }
        when(this.contextComponentManager.getComponentDescriptorList((Type) JIRAAuthenticationSettingsStore.class))
            .thenReturn(descriptors);
    }

    @Test
    void saveAuthenticationSettings() throws Exception
    {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("username", "user");
        settings.put("enabled", 1);
        settings.put("scopes", List.of("read", "write"));
        settings.put("password", new String[] { "secret" });

        assertTrue(this.scriptService.saveAuthenticationSettings("basicAuth", "jira", "old", "https://jira.example.org",
            "", settings));

        ArgumentCaptor<JIRAServer> server = ArgumentCaptor.forClass(JIRAServer.class);
        verify(this.basicAuthStore).save(server.capture(), eq("old"),
            eq(Map.of("username", List.of("user"), "enabled", List.of("1"), "scopes", List.of("read", "write"),
                "password", List.of("secret"))));
        assertEquals("jira", server.getValue().getId());
        assertEquals("https://jira.example.org", server.getValue().getURL());
        assertEquals(JIRAServer.DATA_CENTER_DEPLOYMENT_TYPE, server.getValue().getDeploymentType());
        verify(this.oauthStore, never()).save(any(), any(), anyMap());
        assertNull(this.scriptService.getLastError());
    }

    @Test
    void saveAuthenticationSettingsWithoutAuthentication() throws Exception
    {
        assertTrue(this.scriptService.saveAuthenticationSettings("", "jira", "", "https://jira.example.org", "",
            null));
        assertTrue(this.scriptService.saveAuthenticationSettings(JIRAServer.NO_AUTHENTICATION_TYPE, "jira", "",
            "https://jira.example.org", "", Map.of()));

        verify(this.basicAuthStore, never()).save(any(), any(), anyMap());
        verify(this.oauthStore, never()).save(any(), any(), anyMap());
    }

    @Test
    void saveAuthenticationSettingsWithoutStore()
    {
        // E.g. an authentication type contributed by an extension written before the stores existed: its settings
        // would be lost silently.
        assertFalse(this.scriptService.saveAuthenticationSettings("old", "jira", "", "https://jira.example.org", "",
            Map.of()));

        JIRAConfigurationException error =
            assertInstanceOf(JIRAConfigurationException.class, this.scriptService.getLastError());
        assertEquals("No settings store found for the authentication type [old]", error.getMessage());
        assertEquals("jira.config.error.noSettingsStore", error.getTranslationKey());
        assertEquals("Failed to save the [old] authentication settings of the JIRA instance [jira]. Root cause: "
            + "[JIRAConfigurationException: No settings store found for the authentication type [old]]",
            this.logCapture.getMessage(0));
    }

    @Test
    void saveAuthenticationSettingsWithBrokenOtherStore() throws Exception
    {
        // E.g. an extension which can't be loaded: the instances of the other authentication types can still be saved.
        when(this.contextComponentManager.getInstance(JIRAAuthenticationSettingsStore.class, "oauth"))
            .thenThrow(new ComponentLookupException("broken"));

        assertTrue(this.scriptService.saveAuthenticationSettings("basicAuth", "jira", "jira",
            "https://jira.example.org", "", Map.of()));
        assertTrue(this.scriptService.deleteUnusedAuthenticationSettings("basicAuth", "jira", "jira"));

        verify(this.basicAuthStore).save(any(), eq("jira"), eq(Map.of()));
        assertEquals("Failed to remove the [oauth] authentication settings of the JIRA instance [jira]. Root cause: "
            + "[ComponentLookupException: broken]", this.logCapture.getMessage(0));
    }

    @Test
    void saveAuthenticationSettingsFailure() throws Exception
    {
        JIRAConfigurationException exception = new JIRAConfigurationException("error");
        doThrow(exception).when(this.basicAuthStore).save(any(), any(), anyMap());

        assertFalse(this.scriptService.saveAuthenticationSettings("basicAuth", "jira", "", "https://jira.example.org",
            "", Map.of()));

        assertEquals(exception, this.scriptService.getLastError());
        assertEquals("Failed to save the [basicAuth] authentication settings of the JIRA instance [jira]. Root cause: "
            + "[JIRAConfigurationException: error]", this.logCapture.getMessage(0));
    }

    @Test
    void withoutAdminRights() throws Exception
    {
        when(this.authorization.hasAccess(Right.ADMIN, USER, WIKI)).thenReturn(false);

        assertNoChangeAllowed();
    }

    @Test
    void withoutScriptAuthorAdminRights() throws Exception
    {
        // A script written by a user who isn't an administrator, viewed by an administrator.
        when(this.authorization.hasAccess(Right.ADMIN, AUTHOR, WIKI)).thenReturn(false);

        assertNoChangeAllowed();
    }

    private void assertNoChangeAllowed() throws Exception
    {
        assertFalse(this.scriptService.saveAuthenticationSettings("basicAuth", "jira", "", "https://jira.example.org",
            "", Map.of()));
        assertFalse(this.scriptService.deleteUnusedAuthenticationSettings("basicAuth", "jira", "old"));
        assertFalse(this.scriptService.deleteAuthenticationSettings("jira"));

        verify(this.basicAuthStore, never()).save(any(), any(), anyMap());
        verify(this.basicAuthStore, never()).delete(anyString());
        verify(this.oauthStore, never()).delete(anyString());
        String message = "Administration rights are required, for the current user and the script author, to"
            + " configure JIRA instances";
        assertEquals(message, this.scriptService.getLastError().getMessage());
        String rootCause = " Root cause: [JIRAConfigurationException: " + message + "]";
        assertEquals("Failed to save the [basicAuth] authentication settings of the JIRA instance [jira]." + rootCause,
            this.logCapture.getMessage(0));
        assertEquals("Failed to remove the unused authentication settings of the JIRA instances [jira, old]."
            + rootCause, this.logCapture.getMessage(1));
        assertEquals("Failed to remove the unused authentication settings of the JIRA instances [jira]." + rootCause,
            this.logCapture.getMessage(2));
    }

    @Test
    void deleteUnusedAuthenticationSettingsAfterRename() throws Exception
    {
        // E.g. an OAuth extension which isn't licensed: the other settings are still removed, and the failure is only
        // logged since these settings aren't used.
        doThrow(new JIRAConfigurationException("not licensed")).when(this.oauthStore).delete("new");

        assertTrue(this.scriptService.deleteUnusedAuthenticationSettings("basicAuth", "new", "old"));

        // The settings of the instance under its previous ID, and those of the other authentication types.
        verify(this.basicAuthStore).delete("old");
        verify(this.basicAuthStore, never()).delete("new");
        verify(this.oauthStore).delete("new");
        verify(this.oauthStore).delete("old");
        assertNull(this.scriptService.getLastError());
        assertEquals("Failed to remove the [oauth] authentication settings of the JIRA instance [new]. Root cause: "
            + "[JIRAConfigurationException: not licensed]", this.logCapture.getMessage(0));
    }

    @Test
    void deleteUnusedAuthenticationSettingsAfterTypeChange() throws Exception
    {
        // The instance switched from basic authentication to OAuth, without being renamed.
        assertTrue(this.scriptService.deleteUnusedAuthenticationSettings("oauth", "jira", "jira"));

        verify(this.basicAuthStore).delete("jira");
        verify(this.oauthStore, never()).delete(anyString());
    }

    @Test
    void deleteUnusedAuthenticationSettingsOfNewInstance() throws Exception
    {
        assertTrue(this.scriptService.deleteUnusedAuthenticationSettings("", "new", ""));

        // No authentication: no settings are used.
        verify(this.basicAuthStore).delete("new");
        verify(this.oauthStore).delete("new");
        verify(this.basicAuthStore, never()).delete("");
        verify(this.oauthStore, never()).delete("");
    }

    @Test
    void deleteAuthenticationSettings() throws Exception
    {
        doThrow(new JIRAConfigurationException("error")).when(this.oauthStore).delete("jira");

        // The instance is already deleted: the failure is only logged.
        assertTrue(this.scriptService.deleteAuthenticationSettings("jira"));

        verify(this.basicAuthStore).delete("jira");
        verify(this.oauthStore).delete("jira");
        assertEquals("Failed to remove the [oauth] authentication settings of the JIRA instance [jira]. Root cause: "
            + "[JIRAConfigurationException: error]", this.logCapture.getMessage(0));
    }
}
