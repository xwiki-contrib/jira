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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;
import org.xwiki.contrib.jira.config.JIRAAuthenticationSettingsStore;
import org.xwiki.contrib.jira.config.JIRAConfigurationException;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.model.document.DocumentAuthors;
import org.xwiki.user.SuperAdminUserReference;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;

/**
 * Stores the basic authentication settings of the JIRA instances, read by {@link BasicAuthJIRAAuthenticatorFactory}:
 * one {@code JIRA.JIRAAuth.BasicAuthClass} object per instance ID in {@code JIRA.JIRAAuth.BasicAuthConfiguration}.
 *
 * @version $Id$
 * @since 11.2.0
 */
@Component
@Singleton
@Named(BasicAuthJIRAAuthenticatorFactory.HINT)
public class BasicAuthJIRAAuthenticationSettingsStore implements JIRAAuthenticationSettingsStore
{
    /**
     * The name of the user name field and property.
     */
    public static final String USERNAME = "username";

    /**
     * The name of the password field and property.
     */
    public static final String PASSWORD = "password";

    private static final String ID = "id";

    @Inject
    private Provider<XWikiContext> contextProvider;

    @Override
    public void save(JIRAServer server, String previousId, Map<String, List<String>> settings)
        throws JIRAConfigurationException
    {
        String id = server.getId();
        if (StringUtils.isBlank(id)) {
            throw new JIRAConfigurationException("The JIRA instance has no ID");
        }

        XWikiContext xcontext = this.contextProvider.get();
        XWikiDocument document = getDocument(xcontext);

        // The settings of the instance. A new instance doesn't reuse the settings left for its ID (e.g. by a deleted
        // instance whose settings couldn't be removed): they're replaced. A renamed instance gets a copy of the
        // settings stored under its previous ID, which are removed once the instance is saved. Without any (e.g. the
        // instance had no authentication), the settings left for its new ID aren't reused either.
        BaseObject settingsObject = null;
        if (StringUtils.isNotEmpty(previousId)) {
            BaseObject previousObject = getObjects(document, previousId).stream().findFirst().orElse(null);
            if (previousObject != null && !previousId.equals(id)) {
                settingsObject = newObject(document, xcontext);
                settingsObject.setStringValue(USERNAME, previousObject.getStringValue(USERNAME));
                settingsObject.setStringValue(PASSWORD, previousObject.getStringValue(PASSWORD));
            } else {
                settingsObject = previousObject;
            }
        }
        if (settingsObject == null) {
            settingsObject = newObject(document, xcontext);
        }

        // Only one settings object per instance ID.
        for (BaseObject duplicate : getObjects(document, id)) {
            if (duplicate != settingsObject) {
                document.removeXObject(duplicate);
            }
        }

        settingsObject.setStringValue(ID, id);
        // A missing user name keeps the current one.
        String username = getValue(settings, USERNAME);
        if (username != null) {
            settingsObject.setStringValue(USERNAME, username);
        }
        // The stored password is never sent to the browser: an empty value keeps it.
        String password = getValue(settings, PASSWORD);
        if (StringUtils.isNotEmpty(password)) {
            settingsObject.setStringValue(PASSWORD, password);
        }

        saveDocument(document, String.format("Saved the basic authentication of the JIRA instance [%s]", id),
            xcontext);
    }

    @Override
    public void delete(String id) throws JIRAConfigurationException
    {
        if (StringUtils.isEmpty(id)) {
            return;
        }

        XWikiContext xcontext = this.contextProvider.get();
        XWikiDocument document = getDocument(xcontext);
        List<BaseObject> settingsObjects = getObjects(document, id);
        if (!settingsObjects.isEmpty()) {
            settingsObjects.forEach(document::removeXObject);
            saveDocument(document,
                String.format("Removed the basic authentication of the JIRA instance [%s]", id), xcontext);
        }
    }

    private BaseObject newObject(XWikiDocument document, XWikiContext xcontext) throws JIRAConfigurationException
    {
        try {
            return document.newXObject(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_DATA_CLASS_REFERENCE, xcontext);
        } catch (XWikiException e) {
            throw new JIRAConfigurationException("Failed to create the basic authentication settings", e);
        }
    }

    private String getValue(Map<String, List<String>> settings, String name)
    {
        List<String> values = settings.get(name);
        return values == null || values.isEmpty() ? null : StringUtils.defaultString(values.get(0));
    }

    private XWikiDocument getDocument(XWikiContext xcontext) throws JIRAConfigurationException
    {
        try {
            // Clone the cached document before changing it.
            return xcontext.getWiki()
                .getDocument(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_CONFIG_REFERENCE, xcontext).clone();
        } catch (XWikiException e) {
            throw new JIRAConfigurationException("Failed to load the basic authentication settings", e);
        }
    }

    private List<BaseObject> getObjects(XWikiDocument document, String id)
    {
        List<BaseObject> objects = new ArrayList<>();
        for (BaseObject object : document.getXObjects(
            BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_DATA_CLASS_REFERENCE)) {
            // Deleted objects leave a null in the list.
            if (object != null && Objects.equals(id, object.getStringValue(ID))) {
                objects.add(object);
            }
        }
        return objects;
    }

    private void saveDocument(XWikiDocument document, String comment, XWikiContext xcontext)
        throws JIRAConfigurationException
    {
        // The settings hold passwords: the page is hidden, and its authors are always the superadmin, as
        // JIRAConfigurationMigrator ensures, whoever the administrator who saved them.
        document.setHidden(true);
        DocumentAuthors authors = document.getAuthors();
        authors.setCreator(SuperAdminUserReference.INSTANCE);
        authors.setContentAuthor(SuperAdminUserReference.INSTANCE);
        authors.setEffectiveMetadataAuthor(SuperAdminUserReference.INSTANCE);
        authors.setOriginalMetadataAuthor(SuperAdminUserReference.INSTANCE);
        try {
            xcontext.getWiki().saveDocument(document, comment, true, xcontext);
        } catch (XWikiException e) {
            throw new JIRAConfigurationException("Failed to save the basic authentication settings", e);
        }
    }
}
