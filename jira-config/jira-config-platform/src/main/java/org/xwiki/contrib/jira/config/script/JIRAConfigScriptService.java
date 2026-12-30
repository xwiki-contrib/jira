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
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.descriptor.ComponentDescriptor;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.context.Execution;
import org.xwiki.contrib.jira.config.JIRAAuthenticationSettingsStore;
import org.xwiki.contrib.jira.config.JIRAConfigurationException;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.script.service.ScriptService;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.stability.Unstable;

import com.xpn.xwiki.XWikiContext;

/**
 * Changes the JIRA configuration from the JIRA administration ({@code JIRA.JIRAConfigService}). The authentication
 * settings of the JIRA instances are stored by the {@link JIRAAuthenticationSettingsStore} named after their
 * authentication type. All the methods require administration rights on the current wiki, both for the current user
 * and for the author of the calling script, so that a script written by a user who isn't an administrator can't change
 * the settings when an administrator views it. The caller checks the CSRF token.
 *
 * @version $Id$
 * @since 11.2.0
 */
@Component
@Named("jiraConfig")
@Singleton
@Unstable
public class JIRAConfigScriptService implements ScriptService
{
    private static final String ERROR_KEY = "scriptservice.jiraConfig.error";

    private static final String NO_STORE_TRANSLATION_KEY = "jira.config.error.noSettingsStore";

    @Inject
    @Named("context")
    private Provider<ComponentManager> componentManagerProvider;

    @Inject
    private AuthorizationManager authorization;

    @Inject
    private Provider<XWikiContext> contextProvider;

    @Inject
    private Execution execution;

    @Inject
    private Logger logger;

    /**
     * Save the authentication settings of a JIRA instance, with the store of its authentication type. Call it before
     * saving the instance, then call {@link #deleteUnusedAuthenticationSettings(String, String, String)}.
     *
     * @param authenticationType the authentication type of the instance; empty or {@link
     *     JIRAServer#NO_AUTHENTICATION_TYPE} when the instance doesn't authenticate
     * @param id the ID of the instance, under which the settings are stored
     * @param previousId the ID under which the settings are stored: the current ID of the instance, or the ID it had
     *     before being renamed. Empty for a new instance, or when the authentication type of the instance changes (see
     *     {@link JIRAAuthenticationSettingsStore#save})
     * @param url the URL of the instance
     * @param deploymentType the deployment type of the instance
     * @param settings the fields displayed for the authentication type, by field name: a value, or a list or an array
     *     of values (e.g. the request parameter map), as a browser submits a form (an unchecked checkbox is missing).
     *     {@code null} means no field
     * @return {@code true} if the settings were saved, or if the authentication type is empty or {@link
     *     JIRAServer#NO_AUTHENTICATION_TYPE} (nothing to save); {@code false}
     *     otherwise (see {@link #getLastError()}), e.g. when no store exists for the authentication type: an extension
     *     written before the store existed would otherwise lose its settings silently
     */
    public boolean saveAuthenticationSettings(String authenticationType, String id, String previousId, String url,
        String deploymentType, Map<String, ?> settings)
    {
        setError(null);
        try {
            checkRights();
            String type = getAuthenticationType(authenticationType);
            if (!JIRAServer.NO_AUTHENTICATION_TYPE.equals(type)) {
                ComponentManager componentManager = this.componentManagerProvider.get();
                if (!componentManager.hasComponent(JIRAAuthenticationSettingsStore.class, type)) {
                    throw new JIRAConfigurationException(
                        String.format("No settings store found for the authentication type [%s]", type), null,
                        NO_STORE_TRANSLATION_KEY);
                }
                JIRAAuthenticationSettingsStore store =
                    componentManager.getInstance(JIRAAuthenticationSettingsStore.class, type);
                store.save(new JIRAServer(url, id, null, deploymentType), previousId, toValueLists(settings));
            }
            return true;
        } catch (Exception e) {
            return fail(String.format("Failed to save the [%s] authentication settings of the JIRA instance [%s]",
                authenticationType, id), e);
        }
    }

    /**
     * Remove the authentication settings that a JIRA instance no longer uses, once it's saved: those stored under its
     * previous ID when it was renamed, and those of every other authentication type (e.g. its previous one), under
     * its previous and its current ID. These
     * settings are never used again: a failure is only logged.
     *
     * @param authenticationType the authentication type of the instance, whose settings under its ID are kept
     * @param id the ID of the instance
     * @param previousId the ID the instance had before being renamed, or its ID, or empty for a new instance
     * @return {@code false} if the current user or the script author isn't allowed to change the configuration,
     *     {@code true} otherwise
     */
    public boolean deleteUnusedAuthenticationSettings(String authenticationType, String id, String previousId)
    {
        String type = getAuthenticationType(authenticationType);
        return deleteAuthenticationSettings(storeType -> {
            Set<String> ids = new LinkedHashSet<>();
            if (!storeType.equals(type)) {
                ids.add(id);
            }
            if (!StringUtils.equals(id, previousId)) {
                ids.add(previousId);
            }
            return ids;
        }, List.of(StringUtils.defaultString(id), StringUtils.defaultString(previousId)));
    }

    /**
     * Remove the authentication settings of a deleted JIRA instance, from the stores of all the authentication types.
     * Call it once the instance is deleted. These settings are never used again (a new instance with the same ID
     * doesn't reuse them): a failure is only logged.
     *
     * @param id the ID of the deleted instance
     * @return {@code false} if the current user or the script author isn't allowed to change the configuration,
     *     {@code true} otherwise
     */
    public boolean deleteAuthenticationSettings(String id)
    {
        return deleteAuthenticationSettings(storeType -> Set.of(StringUtils.defaultString(id)),
            List.of(StringUtils.defaultString(id)));
    }

    /**
     * @return the error of the last call to a method of this service, or {@code null} if it succeeded. A
     *     {@link JIRAConfigurationException} may have a message to show to the user (see
     *     {@link JIRAConfigurationException#getTranslationKey()})
     */
    public Exception getLastError()
    {
        return (Exception) this.execution.getContext().getProperty(ERROR_KEY);
    }

    private boolean deleteAuthenticationSettings(Function<String, Collection<String>> idsToDelete,
        Collection<String> ids)
    {
        setError(null);
        try {
            checkRights();
        } catch (JIRAConfigurationException e) {
            return fail("Failed to remove the unused authentication settings of the JIRA instances " + ids, e);
        }
        for (String type : getStoreTypes()) {
            for (String id : idsToDelete.apply(type)) {
                if (StringUtils.isNotEmpty(id)) {
                    deleteQuietly(type, id);
                }
            }
        }
        return true;
    }

    private void deleteQuietly(String type, String id)
    {
        try {
            this.componentManagerProvider.get().<JIRAAuthenticationSettingsStore>getInstance(
                JIRAAuthenticationSettingsStore.class, type).delete(id);
        } catch (Exception e) {
            this.logger.warn("Failed to remove the [{}] authentication settings of the JIRA instance [{}]."
                + " Root cause: [{}]", type, id, ExceptionUtils.getRootCauseMessage(e));
        }
    }

    private List<String> getStoreTypes()
    {
        List<String> types = new ArrayList<>();
        for (ComponentDescriptor<JIRAAuthenticationSettingsStore> descriptor : this.componentManagerProvider.get()
            .<JIRAAuthenticationSettingsStore>getComponentDescriptorList(
                (Type) JIRAAuthenticationSettingsStore.class)) {
            types.add(descriptor.getRoleHint());
        }
        return types;
    }

    private void checkRights() throws JIRAConfigurationException
    {
        XWikiContext xcontext = this.contextProvider.get();
        WikiReference wiki = new WikiReference(xcontext.getWikiId());
        if (!this.authorization.hasAccess(Right.ADMIN, xcontext.getUserReference(), wiki)
            || !this.authorization.hasAccess(Right.ADMIN, xcontext.getAuthorReference(), wiki)) {
            throw new JIRAConfigurationException(
                "Administration rights are required, for the current user and the script author, to configure JIRA"
                    + " instances");
        }
    }

    private String getAuthenticationType(String authenticationType)
    {
        return StringUtils.defaultIfEmpty(authenticationType, JIRAServer.NO_AUTHENTICATION_TYPE);
    }

    private Map<String, List<String>> toValueLists(Map<String, ?> settings)
    {
        Map<String, List<String>> values = new LinkedHashMap<>();
        if (settings != null) {
            settings.forEach((name, value) -> values.put(name, toStrings(value)));
        }
        return values;
    }

    private List<String> toStrings(Object value)
    {
        List<String> strings = new ArrayList<>();
        if (value instanceof Collection || value instanceof Object[]) {
            // E.g. the values of a request parameter.
            Collection<?> items = value instanceof Collection ? (Collection<?>) value : Arrays.asList((Object[]) value);
            for (Object item : items) {
                strings.add(Objects.toString(item, ""));
            }
        } else if (value != null) {
            strings.add(value.toString());
        }
        return Collections.unmodifiableList(strings);
    }

    private boolean fail(String message, Exception e)
    {
        this.logger.warn("{}. Root cause: [{}]", message, ExceptionUtils.getRootCauseMessage(e));
        setError(e);
        return false;
    }

    private void setError(Exception e)
    {
        this.execution.getContext().setProperty(ERROR_KEY, e);
    }

}
