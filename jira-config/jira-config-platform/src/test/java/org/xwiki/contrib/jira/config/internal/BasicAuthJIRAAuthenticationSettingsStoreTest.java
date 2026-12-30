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
package org.xwiki.contrib.jira.config.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.contrib.jira.config.JIRAConfigurationException;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.model.document.DocumentAuthors;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.user.SuperAdminUserReference;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xpn.xwiki.test.reference.ReferenceComponentList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

/**
 * Unit tests for {@link BasicAuthJIRAAuthenticationSettingsStore}.
 *
 * @version $Id$
 */
@OldcoreTest
@ReferenceComponentList
class BasicAuthJIRAAuthenticationSettingsStoreTest
{
    private static final String URL = "https://jira.example.org";

    private static final DocumentReference ADMIN = new DocumentReference("xwiki", "XWiki", "Admin");

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @InjectMockComponents
    private BasicAuthJIRAAuthenticationSettingsStore store;

    @BeforeEach
    void setUp()
    {
        this.oldcore.getXWikiContext().setUserReference(ADMIN);
    }

    @Test
    void saveNewInstance() throws Exception
    {
        this.store.save(server("jira"), "", settings("username", "user", "password", "secret"));

        assertEquals(List.of("jira:user:secret"), getSettings());
        // Hidden since it holds passwords, and always owned by the superadmin, whoever saved it.
        XWikiDocument document = getDocument();
        assertTrue(document.isHidden());
        DocumentAuthors authors = document.getAuthors();
        assertEquals(SuperAdminUserReference.INSTANCE, authors.getCreator());
        assertEquals(SuperAdminUserReference.INSTANCE, authors.getContentAuthor());
        assertEquals(SuperAdminUserReference.INSTANCE, authors.getEffectiveMetadataAuthor());
        assertEquals(SuperAdminUserReference.INSTANCE, authors.getOriginalMetadataAuthor());
    }

    @Test
    void saveNewInstanceReplacesLeftSettings() throws Exception
    {
        this.store.save(server("jira"), "", settings("username", "old", "password", "oldSecret"));

        this.store.save(server("jira"), null, settings("username", "user", "password", "secret"));

        assertEquals(List.of("jira:user:secret"), getSettings());
    }

    @Test
    void saveKeepsMissingAndEmptySecretValues() throws Exception
    {
        this.store.save(server("jira"), "", settings("username", "user", "password", "secret"));

        // The password isn't sent back to the browser: an empty value keeps it.
        this.store.save(server("jira"), "jira", settings("username", "other", "password", ""));
        assertEquals(List.of("jira:other:secret"), getSettings());

        // A new password replaces the stored one.
        this.store.save(server("jira"), "jira", settings("username", "other", "password", "newSecret"));
        assertEquals(List.of("jira:other:newSecret"), getSettings());

        // Settings that aren't sent are kept.
        this.store.save(server("jira"), "jira", Map.of());
        assertEquals(List.of("jira:other:newSecret"), getSettings());

        // Only the first value of a field is used.
        this.store.save(server("jira"), "jira", Map.of("username", List.of("first", "second"), "password", List.of()));
        assertEquals(List.of("jira:first:newSecret"), getSettings());
    }

    @Test
    void saveRenamedInstance() throws Exception
    {
        this.store.save(server("old"), "", settings("username", "user", "password", "secret"));
        this.store.save(server("other"), "", settings("username", "otherUser", "password", "otherSecret"));

        this.store.save(server("new"), "old", settings("username", "user2"));

        // The settings are copied: those of the previous ID are removed once the instance is saved, so that it keeps
        // them if its save fails.
        assertEquals(List.of("new:user2:secret", "old:user:secret", "other:otherUser:otherSecret"), getSettings());

        this.store.delete("old");
        assertEquals(List.of("new:user2:secret", "other:otherUser:otherSecret"), getSettings());
    }

    @Test
    void saveRenamedInstanceWithoutSettings() throws Exception
    {
        // E.g. the instance didn't authenticate before: the settings left for its new ID aren't reused.
        this.store.save(server("new"), "", settings("username", "left", "password", "leftSecret"));

        this.store.save(server("new"), "old", settings("username", "user", "password", ""));

        assertEquals(List.of("new:user:"), getSettings());
    }

    @Test
    void saveRemovesDuplicates() throws Exception
    {
        this.store.save(server("a"), "", settings("username", "a", "password", "secretA"));
        this.store.save(server("b"), "", settings("username", "b", "password", "secretB"));
        addObject("a", "duplicate", "duplicateSecret");
        addObject("b", "duplicate", "duplicateSecret");

        // Renaming "a" to "b" replaces the settings of "b", the first ones of "a" are copied.
        this.store.save(server("b"), "a", Map.of());
        assertEquals(List.of("a:a:secretA", "a:duplicate:duplicateSecret", "b:a:secretA"), getSettings());

        // Then all the settings of "a" are removed.
        this.store.delete("a");
        assertEquals(List.of("b:a:secretA"), getSettings());
    }

    @Test
    void saveWithoutId()
    {
        JIRAConfigurationException exception = assertThrows(JIRAConfigurationException.class,
            () -> this.store.save(server(" "), "", settings("username", "user")));

        assertEquals("The JIRA instance has no ID", exception.getMessage());
    }

    @Test
    void loadFailure() throws Exception
    {
        doThrow(new XWikiException()).when(this.oldcore.getSpyXWiki())
            .getDocument(eq(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_CONFIG_REFERENCE), any(XWikiContext.class));

        JIRAConfigurationException exception = assertThrows(JIRAConfigurationException.class,
            () -> this.store.save(server("jira"), "", settings("username", "user")));
        assertEquals("Failed to load the basic authentication settings", exception.getMessage());

        exception = assertThrows(JIRAConfigurationException.class, () -> this.store.delete("jira"));
        assertEquals("Failed to load the basic authentication settings", exception.getMessage());
    }

    @Test
    void saveFailure() throws Exception
    {
        doThrow(new XWikiException()).when(this.oldcore.getSpyXWiki()).saveDocument(any(XWikiDocument.class),
            anyString(), anyBoolean(), any(XWikiContext.class));

        JIRAConfigurationException exception = assertThrows(JIRAConfigurationException.class,
            () -> this.store.save(server("jira"), "", settings("username", "user", "password", "secret")));
        assertEquals("Failed to save the basic authentication settings", exception.getMessage());
    }

    @Test
    void createFailure() throws Exception
    {
        // E.g. the class of the settings can't be loaded.
        doThrow(new XWikiException()).when(this.oldcore.getSpyXWiki())
            .getXClass(any(DocumentReference.class), any(XWikiContext.class));

        JIRAConfigurationException exception = assertThrows(JIRAConfigurationException.class,
            () -> this.store.save(server("jira"), "", settings("username", "user", "password", "secret")));
        assertEquals("Failed to create the basic authentication settings", exception.getMessage());
        assertEquals(List.of(), getSettings());
    }

    @Test
    void delete() throws Exception
    {
        this.store.save(server("a"), "", settings("username", "a", "password", "secretA"));
        this.store.save(server("b"), "", settings("username", "b", "password", "secretB"));

        this.store.delete("a");
        this.store.delete("unknown");
        this.store.delete("");

        assertEquals(List.of("b:b:secretB"), getSettings());
    }

    private Map<String, List<String>> settings(String... namesAndValues)
    {
        Map<String, List<String>> settings = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            settings.put(namesAndValues[i], List.of(namesAndValues[i + 1]));
        }
        return settings;
    }

    private void addObject(String id, String username, String password) throws Exception
    {
        XWikiContext xcontext = this.oldcore.getXWikiContext();
        XWikiDocument document = getDocument().clone();
        BaseObject object =
            document.newXObject(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_DATA_CLASS_REFERENCE, xcontext);
        object.setStringValue("id", id);
        object.setStringValue("username", username);
        object.setStringValue("password", password);
        xcontext.getWiki().saveDocument(document, xcontext);
    }

    private JIRAServer server(String id)
    {
        return new JIRAServer(URL, id, null, "");
    }

    private XWikiDocument getDocument() throws Exception
    {
        XWikiContext xcontext = this.oldcore.getXWikiContext();
        return xcontext.getWiki().getDocument(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_CONFIG_REFERENCE, xcontext);
    }

    private List<String> getSettings() throws Exception
    {
        return getDocument().getXObjects(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_DATA_CLASS_REFERENCE).stream()
            .filter(object -> object != null)
            .map(object -> String.join(":", object.getStringValue("id"), object.getStringValue("username"),
                object.getStringValue("password")))
            .sorted()
            .collect(Collectors.toList());
    }
}
