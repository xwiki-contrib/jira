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
package org.xwiki.contrib.jira.config;

import java.util.List;
import java.util.Map;

import org.xwiki.component.annotation.Role;
import org.xwiki.stability.Unstable;

/**
 * Stores the settings of the JIRA instances for one authentication type, when they're changed from the JIRA
 * administration. The implementation is named after the authentication type, like its {@link JIRAAuthenticatorFactory}
 * which reads the settings back, and the {@code config_id} parameter of the {@code org.xwiki.contrib.jira.authconfig}
 * UI extension which displays them. The settings are those of the current wiki.
 * <p>
 * The JIRA administration calls it in the same request as the save or the deletion of the instance, after checking
 * the rights of the current user and the CSRF token: the implementation doesn't have to check them again. It saves the
 * settings first, then the instance, then removes the settings that are no longer used, with {@link #delete(String)}:
 * those stored under the previous ID of a renamed instance, those of every other authentication type under the
 * previous and the current ID of the instance, and those of a deleted instance in every store. So {@link
 * #delete(String)} is mostly called with IDs that have no settings of this authentication type. A failure to remove
 * them is only logged: settings left under an ID are never used again (see the {@code previousId} parameter of {@link
 * #save(JIRAServer, String, Map)}).
 * <p>
 * An authentication type without settings, whose UI extension has no {@code config_displayer_reference} parameter,
 * doesn't need an implementation. An authentication type with settings does: otherwise its instances can't be saved
 * from the JIRA administration, rather than losing their settings.
 *
 * @version $Id$
 * @since 11.2.0
 */
@Role
@Unstable
public interface JIRAAuthenticationSettingsStore
{
    /**
     * Save the settings of a JIRA instance which uses this authentication type.
     *
     * @param server the JIRA instance, as it is being saved: its ID (under which the settings are stored), URL and
     *     deployment type. Its authenticator is not set
     * @param previousId the ID under which the settings of the instance are stored: its current ID, or the ID it had
     *     before being renamed. The settings stored under a previous ID must be copied, not moved: they're removed
     *     with {@link #delete(String)} once the instance is saved, so that the instance keeps them if its save fails.
     *     An empty or {@code null} value means that the instance has no settings of this authentication type: it's a
     *     new instance, or it used another authentication type. Settings already stored under its ID (e.g. left by a
     *     deleted instance, or by a former use of this authentication type, when they couldn't be removed) are then
     *     replaced, not reused
     * @param settings the fields displayed by the {@code org.xwiki.contrib.jira.authconfig} UI extension of this
     *     authentication type, as a browser submits them in an HTML form: the values of each field name, in order (e.g.
     *     all the selected options of a multiple select), and no entry for an unchecked checkbox or a disabled field.
     *     Never {@code null}, but empty when no field is submitted (e.g. when called from a script). The
     *     implementation knows the fields it displays, so it decides what a missing field means (e.g. an unchecked
     *     checkbox, or a value to keep), and which empty values are secrets to keep (e.g. a password, which is never
     *     sent back to the browser)
     * @throws JIRAConfigurationException if the settings can't be saved. The administration shows its translated
     *     message to the user (see {@link JIRAConfigurationException#getTranslationKey()}), or a generic one
     */
    void save(JIRAServer server, String previousId, Map<String, List<String>> settings)
        throws JIRAConfigurationException;

    /**
     * Remove the settings stored under an ID. Nothing happens when there are none, e.g. for an instance that uses
     * another authentication type.
     *
     * @param id the ID of the JIRA instance, or its previous ID
     * @throws JIRAConfigurationException if the settings can't be removed
     */
    void delete(String id) throws JIRAConfigurationException;
}
